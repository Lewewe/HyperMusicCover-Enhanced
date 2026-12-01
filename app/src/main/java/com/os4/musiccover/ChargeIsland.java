package com.os4.musiccover;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Charging island (Extras, Main.sChargeIsland): plugging in on the lock screen shows HyperOS's
 * own charging island, as it does everywhere else and as an iPhone does, instead of the
 * full-screen charging animation.
 *
 * MiuiChargeController.showChargeAnimation puts the animation up; it is skipped. The island is
 * DeviceNotificationListenerImpl's: its battery callback builds the "charge" island but only
 * while the keyguard is not showing, so for the length of that callback it is told it is not.
 */
final class ChargeIsland {

    private ChargeIsland() {
    }

    /** Inside the island's battery callback (main thread). */
    private static boolean sInCallback;
    private static final Set<Class<?>> sHooked = Collections.synchronizedSet(new HashSet<>());

    static void install(ClassLoader cl) {
        try {
            Xp.hookAll(Xp.findClass("com.miui.charge.MiuiChargeController", cl), "showChargeAnimation",
                    chain -> Main.sChargeIsland ? null : chain.proceed());
            Xp.hookAll(Xp.findClass("com.android.systemui.devicenotification.listener."
                    + "DeviceNotificationListenerImpl$initBatteryListener$1", cl), "onRefreshBatteryInfo", chain -> {
                if (!Main.sChargeIsland) return chain.proceed();
                Object impl = Xp.getObjectField(chain.getThisObject(), "this$0");
                lie(Xp.getObjectField(impl, "keyguardUpdateMonitorInjector").getClass());
                sInCallback = true;
                try {
                    return chain.proceed();
                } finally {
                    sInCallback = false;
                }
            });
            Xp.log(Main.TAG + "charging island hooked");
        } catch (Throwable t) {
            Xp.log(Main.TAG + "charging island not hooked: " + t);
        }
    }

    /** The injector's isKeyguardShowing answers false inside the callback, once per class. */
    private static void lie(Class<?> c) {
        if (!sHooked.add(c)) return;
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals("isKeyguardShowing") && m.getParameterCount() == 0) {
                    Xp.hook(m, chain -> sInCallback ? Boolean.FALSE : chain.proceed());
                    return;
                }
            }
        }
        Xp.log(Main.TAG + "charging island: no isKeyguardShowing on " + c.getName());
    }
}
