package com.os4.musiccover;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Xfermode;
import android.graphics.drawable.Drawable;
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

    /** The meter's own charging bolt, centred in the battery's body (its width less the cap). */
    private static void bolt(View icon, Canvas c, int color) {
        View meter = meterOf(icon);
        if (meter == null) return;
        try {
            int id = (int) meter.getClass().getMethod("getHollowChargingIconId").invoke(meter);
            Drawable d = icon.getContext().getDrawable(id);
            if (d == null) return;
            d = d.mutate();
            d.setTint(color);
            int bodyW = icon.getWidth() - (Integer) Xp.getObjectField(icon, "batteryLevelTranX");
            int h = Math.round(icon.getHeight() * 0.7f);
            int w = d.getIntrinsicHeight() > 0 ? h * d.getIntrinsicWidth() / d.getIntrinsicHeight() : h;
            int l = (bodyW - w) / 2, t = (icon.getHeight() - h) / 2;
            d.setBounds(l, t, l + w, t + h);
            d.draw(c);
        } catch (Throwable t) {
            Xp.log(Main.TAG + "battery fill bolt: " + t);
        }
    }

    private static View meterOf(View icon) {
        for (Object p = icon.getParent(); p instanceof View; p = ((View) p).getParent()) {
            if (p.getClass().getName().endsWith("MiuiBatteryMeterView")) return (View) p;
        }
        return null;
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
