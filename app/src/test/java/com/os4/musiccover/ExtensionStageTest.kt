package com.os4.musiccover

import com.os4.musiccover.ui.screen.extensions.stageLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class ExtensionStageTest {
    @Test fun declaredThenSuffixThenFallback() {
        assertEquals("Stable", stageLabel("stable", "1.0.0-beta", "Alpha"))
        assertEquals("Beta", stageLabel(null, "0.4.0-beta", "Alpha"))
        assertEquals("Alpha", stageLabel("nonsense", "0.2.0", "Alpha"))
        assertEquals("Beta", stageLabel(null, null, "Beta"))
    }
}
