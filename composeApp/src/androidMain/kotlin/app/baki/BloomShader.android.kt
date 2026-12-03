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
import androidx.compose.ui.graphics.ShaderBrush

private const val AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uKind;
uniform float3 uBase;
uniform float3 uA;
uniform float3 uB;
uniform float3 uC;
uniform float3 uCore;
uniform float3 uRed;
uniform float3 uCyan;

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
float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.03 + float2(13.7, 7.1);
        a *= 0.5;
    }
    return v;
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
float3 ramp(float t) {
    float3 bg = float3(0.055, 0.059, 0.055);
    float3 green = float3(0.169, 0.416, 0.118);
    float3 coral = float3(0.941, 0.345, 0.290);
    float3 violet = float3(0.482, 0.482, 0.969);
    float3 ice = float3(0.769, 0.945, 1.0);
    float3 c = bg * bg;
    c = mix(c, green * green, smoothstep(0.05, 0.34, t));
    c = mix(c, coral * coral, smoothstep(0.34, 0.50, t));
    c = mix(c, violet * violet, smoothstep(0.52, 0.76, t));
    c = mix(c, ice * ice, smoothstep(0.72, 0.95, t));
    return sqrt(c);
}
float capAt(float t, float2 c, float2 halfSize, float2 uv, float soft, float cap) {
    float2 q = abs(uv - c) - halfSize;
    float sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
    float k = smoothstep(0.0, soft, sd);
    return t * mix(cap, 1.0, k);
}
half4 main(float2 fc) {
    float2 uv = (fc - 0.5 * uRes) / uRes.y;
    float asp = uRes.x / uRes.y;
    float phase = uTime * 0.314159;
    float s = sin(phase);
    float c = cos(phase);
    float2 q = uv * 1.1;
    float2 w = float2(fbm2(q + 0.10 * float2(c, s)), fbm2(q + float2(5.2, 1.3) + 0.10 * float2(-s, c)));
    float2 p = uv + 0.40 * (w - 0.5);

    float2 a0 = float2((0.30 - 0.5) * asp, 0.62 - 0.5);
    float2 a1 = float2((1.15 - 0.5) * asp, 0.20 - 0.5);
    float2 b0 = float2((-0.12 - 0.5) * asp, 1.18 - 0.5);
    float2 b1 = float2((0.72 - 0.5) * asp, 1.02 - 0.5);
    float3 ra = ribbon(p, a0, a1, 0.12, 0.26);
    float3 rb = ribbon(p, b0, b1, 0.22, 0.16);
    float fa = clamp(prof(ra.x) * (0.72 + 0.38 * sin(3.14159 * ra.z)), 0.0, 1.0);
    float fb = clamp(0.85 * prof(rb.x) * (0.80 + 0.20 * sin(3.14159 * rb.z)), 0.0, 1.0);
    float f = 1.0 - (1.0 - fa) * (1.0 - fb);

    float streak = mix(rb.y, ra.y, fa / (fa + fb + 0.001));
    float t = f + 0.35 * sin(4.5 * streak + 3.0 * w.x + phase) * f * (1.0 - f);
    t = clamp(t, 0.0, 0.93);

    float2 numCentre = float2((0.46 - 0.5) * asp, 0.02);
    float r = length((uv - numCentre) / float2(0.38 * asp, 0.31));
    float keep = smoothstep(0.58, 1.12, r);
    t = t * mix(0.22, 1.0, keep);
    t = clamp(t, 0.0, 1.0);

    float3 col = float3(ramp(clamp(t + 0.012, 0.0, 1.0)).r,
                        ramp(t).g,
                        ramp(clamp(t - 0.012, 0.0, 1.0)).b);
    float grain = hash(floor(fc / 2.0) + 17.0) - 0.5;
    col += grain * 0.08 * (1.0 - 0.5 * dot(col, float3(0.333)));
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}

"""

@Composable
actual fun PlatformBloom(kind: BloomKind, phase: Float, board: BakiBoardColors, modifier: Modifier) {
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
            shader.setFloatUniform("uBase", board.face.red, board.face.green, board.face.blue)
            // Cover-bloom spectrum only: violet -> acid green -> cyan -> white core.
            shader.setFloatUniform("uA", 0.72f, 0.96f, 0.24f)
            shader.setFloatUniform("uB", 0.18f, 0.88f, 1.00f)
            shader.setFloatUniform("uC", 0.56f, 0.30f, 0.96f)
            shader.setFloatUniform("uCore", 0.94f, 1.00f, 1.00f)
            shader.setFloatUniform("uRed", 1.00f, 0.24f, 0.12f)
            shader.setFloatUniform("uCyan", 0.28f, 1.00f, 0.94f)
            drawRect(brush = brush)
        }.onFailure {
            Log.e("BakiBloom", "AGSL draw failed", it)
            failed = true
        }
    }
}
