package com.os4.musiccover

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandLightHoldTest {
    @Test fun horizontalSwipeStartsOnFirstMeaningfulMove() {
        val gesture = IslandHorizontalSwipe()
        gesture.start(20f, 20f, 8)
        assertTrue(gesture.move(25f, 20f))
        assertTrue(gesture.move(20f, 20f))
    }

    @Test fun touchWithoutMovementAndTapJitterDoNotLight() {
        val gesture = IslandHorizontalSwipe()
        gesture.start(20f, 20f, 8)
        assertFalse(gesture.move(20f, 20f))
        assertFalse(gesture.move(22f, 22f))
    }

    @Test fun verticalSwipeStaysNativeEvenIfItThenMovesSideways() {
        val gesture = IslandHorizontalSwipe()
        gesture.start(20f, 20f, 8)
        assertFalse(gesture.move(21f, 29f))
        assertFalse(gesture.move(40f, 29f))
    }

    @Test fun resetKeepsPreviousSwipeFromOwningTheNextTouch() {
        val gesture = IslandHorizontalSwipe()
        gesture.start(20f, 20f, 8)
        assertTrue(gesture.move(25f, 20f))
        gesture.reset()
        assertFalse(gesture.move(40f, 20f))
    }
}
