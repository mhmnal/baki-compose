package app.baki

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalContext

private const val AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uKind;
uniform float2 uTilt;
uniform float uMood;

float hash(float2 p) {
    p = fract(p * float2(0.1031, 0.1030));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x);
}
float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
               mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), f.x), f.y);
}
float fbm2(float2 p) {
    return (noise(p) + 0.5 * noise(p * 2.03 + float2(7.1, 3.7))) / 1.5;
}
float3 ribbon(float2 p, float2 a, float2 b, float w0, float w1) {
    float2 ba = b - a;
    float h = clamp(dot(p - a, ba) / dot(ba, ba), 0.0, 1.0);
    float2 q = a + ba * h;
    float w = mix(w0, w1, h);
    float2 n = normalize(float2(-ba.y, ba.x));
    return float3(length(p - q) / w, dot(p - q, n) / w, h);
}
float prof(float x) {
    float k = 1.0 / (1.0 + x * x);
    return k * sqrt(k);
}
float3 ramp(float t, float kind, float mood) {
    float3 bg;
    float3 forest;
    float3 emerald;
    float3 lime;
    float3 cream;

    if (kind > 0.5 && kind < 1.5) {
        // SPEND: Smoked Copper & Roasted Cardamom
        bg = float3(0.082, 0.035, 0.024);
        forest = float3(0.320, 0.105, 0.058);
        emerald = float3(0.730, 0.285, 0.145);
        lime = float3(0.960, 0.650, 0.340);
        cream = float3(1.000, 0.955, 0.875);
    } else if (kind >= 1.5 && kind < 2.5) {
        // SHIFTS: RM 50 Night Petrol & Cerulean Foil
        bg = float3(0.020, 0.071, 0.088);
        forest = float3(0.045, 0.245, 0.295);
        emerald = float3(0.125, 0.565, 0.595);
        lime = float3(0.490, 0.930, 0.835);
        cream = float3(0.985, 0.975, 0.910);
    } else if (kind >= 2.5 && kind < 3.5) {
        // LIVE: Deep Petrol Emerald + Electric Gold-Lime Spark
        bg = float3(0.024, 0.075, 0.060);
        forest = float3(0.040, 0.270, 0.215);
        emerald = float3(0.130, 0.560, 0.420);
        lime = float3(0.865, 0.955, 0.435);
        cream = float3(1.000, 0.965, 0.865);
    } else if (kind >= 4.5) {
        // VAULT: Multicolor Obsidian Indigo -> Cobalt Blue -> Rose-Pink -> Iridescent Cyan-Pearl
        bg = float3(0.032, 0.028, 0.088);
        forest = float3(0.115, 0.245, 0.680);
        emerald = float3(0.780, 0.220, 0.610);
        lime = float3(0.320, 0.780, 0.940);
        cream = float3(0.760, 0.720, 0.920);
    } else {
        // TODAY & STRIP: Flagship Botanical Pine -> Emerald -> Baki Lime -> Oat Cream
        bg = float3(0.027, 0.067, 0.043);
        forest = float3(0.043, 0.255, 0.145);
        emerald = float3(0.145, 0.565, 0.345);
        lime = float3(0.875, 0.961, 0.416);
        cream = float3(1.000, 0.965, 0.863);
    }

    if (mood > 0.5 && mood < 1.5) {
        // TARGET_HIT: warmer solar-gold lift
        lime = mix(lime, float3(0.965, 0.920, 0.420), 0.45);
    } else if (mood >= 1.5 && mood < 2.5) {
        // NEGATIVE: deeper copper/terracotta undertone
        bg = mix(bg, float3(0.082, 0.032, 0.026), 0.65);
        emerald = mix(emerald, float3(0.480, 0.210, 0.140), 0.55);
        lime = mix(lime, float3(0.910, 0.520, 0.360), 0.72);
    } else if (mood >= 2.5) {
        // PAUSED: calm warm-amber frost
        bg = float3(0.078, 0.062, 0.035);
        forest = float3(0.165, 0.135, 0.078);
        emerald = float3(0.320, 0.265, 0.145);
        lime = float3(0.840, 0.740, 0.460);
    }

    float3 c = bg * bg;
    c = mix(c, forest * forest, smoothstep(0.04, 0.32, t));
    c = mix(c, emerald * emerald, smoothstep(0.30, 0.56, t));
    c = mix(c, lime * lime, smoothstep(0.54, 0.78, t));
    c = mix(c, cream * cream, smoothstep(0.76, 0.96, t));
    return sqrt(c);
}
half4 main(float2 fc) {
    float2 uv = (fc - 0.5 * uRes) / uRes.y;
    float asp = uRes.x / uRes.y;
    float phase = uTime * 0.314159;
    float s = sin(phase);
    float c = cos(phase);
    float2 tiltShift = uTilt * 0.065;
    float2 q = uv * 1.1 + tiltShift * 0.5;
    float2 w = float2(fbm2(q + 0.10 * float2(c, s)), fbm2(q + float2(5.2, 1.3) + 0.10 * float2(-s, c)));
    float2 p = uv + 0.40 * (w - 0.5) + tiltShift;

    float2 a0;
    float2 a1;
    float2 b0;
    float2 b1;
    float wa0;
    float wa1;
    float wb0;
    float wb1;
    float weightB;

    if (uKind < 0.5) {
        // TODAY: top-right bloom + bottom-left horizon sweep
        a0 = float2((0.30 - 0.5) * asp, 0.62 - 0.5);
        a1 = float2((1.15 - 0.5) * asp, 0.20 - 0.5);
        b0 = float2((-0.12 - 0.5) * asp, 1.18 - 0.5);
        b1 = float2((0.72 - 0.5) * asp, 1.02 - 0.5);
        wa0 = 0.12; wa1 = 0.26; wb0 = 0.22; wb1 = 0.16; weightB = 0.85;
    } else if (uKind < 1.5) {
        // SPEND: opposing top-left & bottom-right outflow currents
        a0 = float2((-0.14 - 0.5) * asp, 0.06 - 0.5);
        a1 = float2((0.84 - 0.5) * asp, 0.16 - 0.5);
        b0 = float2((0.22 - 0.5) * asp, 0.94 - 0.5);
        b1 = float2((1.18 - 0.5) * asp, 0.84 - 0.5);
        wa0 = 0.24; wa1 = 0.13; wb0 = 0.14; wb1 = 0.25; weightB = 0.92;
    } else if (uKind < 2.5) {
        // SHIFTS: sweeping diagonal road ribbon + lower-right slipstream
        a0 = float2((-0.10 - 0.5) * asp, 1.05 - 0.5);
        a1 = float2((1.14 - 0.5) * asp, 0.06 - 0.5);
        b0 = float2((0.50 - 0.5) * asp, 1.14 - 0.5);
        b1 = float2((1.16 - 0.5) * asp, 0.66 - 0.5);
        wa0 = 0.18; wa1 = 0.24; wb0 = 0.13; wb1 = 0.20; weightB = 0.78;
    } else if (uKind < 3.5) {
        // LIVE: active shift engine-running prism
        a0 = float2((-0.18 - 0.5) * asp, 0.82 - 0.5);
        a1 = float2((1.18 - 0.5) * asp, 0.18 - 0.5);
        b0 = float2((0.12 - 0.5) * asp, 0.08 - 0.5);
        b1 = float2((0.96 - 0.5) * asp, 0.92 - 0.5);
        wa0 = 0.16; wa1 = 0.22; wb0 = 0.12; wb1 = 0.18; weightB = 0.70;
    } else if (uKind < 4.5) {
        // STRIP: horizontal holographic banknote foil ribbon
        a0 = float2(-0.55 * asp, -0.10);
        a1 = float2(0.55 * asp, 0.12);
        b0 = float2(-0.35 * asp, 0.25);
        b1 = float2(0.45 * asp, -0.22);
        wa0 = 0.22; wa1 = 0.28; wb0 = 0.18; wb1 = 0.22; weightB = 0.80;
    } else {
        // VAULT: bold opposing diagonal ribbons for Cash on Hand
        a0 = float2((-0.18 - 0.5) * asp, 0.14 - 0.5);
        a1 = float2((1.12 - 0.5) * asp, 0.34 - 0.5);
        b0 = float2((-0.08 - 0.5) * asp, 0.96 - 0.5);
        b1 = float2((1.16 - 0.5) * asp, 0.72 - 0.5);
        wa0 = 0.20; wa1 = 0.26; wb0 = 0.24; wb1 = 0.18; weightB = 0.92;
    }

    float3 ra = ribbon(p, a0, a1, wa0, wa1);
    float3 rb = ribbon(p, b0, b1, wb0, wb1);
    float fa = clamp(prof(ra.x) * (0.72 + 0.38 * sin(3.14159 * ra.z)), 0.0, 1.0);
    float fb = clamp(weightB * prof(rb.x) * (0.80 + 0.20 * sin(3.14159 * rb.z)), 0.0, 1.0);
    float f = 1.0 - (1.0 - fa) * (1.0 - fb);

    float streak = mix(rb.y, ra.y, fa / (fa + fb + 0.001));
    float t = f + 0.35 * sin(4.5 * streak + 3.0 * w.x + phase) * f * (1.0 - f);
    if (uMood > 0.5 && uMood < 1.5) {
        t = clamp(t * 1.12, 0.0, 0.98);
    } else {
        t = clamp(t, 0.0, 0.93);
    }

    float keepMask = 1.0;
    if (uKind < 3.5 || uKind >= 4.5) {
        float2 numCentre = float2(0.0, 0.02);
        float r = length((uv - numCentre) / float2(0.44 * asp, 0.32));
        float keep = smoothstep(0.56, 1.12, r);
        keepMask = keep;
        t = t * mix(0.20, 1.0, keep);
        if (uKind > 0.5 && uKind < 2.5) {
            t = t * 0.90;
        }

        // Subtle pocket behind the top-right BakiSeal so its 30% outer halo always stays crisp.
        float2 sealCentre = float2(0.40 * asp, -0.34);
        float rs = length((uv - sealCentre) / float2(0.14 * asp, 0.20));
        t = t * mix(0.62, 1.0, smoothstep(0.35, 1.05, rs));
        if (uKind >= 4.5) {
            float2 rmCentre = float2(-0.42 * asp, -0.34);
            float rm = length((uv - rmCentre) / float2(0.18 * asp, 0.22));
            t = t * mix(0.35, 1.0, smoothstep(0.35, 1.05, rm));
        }
    } else {
        t = t * 0.60;
    }
    t = clamp(t, 0.0, 1.0);

    float3 col = float3(ramp(clamp(t + 0.014, 0.0, 1.0), uKind, uMood).r,
                        ramp(t, uKind, uMood).g,
                        ramp(clamp(t - 0.014, 0.0, 1.0), uKind, uMood).b);
    // Thin-film holographic iridescence along ribbon crests & tilt, keeping the dark core ink clean.
    float filmAngle = 5.2 * streak + 4.0 * (w.x - w.y) + 2.8 * (uTilt.x - uTilt.y) + phase * 1.4;
    float3 spec = 0.5 + 0.5 * cos(filmAngle + float3(0.0, 2.094, 4.188));
    float moodDamp = (uMood >= 2.5) ? 0.25 : 1.0;
    float foilMask = smoothstep(0.28, 0.68, t) * (1.0 - smoothstep(0.76, 0.96, t)) * mix(0.20, 1.0, keepMask) * moodDamp;
    float foilStrength = (uKind >= 4.5) ? 0.54 : 0.36;
    col = mix(col, col * 0.74 + spec * 0.38, foilStrength * foilMask);
    float grain = hash(floor(fc / 2.0) + 17.0) - 0.5;
    col += grain * 0.08 * (1.0 - 0.5 * dot(col, float3(0.333)));
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}

"""

@Composable
actual fun rememberPlatformTilt(enabled: Boolean): Offset {
    if (!enabled) return Offset.Zero
    val context = LocalContext.current
    var tilt by remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            onDispose {}
        } else {
            var baseX: Float? = null
            var baseY: Float? = null
            var smoothX = 0f
            var smoothY = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    if (baseX == null) {
                        baseX = ax
                        baseY = ay
                    } else {
                        baseX = baseX!! * 0.992f + ax * 0.008f
                        baseY = baseY!! * 0.992f + ay * 0.008f
                    }
                    val targetX = ((ax - baseX!!) / 4.0f).coerceIn(-1f, 1f)
                    val targetY = ((ay - baseY!!) / 4.0f).coerceIn(-1f, 1f)
                    smoothX = smoothX * 0.86f + targetX * 0.14f
                    smoothY = smoothY * 0.86f + targetY * 0.14f
                    tilt = Offset(smoothX, smoothY)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            onDispose { manager.unregisterListener(listener) }
        }
    }
    return tilt
}

@Composable
actual fun PlatformBloom(
    kind: BloomKind,
    phase: Float,
    board: BakiBoardColors,
    modifier: Modifier,
    tilt: Offset,
    mood: BloomMood,
) {
    if (Build.VERSION.SDK_INT < 33) {
        Log.e("BakiBloom", "AGSL fallback: SDK ${Build.VERSION.SDK_INT}")
        CanvasBloom(kind, phase, board, modifier)
        return
    }
    val shader = remember(kind) {
        runCatching { RuntimeShader(AGSL) }.onFailure { Log.e("BakiBloom", "AGSL compile failed", it) }.getOrNull()
    }
    if (shader == null) {
        Log.e("BakiBloom", "AGSL fallback: rejected")
        CanvasBloom(kind, phase, board, modifier)
        return
    }
    remember(kind) { Log.i("BakiBloom", "AGSL active"); true }
    val brush = remember(kind) { runCatching { ShaderBrush(shader) }.onFailure { Log.e("BakiBloom", "ShaderBrush failed", it) }.getOrNull() }
    if (brush == null) {
        CanvasBloom(kind, phase, board, modifier)
        return
    }
    var failed by remember(kind) { mutableStateOf(false) }
    if (failed) {
        CanvasBloom(kind, phase, board, modifier)
        return
    }
    Canvas(modifier) {
        runCatching {
            shader.setFloatUniform("uRes", size.width, size.height)
            shader.setFloatUniform("uTime", phase * 20f)
            shader.setFloatUniform("uKind", kind.ordinal.toFloat())
            shader.setFloatUniform("uTilt", tilt.x, tilt.y)
            shader.setFloatUniform("uMood", mood.ordinal.toFloat())
            drawRect(brush = brush)
        }.onFailure {
            Log.e("BakiBloom", "AGSL draw failed", it)
            failed = true
        }
    }
}
