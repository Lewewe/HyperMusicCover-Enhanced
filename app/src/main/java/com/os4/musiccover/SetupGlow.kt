package com.os4.musiccover

import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

/**
 * The setup screen's moving background, drawn by this app alone: soft colour lights drifting over
 * a pale wash that fades to white at the bottom, in the look of HyperOS setup. [intro] runs 0..1
 * and lights the screen up from black, outward from the logo.
 */
@Composable
internal fun SetupGlow(palette: List<Color>, intro: () -> Float, modifier: Modifier = Modifier) {
    val shader = remember { RuntimeShader(GLOW) }
    val brush = remember { ShaderBrush(shader) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    Spacer(modifier.fillMaxSize().drawBehind {
        shader.setFloatUniform("uSize", size.width, size.height)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uIntro", intro().coerceIn(0f, 1f))
        palette.forEachIndexed { i, c -> shader.setFloatUniform("uC$i", c.red, c.green, c.blue) }
        drawRect(brush)
    })
}

/** Base wash first, then four lights. */
internal val WelcomePalette = listOf(
    Color(0xFFE4E3F8), Color(0xFFA48BF2), Color(0xFF9DB6F6), Color(0xFFC3B0F6), Color(0xFFE8D3F4),
)
internal val DonePalette = listOf(
    Color(0xFFECE9F9), Color(0xFFB9A6F4), Color(0xFFAFC3F5), Color(0xFFCDBFF7), Color(0xFFEBDDF6),
)

private const val GLOW = """
uniform float2 uSize;
uniform float uTime;
uniform float uIntro;
uniform float3 uC0;
uniform float3 uC1;
uniform float3 uC2;
uniform float3 uC3;
uniform float3 uC4;

float3 light(float3 col, float2 p, float2 c, float r, float3 tint, float strength) {
    float2 d = p - c;
    return mix(col, tint, strength * exp(-dot(d, d) / (r * r)));
}

half4 main(float2 fc) {
    float2 uv = fc / uSize;
    float a = uSize.y / uSize.x;
    float2 p = float2(uv.x, uv.y * a);
    float t = uTime;
    float3 col = uC0;
    col = light(col, p, float2(0.30 + 0.22 * sin(t * 0.23), (0.20 + 0.10 * cos(t * 0.19)) * a), 0.55, uC1, 0.85);
    col = light(col, p, float2(0.78 + 0.18 * cos(t * 0.17 + 1.3), (0.14 + 0.09 * sin(t * 0.21 + 0.4)) * a), 0.50, uC2, 0.80);
    col = light(col, p, float2(0.55 + 0.25 * sin(t * 0.13 + 2.1), (0.42 + 0.08 * sin(t * 0.16 + 2.7)) * a), 0.45, uC3, 0.70);
    col = light(col, p, float2(0.20 + 0.15 * cos(t * 0.19 + 3.4), (0.55 + 0.07 * cos(t * 0.14 + 1.1)) * a), 0.40, uC4, 0.60);
    col = mix(col, float3(1.0), smoothstep(0.50, 0.97, uv.y));
    // From black, outward from the logo (41% down).
    float d = distance(p, float2(0.5, 0.41 * a));
    float k = clamp(uIntro * 2.6 - d, 0.0, 1.0);
    col *= k * k * (3.0 - 2.0 * k);
    // A little grain so the wide, soft ramps do not band.
    float n = fract(sin(dot(fc, float2(12.9898, 78.233))) * 43758.5453);
    return half4(half3(col + (n - 0.5) / 255.0), 1.0);
}
"""
