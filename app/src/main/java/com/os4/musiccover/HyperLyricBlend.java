// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover;

import android.graphics.*;

/** Music widget palette mapped to HMC's own glyph masks, without a second blur pass. */
final class HyperLyricBlend {
    private int[] palette;
    private int tint, width;
    private float top, bottom, shift;
    private final Matrix matrix = new Matrix();
    LinearGradient shader;
    private Shader previousMask, combined;

    boolean active() { return shader != null; }
    void clear() { shader = null; combined = previousMask = null; palette = null; }

    void prepare(int[] colors, int fallback, int w, float y0, float y1, long position) {
        if (w <= 0 || y1 <= y0) { clear(); return; }
        if (shader == null || palette != colors || tint != fallback || width != w) {
            palette = colors;
            tint = fallback;
            width = w;
            int first = colors != null && colors.length > 0 ? colors[0] : fallback;
            int second = colors != null && colors.length > 1 ? colors[1] : first;
            int third = colors != null && colors.length > 2 ? colors[2] : second;
            float[] hsv = new float[3];
            Color.colorToHSV(first, hsv);
            float hue = hsv[0];
            int a = pastel(first, hue, -14f, .43f);
            int b = pastel(second, hue, 18f, .24f);
            int c = pastel(third, hue, 39f, .36f);
            shader = new LinearGradient(0,0,w,w*.62f,new int[]{a,b,c},null,Shader.TileMode.MIRROR);
            combined = previousMask = null;
        }
        top = y0;
        bottom = y1;
        shift = .27f * w * (float)Math.sin(position * .00055);
    }

    private static int pastel(int rgb, float base, float delta, float sat) {
        float[] hsv = new float[3];
        Color.colorToHSV(rgb,hsv);
        if (hsv[1] < .1f || hsv[2] < .12f || Math.abs(hsv[0]-base)<12f) hsv[0] = base;
        hsv[0] = (hsv[0]+delta+360f)%360f;
        hsv[1] = rgb == 0 ? 0f : sat;
        hsv[2] = 1f;
        return Color.HSVToColor(hsv);
    }

    void place(float x, float y, float scale, float pivot) {
        float inv = 1f/Math.max(.01f,scale);
        matrix.setScale(inv,inv*(bottom-top)/width);
        matrix.postTranslate((shift-x-pivot)*inv+pivot,(top-y)*inv);
        shader.setLocalMatrix(matrix);
    }

    Shader mask(Shader alpha) {
        if (alpha == null) return shader;
        if (previousMask != alpha) {
            combined = new ComposeShader(shader,alpha,PorterDuff.Mode.DST_IN);
            previousMask = alpha;
        }
        return combined;
    }
}
