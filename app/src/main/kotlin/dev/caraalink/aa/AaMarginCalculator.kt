package dev.caraalink.aa

/**
 * Margin (crop) math for fitting an AA resolution onto the car's real panel
 * aspect ratio. Extracted from [AaServiceDiscovery] for navigability.
 */
object AaMarginCalculator {

    private const val ASPECT_EPSILON = 0.01f

    /**
     * Crops [resolution]'s content area down to the car's real aspect ratio,
     * so AA letterboxes/pillarboxes to the *exact* shape the car wants
     * instead of a generic 16:9. Which axis gets cropped follows directly
     * from comparing aspect ratios -- that part is just geometry. What's
     * NOT confirmed (claude/roadmap.md) is whether AA's `width_margin`/
     * `height_margin` wire fields mean "total pixels to remove" (this
     * function's assumption) or "pixels to remove per side" (which would
     * make the real crop twice as deep as computed here). Wrong in the
     * worst case means an imperfect crop, never a crash -- this replaces
     * the old manual "Test height_margin" debug probe now that the
     * direction/magnitude is at least derived from real numbers instead of
     * a hand-typed guess, but the per-side-vs-total question is still open.
     */
    fun autoMargin(resolution: AaServiceDiscovery.AaResolution, carWidth: Int, carHeight: Int): Pair<Int, Int> {
        if (carWidth <= 0 || carHeight <= 0) return 0 to 0
        val carAspect = carWidth.toFloat() / carHeight
        val resAspect = resolution.width.toFloat() / resolution.height
        return when {
            resAspect > carAspect + ASPECT_EPSILON -> {
                val desiredWidth = (resolution.height * carAspect).toInt()
                (resolution.width - desiredWidth).coerceAtLeast(0) to 0
            }
            resAspect < carAspect - ASPECT_EPSILON -> {
                val desiredHeight = (resolution.width / carAspect).toInt()
                0 to (resolution.height - desiredHeight).coerceAtLeast(0)
            }
            else -> 0 to 0
        }
    }
}
