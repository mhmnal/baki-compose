package app.baki

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private const val SKSL = """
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
float3 ramp(float t, float mood) {
    float3 bg = float3(0.027, 0.067, 0.043);
    float3 forest = float3(0.043, 0.255, 0.145);
    float3 emerald = float3(0.145, 0.565, 0.345);
    float3 lime = float3(0.875, 0.961, 0.416);
    float3 cream = float3(1.000, 0.965, 0.863);
    if (mood > 1.5 && mood < 2.5) {
        emerald = float3(0.200, 0.380, 0.250);
        lime = float3(0.860, 0.520, 0.340);
    } else if (mood >= 2.5) {
        forest = float3(0.085, 0.175, 0.130);
        emerald = float3(0.240, 0.340, 0.260);
        lime = float3(0.840, 0.760, 0.520);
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
        a0 = float2((0.30 - 0.5) * asp, 0.62 - 0.5);
        a1 = float2((1.15 - 0.5) * asp, 0.20 - 0.5);
        b0 = float2((-0.12 - 0.5) * asp, 1.18 - 0.5);
        b1 = float2((0.72 - 0.5) * asp, 1.02 - 0.5);
        wa0 = 0.12; wa1 = 0.26; wb0 = 0.22; wb1 = 0.16; weightB = 0.85;
    } else if (uKind < 1.5) {
        a0 = float2((-0.14 - 0.5) * asp, 0.06 - 0.5);
        a1 = float2((0.84 - 0.5) * asp, 0.16 - 0.5);
        b0 = float2((0.22 - 0.5) * asp, 0.94 - 0.5);
        b1 = float2((1.18 - 0.5) * asp, 0.84 - 0.5);
        wa0 = 0.24; wa1 = 0.13; wb0 = 0.14; wb1 = 0.25; weightB = 0.92;
    } else if (uKind < 2.5) {
        a0 = float2((-0.14 - 0.5) * asp, 0.98 - 0.5);
        a1 = float2((1.14 - 0.5) * asp, 0.06 - 0.5);
        b0 = float2((0.50 - 0.5) * asp, 1.14 - 0.5);
        b1 = float2((1.16 - 0.5) * asp, 0.66 - 0.5);
        wa0 = 0.18; wa1 = 0.24; wb0 = 0.13; wb1 = 0.20; weightB = 0.78;
    } else if (uKind < 3.5) {
        a0 = float2((-0.18 - 0.5) * asp, 0.82 - 0.5);
        a1 = float2((1.18 - 0.5) * asp, 0.18 - 0.5);
        b0 = float2((0.12 - 0.5) * asp, 0.08 - 0.5);
        b1 = float2((0.96 - 0.5) * asp, 0.92 - 0.5);
        wa0 = 0.16; wa1 = 0.22; wb0 = 0.12; wb1 = 0.18; weightB = 0.70;
    } else {
        a0 = float2(-0.55 * asp, -0.10);
        a1 = float2(0.55 * asp, 0.12);
        b0 = float2(-0.35 * asp, 0.25);
        b1 = float2(0.45 * asp, -0.22);
        wa0 = 0.22; wa1 = 0.28; wb0 = 0.18; wb1 = 0.22; weightB = 0.80;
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

    if (uKind < 3.5) {
        float2 numCentre = float2(0.0, 0.02);
        float r = length((uv - numCentre) / float2(0.44 * asp, 0.32));
        float keep = smoothstep(0.56, 1.12, r);
        t = t * mix(0.20, 1.0, keep);

        float2 sealCentre = float2(0.40 * asp, -0.34);
        float rs = length((uv - sealCentre) / float2(0.14 * asp, 0.20));
        t = t * mix(0.62, 1.0, smoothstep(0.35, 1.05, rs));
    } else {
        t = t * 0.72;
    }
    t = clamp(t, 0.0, 1.0);

    float3 col = float3(ramp(clamp(t + 0.014, 0.0, 1.0), uMood).r,
                        ramp(t, uMood).g,
                        ramp(clamp(t - 0.014, 0.0, 1.0), uMood).b);
    float grain = hash(floor(fc / 2.0) + 17.0) - 0.5;
    col += grain * 0.08 * (1.0 - 0.5 * dot(col, float3(0.333)));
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
    val effect = remember(kind) { runCatching { RuntimeEffect.makeForShader(SKSL) }.getOrNull() }
    val builder = remember(effect) { effect?.let { runCatching { RuntimeShaderBuilder(it) }.getOrNull() } }
    if (builder == null) {
        CanvasBloom(kind, phase, board, modifier)
        return
    }
    var failed by remember(kind) { mutableStateOf(false) }
    if (failed) {
        CanvasBloom(kind, phase, board, modifier)
        return
    }
    val paint = remember { Paint() }
    Canvas(modifier) {
        runCatching {
            builder.uniform("uRes", size.width, size.height)
            builder.uniform("uTime", phase * 20f)
            builder.uniform("uKind", kind.ordinal.toFloat())
            builder.uniform("uTilt", tilt.x, tilt.y)
            builder.uniform("uMood", mood.ordinal.toFloat())
            paint.shader = builder.makeShader()
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(Rect.makeWH(size.width, size.height), paint)
            }
        }.onFailure {
            failed = true
        }
    }
}
