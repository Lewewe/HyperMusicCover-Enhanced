// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import org.junit.Assert.assertEquals
import org.junit.Test

class LockWidgetSpecTest {
    @Test fun roundTrips() {
        val s = "battery:1,alarm:1,weather:2"
        assertEquals(s, LockWidgetSpec.encode(LockWidgetSpec.parse(s)))
    }

    @Test fun dropsUnknownRepeatsAndOverflow() {
        val slots = LockWidgetSpec.parse("torch:1,weather:2,weather:1,battery:2,alarm:1")
        assertEquals(listOf(LockWidgetSlot("weather", true), LockWidgetSlot("battery", true)), slots)
        assertEquals(4, LockWidgetSpec.units(slots))
    }

    @Test fun emptyAndNullAreEmpty() {
        assertEquals(emptyList<LockWidgetSlot>(), LockWidgetSpec.parse(null))
        assertEquals(emptyList<LockWidgetSlot>(), LockWidgetSpec.parse(""))
    }

    @Test fun picksTheDeviceIcon() {
        assertEquals("ic_earbuds_advanced", LockWidgets.iconName(0x418, true))
        assertEquals("ic_bt_headphones_a2dp", LockWidgets.iconName(0x418, false))
        assertEquals("ic_bt_car", LockWidgets.iconName(0x420, false))
        assertEquals("ic_hotspot_watch", LockWidgets.iconName(0x704, false))
        assertEquals("ic_bt_pointing_hid", LockWidgets.iconName(0x580, false))
        assertEquals("ic_bt_misc_hid", LockWidgets.iconName(0x540, false))
        assertEquals("ic_bt_bluetooth", LockWidgets.iconName(0, false))
    }
}
