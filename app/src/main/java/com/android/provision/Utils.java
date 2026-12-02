package com.android.provision;

/**
 * Stands in for Provision's own Utils when ProvisionGlow loads Provision's render classes. The
 * real one's static init reads miui.util.DeviceLevel fields that only a system-uid process can
 * see, and the render classes only ever ask it this one question.
 */
public final class Utils {
    private Utils() {}

    public static boolean isTabletDevice() {
        return false;
    }
}
