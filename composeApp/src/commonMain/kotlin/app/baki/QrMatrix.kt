package app.baki

import kotlin.math.abs

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level M, Versions 1..12).
 * Supports up to 287 UTF-8 bytes with zero external dependencies so Desktop can render
 * scannable pairing QR codes cleanly in offline builds.
 */
data class QrMatrix(val version: Int, val size: Int, val modules: BooleanArray) {
    fun get(x: Int, y: Int): Boolean = modules[y * size + x]

    override fun equals(other: Any?): Boolean =
        other is QrMatrix && version == other.version && size == other.size && modules.contentEquals(other.modules)

    override fun hashCode(): Int = 31 * (31 * version + size) + modules.contentHashCode()
}

object QrEncoder {
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int,
        val g2Data: Int,
        val alignments: IntArray,
    ) {
        val totalDataCodewords: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
        val charCountBits: Int get() = if (version <= 9) 8 else 16
        val maxByteCapacity: Int get() = totalDataCodewords - if (version <= 9) 2 else 3
    }

    // ISO/IEC 18004 Table 9 (ECC Level M) & Table E.1 (Alignment Pattern Centers), Versions 1..12.
    private val SPECS = arrayOf(
        VersionSpec(1, 26, 10, 1, 16, 0, 0, intArrayOf()),
        VersionSpec(2, 44, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 70, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 100, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 134, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 172, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 196, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 22, 3, 36, 2, 37, intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 26, 4, 43, 1, 44, intArrayOf(6, 28, 50)),
        VersionSpec(11, 404, 30, 1, 50, 4, 51, intArrayOf(6, 30, 54)),
        VersionSpec(12, 466, 22, 6, 36, 2, 37, intArrayOf(6, 32, 58)),
    )

    // GF(256) with primitive polynomial 0x11D (x^8 + x^4 + x^3 + x^2 + 1).
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun rsGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGenerator(ecCount)
        val rem = IntArray(ecCount)
        for (b in data) {
            val factor = b xor rem[0]
            for (i in 0 until ecCount - 1) rem[i] = rem[i + 1]
            rem[ecCount - 1] = 0
            for (i in 0 until ecCount) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return rem
    }

    /** Encodes [text] as UTF-8 bytes into an ECC-M QR matrix, or returns null if > 287 bytes. */
    fun encode(text: String): QrMatrix? {
        val bytes = text.encodeToByteArray()
        val spec = SPECS.firstOrNull { bytes.size <= it.maxByteCapacity } ?: return null
        val dataCodewords = buildDataCodewords(bytes, spec)
        val finalBytes = interleaveBlocks(dataCodewords, spec)
        val size = 17 + 4 * spec.version

        val base = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)
        drawFunctionPatterns(spec, size, base, isFunction)
        drawCodewords(size, finalBytes, base, isFunction)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = base
        for (mask in 0..7) {
            val candidate = base.copyOf()
            applyMask(size, candidate, isFunction, mask)
            drawFormatBits(size, candidate, mask)
            if (spec.version >= 7) drawVersionBits(spec.version, size, candidate)
            val penalty = penaltyScore(size, candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestModules = candidate
            }
        }
        // bestMask already applied to bestModules
        if (bestMask < 0) return null
        return QrMatrix(spec.version, size, bestModules)
    }

    private fun buildDataCodewords(bytes: ByteArray, spec: VersionSpec): IntArray {
        val bits = ArrayList<Boolean>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits.add(((value ushr i) and 1) != 0)
        }
        appendBits(0b0100, 4) // Byte mode indicator
        appendBits(bytes.size, spec.charCountBits)
        for (b in bytes) appendBits(b.toInt() and 0xFF, 8)

        val capBits = spec.totalDataCodewords * 8
        val terminator = minOf(4, capBits - bits.size)
        repeat(terminator) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)

        val out = IntArray(spec.totalDataCodewords)
        var idx = 0
        var bitPos = 0
        while (bitPos < bits.size) {
            var v = 0
            for (k in 0 until 8) {
                v = (v shl 1) or (if (bits[bitPos++]) 1 else 0)
            }
            out[idx++] = v
        }
        var padToggle = true
        while (idx < out.size) {
            out[idx++] = if (padToggle) 0xEC else 0x11
            padToggle = !padToggle
        }
        return out
    }

    private fun interleaveBlocks(data: IntArray, spec: VersionSpec): IntArray {
        val totalBlocks = spec.g1Blocks + spec.g2Blocks
        val dataBlocks = ArrayList<IntArray>(totalBlocks)
        val ecBlocks = ArrayList<IntArray>(totalBlocks)
        var offset = 0
        repeat(spec.g1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            dataBlocks.add(block)
            ecBlocks.add(rsRemainder(block, spec.ecPerBlock))
        }
        repeat(spec.g2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            dataBlocks.add(block)
            ecBlocks.add(rsRemainder(block, spec.ecPerBlock))
        }
        val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
        val result = IntArray(spec.totalCodewords)
        var pos = 0
        for (i in 0 until maxDataLen) {
            for (block in dataBlocks) {
                if (i < block.size) result[pos++] = block[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) result[pos++] = ec[i]
        }
        return result
    }

    private fun drawFunctionPatterns(spec: VersionSpec, size: Int, modules: BooleanArray, isFunc: BooleanArray) {
        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x !in 0 until size || y !in 0 until size) return
            modules[y * size + x] = dark
            isFunc[y * size + x] = true
        }

        // Timing patterns (row 6 and col 6).
        for (i in 0 until size) {
            setFunc(i, 6, i % 2 == 0)
            setFunc(6, i, i % 2 == 0)
        }

        // 3 Finder patterns + 1-module white separators.
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(abs(dx), abs(dy))
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until size && y in 0 until size) {
                        setFunc(x, y, dist != 2 && dist != 4)
                    }
                }
            }
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Alignment patterns (skip corners overlapping finder patterns).
        val centers = spec.alignments
        for (i in centers.indices) {
            for (j in centers.indices) {
                if ((i == 0 && j == 0) ||
                    (i == 0 && j == centers.lastIndex) ||
                    (i == centers.lastIndex && j == 0)
                ) continue
                val cx = centers[i]
                val cy = centers[j]
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        setFunc(cx + dx, cy + dy, maxOf(abs(dx), abs(dy)) != 1)
                    }
                }
            }
        }

        // Reserve format info strips + fixed dark module.
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in 0..7) {
            setFunc(size - 1 - i, 8, false)
            setFunc(8, size - 1 - i, false)
        }
        setFunc(8, size - 8, true) // Dark module

        // Reserve version info areas for Version >= 7.
        if (spec.version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    setFunc(size - 11 + j, i, false)
                    setFunc(i, size - 11 + j, false)
                }
            }
        }
    }

    private fun drawCodewords(size: Int, codewords: IntArray, modules: BooleanArray, isFunc: BooleanArray) {
        var bitIndex = 0
        val totalBits = codewords.size * 8
        var right = size - 1
        var upward = true
        while (right >= 1) {
            if (right == 6) right = 5 // Skip vertical timing column
            for (vert in 0 until size) {
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    val idx = y * size + x
                    if (!isFunc[idx]) {
                        val dark = if (bitIndex < totalBits) {
                            ((codewords[bitIndex ushr 3] ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else false
                        modules[idx] = dark
                        bitIndex++
                    }
                }
            }
            upward = !upward
            right -= 2
        }
    }

    private fun applyMask(size: Int, modules: BooleanArray, isFunc: BooleanArray, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunc[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                    else -> false
                }
                if (invert) modules[idx] = !modules[idx]
            }
        }
    }

    /** ECC Level M format indicator is 0b00; BCH(15,5) generator 0x537, XOR mask 0x5412. */
    internal fun formatBitsForMaskM(mask: Int): Int {
        val data = mask and 0b111 // (0b00 << 3) | mask
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun drawFormatBits(size: Int, modules: BooleanArray, mask: Int) {
        val bits = formatBitsForMaskM(mask)
        fun bit(pos: Int): Boolean = ((bits ushr pos) and 1) != 0

        // Copy 1: around top-left finder
        for (i in 0..5) modules[8 * size + i] = bit(14 - i)
        modules[8 * size + 7] = bit(8)
        modules[8 * size + 8] = bit(7)
        modules[7 * size + 8] = bit(6)
        for (i in 0..5) modules[(5 - i) * size + 8] = bit(5 - i)

        // Copy 2: bottom-left (bits 14..8) & top-right (bits 7..0)
        for (i in 0..6) modules[(size - 1 - i) * size + 8] = bit(14 - i)
        for (i in 0..7) modules[8 * size + (size - 8 + i)] = bit(7 - i)
        modules[(size - 8) * size + 8] = true // Fixed dark module
    }

    /** Golay(18,6) version info bits for Version >= 7 (generator 0x1F25). */
    internal fun versionBits(version: Int): Int {
        var rem = version
        repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
        return (version shl 12) or rem
    }

    private fun drawVersionBits(version: Int, size: Int, modules: BooleanArray) {
        val bits = versionBits(version)
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            modules[b * size + a] = dark
            modules[a * size + b] = dark
        }
    }

    private fun penaltyScore(size: Int, modules: BooleanArray): Int {
        var penalty = 0
        // Rule 1: adjacent modules in row/col of same color (5+ in a row)
        for (y in 0 until size) {
            var runColor = modules[y * size]
            var runLen = 1
            for (x in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = modules[x]
            var runLen = 1
            for (y in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        // Rule 2: 2x2 blocks of same color
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y * size + x]
                if (c == modules[y * size + x + 1] &&
                    c == modules[(y + 1) * size + x] &&
                    c == modules[(y + 1) * size + x + 1]
                ) penalty += 3
            }
        }
        // Rule 3: finder-like 1:1:3:1:1 patterns with 4 light modules on either side
        fun hasFinderLike(get: (Int) -> Boolean): Int {
            var count = 0
            for (i in 0..size - 11) {
                val a = get(i) && !get(i + 1) && get(i + 2) && get(i + 3) && get(i + 4) &&
                    !get(i + 5) && get(i + 6) && !get(i + 7) && !get(i + 8) && !get(i + 9) && !get(i + 10)
                val b = !get(i) && !get(i + 1) && !get(i + 2) && !get(i + 3) && get(i + 4) &&
                    !get(i + 5) && get(i + 6) && get(i + 7) && get(i + 8) && !get(i + 9) && get(i + 10)
                if (a || b) count += 40
            }
            return count
        }
        for (y in 0 until size) penalty += hasFinderLike { x -> modules[y * size + x] }
        for (x in 0 until size) penalty += hasFinderLike { y -> modules[y * size + x] }
        // Rule 4: balance of dark vs light modules
        var dark = 0
        for (m in modules) if (m) dark++
        val total = size * size
        val k = abs(dark * 20 - total * 10) / total
        penalty += k * 10
        return penalty
    }
}
