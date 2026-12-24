// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Developed with the assistance of Anthropic Claude.
package com.os4.musiccover

import android.content.res.Resources
import android.util.TypedValue
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES20
import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Inflater

/**
 * Liquid glass drawn by the wallpaper process, over the frame it has just rendered: the glass
 * bends the very pixels on screen. SystemUI only says where its parts are (see SystemLiquidGlass).
 */
internal object WallpaperGlass {
    /** Screen width and height, then [PANE] numbers per pane, all in screen pixels. */
    @Volatile private var panes: FloatArray? = null
    const val PANE = 15

    // Not 0: the wallpaper's own quad lives there, and turning it off blacks the wallpaper out.
    private const val ATTR = 6
    private class Mask(val width: Int, val height: Int, val alpha: ByteArray) {
        var texture = 0
    }

    private val masks = ConcurrentHashMap<Int, Mask>()

    @JvmStatic fun mask(id: Int, width: Int, height: Int, packed: ByteArray?) {
        if (id <= 0 || width !in 1..2048 || height !in 1..2048 || packed == null) return
        val alpha = ByteArray(width * height * 2)
        val inflater = Inflater()
        val length = runCatching {
            inflater.setInput(packed)
            inflater.inflate(alpha)
        }.getOrDefault(0)
        inflater.end()
        if (length != alpha.size) return
        // shortcut: the old texture of a redrawn digit is left until the context goes.
        if (masks.size > 32) masks.clear()
        masks[id] = Mask(width, height, alpha)
    }

    private var context: EGLContext? = null
    private var program = 0
    private var copy = 0
    private var broken = false
    private val uniforms = HashMap<String, Int>()
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder())
        .asFloatBuffer().put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))

    // The window manager shows the lock wallpaper a little enlarged, about a point 40% down.
    // shortcut: the resting zoom-out of 0.75 and that point were measured on a Xiaomi 17 Pro;
    // the glass drifts while the zoom animates.
    private val zoom: Float by lazy {
        val res = Resources.getSystem()
        val id = res.getIdentifier("config_wallpaperMaxScale", "dimen", "android")
        val max = if (id != 0) TypedValue().also { res.getValue(id, it, true) }.float else 1f
        1f + (max - 1f) * 0.25f
    }

    @JvmStatic fun set(values: FloatArray?) {
        panes = values?.takeIf { it.size >= 2 + PANE && (it.size - 2) % PANE == 0 }
    }

    /** On the GL thread, after the frame. */
    @JvmStatic fun draw() {
        val all = panes ?: return
        if (broken) return
        val viewport = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, viewport, 0)
        val width = viewport[2]
        val height = viewport[3]
        if (width <= 0 || height <= 0) return
        fun get(name: Int) = IntArray(1).also { GLES20.glGetIntegerv(name, it, 0) }[0]
        val oldProgram = get(GLES20.GL_CURRENT_PROGRAM)
        val oldActive = get(GLES20.GL_ACTIVE_TEXTURE)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val oldTexture = get(GLES20.GL_TEXTURE_BINDING_2D)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        val oldSecond = get(GLES20.GL_TEXTURE_BINDING_2D)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val oldBuffer = get(GLES20.GL_ARRAY_BUFFER_BINDING)
        val oldVao = get(GLES30.GL_VERTEX_ARRAY_BINDING)
        val blend = GLES20.glIsEnabled(GLES20.GL_BLEND)
        val from = IntArray(4).also {
            it[0] = get(GLES20.GL_BLEND_SRC_RGB); it[1] = get(GLES20.GL_BLEND_DST_RGB)
            it[2] = get(GLES20.GL_BLEND_SRC_ALPHA); it[3] = get(GLES20.GL_BLEND_DST_ALPHA)
        }
        try {
            if (!prepare()) return
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, copy)
            GLES20.glCopyTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGB,
                viewport[0], viewport[1], width, height, 0)
            // The smaller copies are what the blur reads.
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            GLES20.glUseProgram(program)
            if (oldVao != 0) GLES30.glBindVertexArray(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glEnableVertexAttribArray(ATTR)
            quad.position(0)
            GLES20.glVertexAttribPointer(ATTR, 2, GLES20.GL_FLOAT, false, 0, quad)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA,
                GLES20.GL_ZERO, GLES20.GL_ONE)
            val sx = width / all[0] / zoom
            val sy = height / all[1] / zoom
            // Where the zoom's fixed point is, in surface pixels.
            val ox = width * 0.5f * (1 - 1 / zoom)
            val oy = height * 0.4f * (1 - 1 / zoom)
            fun u(name: String) = uniforms.getOrPut(name) { GLES20.glGetUniformLocation(program, name) }
            GLES20.glUniform1i(u("uArt"), 0)
            GLES20.glUniform1i(u("uMask"), 1)
            GLES20.glUniform2f(u("uScreen"), width.toFloat(), height.toFloat())
            var at = 2
            while (at + PANE <= all.size) {
                val p = all.copyOfRange(at, at + PANE)
                at += PANE
                val w = p[2] * sx
                val h = p[3] * sy
                val half = minOf(w, h) / 2
                GLES20.glUniform4f(u("uRect"), ox + p[0] * sx, oy + p[1] * sy, w, h)
                GLES20.glUniform1f(u("uRadius"), minOf(p[4] * sx, half))
                GLES20.glUniform1f(u("uBevel"), minOf(p[5] * sx, half).coerceAtLeast(1f))
                GLES20.glUniform1f(u("uRefraction"), p[6] * sx)
                GLES20.glUniform1f(u("uBlur"), p[7] * sx)
                GLES20.glUniform1f(u("uDispersion"), p[8])
                GLES20.glUniform1f(u("uSaturation"), p[9])
                GLES20.glUniform1f(u("uTint"), p[10])
                GLES20.glUniform1f(u("uHighlight"), p[11])
                val angle = Math.toRadians(p[12].toDouble())
                GLES20.glUniform2f(u("uLight"), Math.cos(angle).toFloat(), Math.sin(angle).toFloat())
                GLES20.glUniform1f(u("uAlpha"), p[13])
                val shape = masks[p[14].toInt()]
                if (p[14] > 0 && shape == null) continue
                GLES20.glUniform1f(u("uShaped"), if (shape == null) 0f else 1f)
                if (shape != null) {
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                    if (shape.texture == 0) upload(shape) else GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shape.texture)
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                    GLES20.glUniform2f(u("uTexel"), 1f / shape.width, 1f / shape.height)
                }
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
            GLES20.glDisableVertexAttribArray(ATTR)
        } finally {
            GLES20.glBlendFuncSeparate(from[0], from[1], from[2], from[3])
            if (!blend) GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, oldBuffer)
            if (oldVao != 0) GLES30.glBindVertexArray(oldVao)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oldSecond)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, oldTexture)
            GLES20.glActiveTexture(oldActive)
            GLES20.glUseProgram(oldProgram)
        }
    }

    private fun upload(mask: Mask) {
        mask.texture = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mask.texture)
        val aligned = IntArray(1).also { GLES20.glGetIntegerv(GLES20.GL_UNPACK_ALIGNMENT, it, 0) }[0]
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA, mask.width, mask.height, 0,
            GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(mask.alpha))
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, aligned)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun prepare(): Boolean {
        val now = EGL14.eglGetCurrentContext()
        // A new context can come back with the old handle, and then our names are someone else's.
        if (now == context && GLES20.glIsProgram(program) && GLES20.glGetUniformLocation(program, "uArt") >= 0) return true
        context = now
        uniforms.clear()
        masks.values.forEach { it.texture = 0 }
        fun shader(type: Int, source: String) = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, source)
            GLES20.glCompileShader(it)
        }
        val vertex = shader(GLES20.GL_VERTEX_SHADER, VERTEX)
        val fragment = shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glBindAttribLocation(program, ATTR, "aCorner")
        GLES20.glLinkProgram(program)
        val linked = IntArray(1).also { GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, it, 0) }[0]
        if (linked == 0) {
            broken = true
            Xp.w("MCGlass: shader: " + GLES20.glGetShaderInfoLog(fragment) + GLES20.glGetProgramInfoLog(program))
            return false
        }
        copy = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, copy)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return true
    }

    // uRect and vAt are screen pixels from the top left; the frame buffer counts from the bottom.
    private const val VERTEX = """
attribute vec2 aCorner;
uniform vec4 uRect;
uniform vec2 uScreen;
varying vec2 vAt;
void main() {
    vAt = uRect.xy + aCorner * uRect.zw;
    vec2 clip = vAt / uScreen * 2.0 - 1.0;
    gl_Position = vec4(clip.x, -clip.y, 0.0, 1.0);
}
"""

    // The lens of HyperLiquidGlass, in GLSL.
    private const val FRAGMENT = """
precision highp float;
uniform sampler2D uArt;
uniform vec4 uRect;
uniform vec2 uScreen;
uniform float uRadius, uBevel, uRefraction, uBlur, uDispersion, uSaturation, uTint, uHighlight, uAlpha;
uniform vec2 uLight;
uniform sampler2D uMask;
uniform float uShaped;
varying vec2 vAt;

uniform vec2 uTexel;

vec3 behind(vec2 at) {
    float level = max(log2(max(uBlur, 1.0) / 3.0), 0.0);
    vec2 uv = vec2(at.x / uScreen.x, 1.0 - at.y / uScreen.y);
    if (uBlur < 0.5) return texture2D(uArt, uv).rgb;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 2.39996;
        float r = uBlur * sqrt((float(i) + 0.5) / 12.0);
        sum += texture2D(uArt, uv + vec2(cos(a), sin(a)) * r / uScreen, level).rgb;
    }
    return sum / 12.0;
}

void main() {
    vec2 halfSize = uRect.zw * 0.5;
    vec2 p = vAt - uRect.xy - halfSize;
    vec2 q = abs(p) - (halfSize - vec2(uRadius));
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uRadius;
    float cover, x, line;
    vec2 normal;
    if (uShaped > 0.5) {
        vec2 uv = (vAt - uRect.xy) / uRect.zw;
        cover = texture2D(uMask, uv).a;
        if (cover <= 0.0) discard;
        // The mask carries a smooth depth with the shape, so the slope has no grain in it.
        vec2 apart = uTexel * 2.0;
        float inside = texture2D(uMask, uv).r;
        vec2 slant = vec2(texture2D(uMask, uv + vec2(apart.x, 0.0)).r - texture2D(uMask, uv - vec2(apart.x, 0.0)).r,
            texture2D(uMask, uv + vec2(0.0, apart.y)).r - texture2D(uMask, uv - vec2(0.0, apart.y)).r);
        normal = length(slant) > 0.004 ? -normalize(slant) : vec2(0.0);
        x = clamp(2.0 * (1.0 - inside), 0.0, 1.0);
        line = smoothstep(0.55, 1.0, x) * step(0.001, length(normal));
    } else {
        cover = clamp(0.5 - d, 0.0, 1.0);
        if (cover <= 0.0) discard;
        x = 1.0 - clamp(-d / uBevel, 0.0, 1.0);
        float r = min(uRadius * 1.5, min(halfSize.x, halfSize.y));
        vec2 o = abs(p) - (halfSize - vec2(r));
        vec2 away = (o.x > 0.0 || o.y > 0.0) ? normalize(max(o, 0.0))
            : vec2(step(o.y, o.x), 1.0 - step(o.y, o.x));
        normal = sign(p) * away;
        line = 1.0 - smoothstep(0.0, 2.5, -d);
    }
    float slope = 1.0 - sqrt(1.0 - x * x);
    // Never further than the part is thick: past that it shows a mirrored jumble.
    float reach = uShaped > 0.5 ? uBevel : min(halfSize.x, halfSize.y) * 0.6;
    vec2 bend = -normal * slope * min(uRefraction, reach);

    vec3 color = behind(vAt + bend);
    if (uDispersion > 0.0 && slope > 0.0) {
        color.r = behind(vAt + bend * (1.0 - uDispersion)).r;
        color.b = behind(vAt + bend * (1.0 + uDispersion)).b;
    }
    color = mix(vec3(dot(color, vec3(0.213, 0.715, 0.072))), color, uSaturation);
    color = mix(color, vec3(1.0), uTint);
    float facing = dot(normal, uLight);
    color += line * uHighlight * facing * facing * (facing > 0.0 ? 1.0 : 0.6);
    gl_FragColor = vec4(min(color, 1.0), 1.0) * cover * uAlpha;
}
"""
}
