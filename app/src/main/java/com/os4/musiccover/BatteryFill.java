package com.os4.musiccover;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Xfermode;
import android.graphics.Path;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Battery fill (Extras, Main.sBatteryFill): HyperOS's number-in-the-battery icon keeps its level
 * fill but drops the number, as iOS 27 draws it; while charging the bolt sits inside the battery
 * instead of beside it.
 *
 * MiuiHollowBatteryMeterIconView draws the fill as bitmaps, then the number twice: punched out
 * with a CLEAR paint, then painted with textPaint. Both paints draw with DST for the frame, so
 * nothing of the number lands. MiuiBatteryMeterView shows its own bolt view beside the icon.
 */
final class BatteryFill {

    private BatteryFill() {
    }

    private static final String PKG = "com.android.systemui.statusbar.views.";
    private static final Xfermode KEEP = new PorterDuffXfermode(PorterDuff.Mode.DST);

    private static final Set<View> sIcons = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> sMeters = Collections.newSetFromMap(new WeakHashMap<>());

    static void install(ClassLoader cl) {
        try {
            Xp.hookAll(Xp.findClass(PKG + "MiuiHollowBatteryMeterIconView", cl), "onDraw", chain -> {
                View icon = (View) chain.getThisObject();
                sIcons.add(icon);
                if (!Main.sBatteryFill) return chain.proceed();
                Paint text = (Paint) Xp.getObjectField(icon, "textPaint");
                Paint hollow = (Paint) Xp.getObjectField(icon, "hollowTextPaint");
                Xfermode t = text.getXfermode(), h = hollow.getXfermode();
                text.setXfermode(KEEP);
                hollow.setXfermode(KEEP);
                Object r;
                try {
                    r = chain.proceed();
                } finally {
                    text.setXfermode(t);
                    hollow.setXfermode(h);
                }
                if (Boolean.TRUE.equals(Xp.getObjectField(icon, "charging")) || Boolean.TRUE.equals(Xp.getObjectField(icon, "quickCharging"))) {
                    bolt(icon, (Canvas) chain.getArgs().get(0), text.getColor());
                }
                return r;
            });
            Xp.hookAll(Xp.findClass(PKG + "MiuiBatteryMeterView", cl), "updateChargeAndText", chain -> {
                Object r = chain.proceed();
                View meter = (View) chain.getThisObject();
                sMeters.add(meter);
                // Style 1 is the number-in-the-battery one, the only style with this icon.
                if (Main.sBatteryFill && (Integer) Xp.getObjectField(meter, "mBatteryStyle") == 1) {
                    ((View) Xp.getObjectField(meter, "mBatteryChargingView")).setVisibility(View.GONE);
                }
                return r;
            });
            Xp.log(Main.TAG + "battery fill hooked");
        } catch (Throwable t) {
            Xp.log(Main.TAG + "battery fill not hooked: " + t);
        }
    }

    /** iOS 27's bolt on a unit box, x by its height: top right down to bottom left. */
    private static final float[] BOLT = {
            0.40f, 0f, 0.02f, 0.58f, 0.27f, 0.58f, 0.20f, 1f, 0.60f, 0.40f, 0.35f, 0.40f};

    /**
     * A bolt that fits snugly in the body, outline and all, in its middle (its width less the cap), with a
     * clear outline knocked out of the fill round it, as iOS 27 draws it. The view draws in a
     * layer of its own (its number is knocked out the same way), so CLEAR shows what is behind.
     */
    private static void bolt(View icon, Canvas c, int color) {
        int bodyW = icon.getWidth() - (Integer) Xp.getObjectField(icon, "batteryLevelTranX");
        // HyperOS's body is about 0.6 as tall as it is wide (MIX Flip: 64 x 38 px).
        float bodyH = Math.min(icon.getHeight(), bodyW * 0.6f);
        float h = bodyH * 0.76f; // with its outline, just inside the body
        float l = (bodyW - 0.62f * h) / 2f, t = (icon.getHeight() - h) / 2f;
        Path path = new Path();
        for (int i = 0; i < BOLT.length; i += 2) {
            float x = l + BOLT[i] * h, y = t + BOLT[i + 1] * h;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        p.setStrokeWidth(bodyH * 0.16f);
        c.drawPath(path, p);
        p.setXfermode(null);
        p.setColor(color);
        p.setStrokeWidth(bodyH * 0.04f); // rounds the tips a little
        c.drawPath(path, p);
    }

    /** The switch flipped: every meter re-decides its bolt, every icon redraws. */
    static void apply() {
        Main.main().post(() -> {
            for (View m : new ArrayList<>(sMeters)) {
                try {
                    m.getClass().getMethod("updateChargeAndText").invoke(m);
                } catch (Throwable t) {
                    Xp.log(Main.TAG + "battery fill refresh: " + t);
                }
            }
            for (View i : new ArrayList<>(sIcons)) i.invalidate();
        });
    }
}
