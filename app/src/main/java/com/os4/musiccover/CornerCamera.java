package com.os4.musiccover;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

/**
 * The MIX Flip outer screen's camera page, the Xiaomi 17 Pro rear screen's way: a black camera
 * page with the shutter and gallery drawn on it slides in from the lenses' side under the finger,
 * the lock screen behind it blurring as it comes. The OEM's own drag runs underneath, hidden,
 * and still decides whether the camera opens; this is only what is seen.
 */
final class CornerCamera {

    private CornerCamera() {
    }

    private static Page sPage;
    private static boolean sFromRight;
    private static float sProgress;
    private static ValueAnimator sSettle;

    /** A swipe went down beside the lenses: the page waits off the screen on their side. */
    static void down(View root, boolean fromRight) {
        if (!(root instanceof ViewGroup)) return;
        if (sSettle != null) sSettle.cancel();
        sFromRight = fromRight;
        if (sPage == null || sPage.getParent() != root) {
            remove();
            sPage = new Page(root);
            ((ViewGroup) root).addView(sPage, new ViewGroup.LayoutParams(-1, -1));
        }
        sPage.bringToFront();
        sPage.fromRight = fromRight;
        set(0f);
    }

    /** The finger [dist] px in from where it went down, towards the screen's middle. */
    static void move(float dist) {
        if (sPage == null) return;
        if (sSettle != null) sSettle.cancel();
        set(Math.max(0f, Math.min(1f, dist / Math.max(1, sPage.getWidth()))));
    }

    /** The finger left: the page fills the screen for the camera opening, or goes back. */
    static void up(boolean open) {
        if (sPage == null) return;
        if (sSettle != null) sSettle.cancel();
        ValueAnimator a = ValueAnimator.ofFloat(sProgress, open ? 1f : 0f);
        a.setDuration(open ? 260L : 220L);
        a.setInterpolator(new DecelerateInterpolator(1.6f));
        a.addUpdateListener(an -> set((float) an.getAnimatedValue()));
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(android.animation.Animator an) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(android.animation.Animator an) {
                if (cancelled) return;
                // Opening: left full until the camera is over it, then taken away under it.
                if (open && sPage != null) sPage.postDelayed(CornerCamera::remove, 1200L);
                else remove();
            }
        });
        sSettle = a;
        a.start();
    }

    private static void set(float p) {
        sProgress = p;
        Page page = sPage;
        if (page == null) return;
        float w = page.getWidth();
        page.setTranslationX((sFromRight ? 1f : -1f) * (1f - p) * w);
        page.setVisibility(p <= 0f ? View.INVISIBLE : View.VISIBLE);
        float r = p * 40f * page.getResources().getDisplayMetrics().density;
        RenderEffect blur = r < 1f ? null : RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP);
        ViewGroup root = (ViewGroup) page.getParent();
        if (root == null) return;
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            if (v != page) v.setRenderEffect(blur);
        }
    }

    private static void remove() {
        Page page = sPage;
        sPage = null;
        if (page == null || !(page.getParent() instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) page.getParent();
        root.removeView(page);
        for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setRenderEffect(null);
    }

    /** The camera page: black, rounded, the shutter and the gallery at its leading edge. */
    private static final class Page extends View {
        boolean fromRight;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final float dp;

        Page(View root) {
            super(root.getContext());
            dp = getResources().getDisplayMetrics().density;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setVisibility(INVISIBLE);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            fill.setColor(0xFF000000);
            box.set(0, 0, w, h);
            c.drawRoundRect(box, 28f * dp, 28f * dp, fill);
            float margin = 22f * dp;
            // The leading edge: the one the page comes in by, away from the lenses.
            float edge = fromRight ? margin : w - margin;
            float dir = fromRight ? 1f : -1f;
            // Shutter: a white disc in a white ring, at the bottom.
            float r = 22f * dp;
            float cx = edge + dir * r, cy = h - margin - r;
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, r, fill);
            fill.setColor(0xFF000000);
            c.drawCircle(cx, cy, r * 0.86f, fill);
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, r * 0.76f, fill);
            // Gallery: a rounded frame with a hill and a sun, at the top.
            float g = 13f * dp;
            float gx = edge + dir * g, gy = margin + g;
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(1.8f * dp);
            box.set(gx - g, gy - g, gx + g, gy + g);
            c.drawRoundRect(box, 5f * dp, 5f * dp, line);
            android.graphics.Path hill = new android.graphics.Path();
            hill.moveTo(gx - g * 0.7f, gy + g * 0.55f);
            hill.lineTo(gx - g * 0.15f, gy - g * 0.05f);
            hill.lineTo(gx + g * 0.25f, gy + g * 0.3f);
            hill.lineTo(gx + g * 0.45f, gy + g * 0.12f);
            hill.lineTo(gx + g * 0.7f, gy + g * 0.55f);
            c.drawPath(hill, line);
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(gx + g * 0.35f, gy - g * 0.35f, g * 0.14f, fill);
        }
    }
}
