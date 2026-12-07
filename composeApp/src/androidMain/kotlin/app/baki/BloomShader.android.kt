package app.baki

import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush

private const val AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uKind;
uniform float2 uTilt;
uniform float uMood;

float hash2(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
}

float flower(float2 p, float2 c, float radius, float petals, float rot) {
    float2 d = p - c;
    float r = length(d);
    float a = atan(d.y, d.x) + rot;
    float wave = 0.78 + 0.22 * cos(a * petals);
    float outer = smoothstep(radius * wave + 0.05, radius * wave - 0.04, r);
    float core = smoothstep(radius * 0.25, radius * 0.14, r);
    return clamp(outer - core * 0.55, 0.0, 1.0);
}

half4 main(float2 fc) {
    float2 uv = fc / max(uRes, float2(1.0, 1.0));
    float asp = uRes.x / max(uRes.y, 1.0);
    float2 auv = float2((uv.x - 0.5) * asp + 0.5, uv.y);

    // 1px physical stochastic grain (static, 0 fps at idle)
    float n = hash2(floor(fc));

    // Botanical rosette SDFs (Verdant / Press print language), subtle desktop hover tilt
    float2 tiltShift = uTilt * 0.03;
    float f1 = flower(auv, float2(0.5 - 0.42 * asp, 0.72) + tiltShift, 0.52, 9.0, 0.3);
    float f2 = flower(auv, float2(0.5 + 0.40 * asp, 0.26) - tiltShift, 0.44, 8.0, -0.4);
    float f3 = (uKind >= 4.5 && asp > 2.2)
        ? flower(auv, float2(0.5 + 0.18 * asp, 0.85) + tiltShift * 0.5, 0.38, 10.0, 0.6)
        : 0.0;
    float petalMask = max(f1, max(f2, f3));

    float3 col;
    if (uKind >= 4.5) {
        // VAULT: Multicolor stippled prism (main character)
        float wave1 = 0.5 + 0.5 * sin(uv.x * 4.8 + uv.y * 2.6 + 0.4 + uTilt.x * 0.8);
        float wave2 = 0.5 + 0.5 * cos(uv.x * 3.1 - uv.y * 4.2 + 1.2 - uTilt.y * 0.8);
        float3 cIndigo = float3(0.102, 0.141, 0.384);
        float3 cCyan   = float3(0.212, 0.682, 0.824);
        float3 cCoral  = float3(0.910, 0.424, 0.400);
        float3 cMag    = float3(0.769, 0.337, 0.659);
        float3 cGold   = float3(0.957, 0.808, 0.463);

        float3 foil = mix(cIndigo, cCyan, wave1 * 0.75);
        foil = mix(foil, cCoral, smoothstep(0.35, 0.85, wave2) * 0.8);
        foil = mix(foil, cMag, smoothstep(0.55, 0.95, 1.0 - wave1) * 0.65);

        float density = clamp(0.18 + petalMask * 0.72 + wave1 * 0.14, 0.04, 0.92);
        float3 brightInk = mix(cGold, float3(0.973, 0.961, 0.925), petalMask * 0.65);
        float3 deepInk = mix(float3(0.071, 0.086, 0.227), foil, 0.72);
        col = (n < density) ? mix(foil, brightInk, 0.78) : deepInk;
    } else if (uKind >= 3.5 && uKind < 4.5) {
        // STRIP: Quiet stipple wave so white mono banner text stays crisp on 40dp height
        float3 baseCol = float3(0.063, 0.204, 0.133);
        float3 midCol = float3(0.149, 0.424, 0.259);
        float3 stippleCol = float3(0.878, 0.941, 0.510);
        float3 bgGrad = mix(baseCol, midCol, clamp(0.2 + 0.6 * uv.x, 0.0, 1.0));
        float density = 0.10 + 0.08 * sin(uv.x * 14.0);
        col = (n < density) ? stippleCol : bgGrad;
    } else {
        float3 baseCol;
        float3 midCol;
        float3 stippleCol;

        if (uKind > 0.5 && uKind < 1.5) {
            // SPEND: Terracotta + cream
            baseCol = float3(0.290, 0.110, 0.075);
            midCol = float3(0.580, 0.251, 0.165);
            stippleCol = float3(0.965, 0.878, 0.776);
        } else if (uKind >= 1.5 && uKind < 2.5) {
            // SHIFTS: Forest + amber
            baseCol = float3(0.094, 0.180, 0.157);
            midCol = float3(0.243, 0.361, 0.267);
            stippleCol = float3(0.949, 0.808, 0.447);
        } else if (uKind >= 2.5 && uKind < 3.5) {
            // LIVE: Warm carbon charcoal + quiet brushed-titanium stipple
            baseCol = float3(0.047, 0.043, 0.039);
            midCol = float3(0.102, 0.094, 0.086);
            stippleCol = float3(0.620, 0.596, 0.557);
        } else {
            // TODAY & STRIP: Pine + lime
            baseCol = float3(0.063, 0.204, 0.133);
            midCol = float3(0.149, 0.424, 0.259);
            stippleCol = float3(0.878, 0.941, 0.510);
        }

        if (uMood > 1.5 && uMood < 2.5) {
            // NEGATIVE mood
            baseCol = float3(0.260, 0.100, 0.080);
            midCol = float3(0.500, 0.220, 0.160);
            stippleCol = float3(0.960, 0.820, 0.720);
        } else if (uMood >= 2.5) {
            // PAUSED mood
            float g = dot(midCol, float3(0.333, 0.333, 0.333));
            midCol = mix(midCol, float3(g, g, g), 0.45);
            stippleCol = mix(stippleCol, float3(0.82, 0.82, 0.80), 0.45);
        }

        float gradT = clamp(0.25 + 0.55 * (1.0 - uv.y) + 0.25 * uv.x, 0.0, 1.0);
        float3 bgGrad = mix(baseCol, midCol, gradT);
        float density = clamp(0.16 + petalMask * 0.74, 0.03, 0.90);
        col = (n < density) ? stippleCol : bgGrad;
    }

    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

@Composable
actual fun rememberPlatformTilt(enabled: Boolean): Offset = Offset.Zero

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
