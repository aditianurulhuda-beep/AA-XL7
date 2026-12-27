package dev.caraalink.aa

/**
 * Margin (crop) math for fitting an AA resolution onto the car's real panel
 * aspect ratio. Extracted from [AaServiceDiscovery] for navigability.
 */
object AaMarginCalculator {

    private const val ASPECT_EPSILON = 0.01f

    /** See [AaServiceDiscovery.autoMargin]. */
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
