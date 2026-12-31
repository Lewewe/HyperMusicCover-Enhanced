// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Behaviour modelled on HarmonyOS; no HarmonyOS code or assets are included.
package com.os4.musiccover

/**
 * HarmonyOS's capsule growing into its card, on MiniCardMorph's engine. From a recording
 * (2026-01-01): the two faces cross slowly in the middle of the travel, both part-transparent
 * and soft, rather than one handing over early.
 */
internal object HarmonyPillMorph : PillMorphStyle {
    override fun containerFrame(a: CoverMorphMotion.Box, b: CoverMorphMotion.Box,
                                progress: Float): CoverMorphMotion.Box {
        val p = progress.coerceIn(-0.3f, 1.3f)
        val sizeP = progress.coerceIn(-0.04f, 1.04f)
        val cx = lerp(a.cx(), b.cx(), p)
        val w = lerp(a.w, b.w, sizeP)
        // Held by the top edge: both layouts begin at the top, so their content lines up there.
        return CoverMorphMotion.Box(cx - w / 2f, lerp(a.y, b.y, p), w, lerp(a.h, b.h, sizeP))
    }

    override fun cornerRadius(pill: Float, card: Float, progress: Float) =
        lerp(pill, card, progress.coerceIn(0f, 1f))

    override fun faceProgress(progress: Float, spreadLed: Boolean) =
        if (spreadLed) kotlin.math.min(1f, progress * 1.6f) else progress

    override fun nativeIn(face: Float) = smooth(0.2f, 0.75f, face)
    override fun materialOut(face: Float) = 1f - smooth(0.4f, 0.85f, face)
    override fun earlyOut(face: Float) = 1f - smooth(0.1f, 0.55f, face)
    override fun pieceMix(progress: Float) = smooth(0f, 0.65f, progress)
    override fun pairedOut(face: Float) = 1f - smooth(0.8f, 0.92f, face)
    override fun circleIn(face: Float) = smooth(0.15f, 0.5f, face)

    override fun cardBlurFactor(progress: Float, media: Boolean, largeArtwork: Boolean, opening: Boolean,
                                mediaPillTap: Boolean) = when {
        largeArtwork && opening && mediaPillTap -> 1f
        largeArtwork -> 0f
        else -> 1f - smooth(0.35f, 0.9f, progress)
    }

    override fun pillBlurFactor(face: Float, media: Boolean, largeArtwork: Boolean, opening: Boolean) =
        if (largeArtwork) 0f else smooth(0.05f, 0.6f, face)

    override val landedFocusAt = 0.9f
    override val focusFadeMs = 300L
    override fun focusLeft(t: Float) = 1f - smooth(0f, 1f, t)

    override val blurDp = 9f
    override val nativeTextLead = 2f
    override val circleIconShare = 0.62f

    private fun smooth(start: Float, end: Float, value: Float): Float {
        val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
