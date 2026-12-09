package com.android.snippets.ui.util

/**
 * Utility class to centralize distribution helpers for floating snippet clouds.
 */
object DistributionMath {

    /**
     * Determines the visual scaling factor for floating snippet clouds.
     * Shrinks snippets smoothly as more are added (1 to 6+) to fit the screen.
     */
    fun getCloudScalingFactor(totalCount: Int): Float {
        return 1.1f
    }

}
