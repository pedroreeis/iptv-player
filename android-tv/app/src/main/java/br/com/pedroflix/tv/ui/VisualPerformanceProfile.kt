package br.com.pedroflix.tv.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

internal enum class VisualPerformanceTier {
    PREMIUM,
    BALANCED,
    REDUCED
}

/**
 * Keeps the same layout and visual language on every TV. Only effects whose
 * cost grows with GPU fill-rate (blurred shadows and higher sampling) vary.
 */
internal data class VisualPerformanceProfile(
    val tier: VisualPerformanceTier,
    val focusAnimationMs: Int,
    val navigationScale: Float,
    val cardScale: Float,
    val actionScale: Float,
    val useSoftGlow: Boolean,
    val useHighQualityImageSampling: Boolean
)

internal val LocalVisualPerformanceProfile = staticCompositionLocalOf {
    profileForTier(VisualPerformanceTier.BALANCED)
}

internal fun classifyVisualPerformance(
    isLowRamDevice: Boolean,
    memoryClassMb: Int,
    totalMemoryBytes: Long
): VisualPerformanceTier {
    val totalMemoryMb = if (totalMemoryBytes > 0) totalMemoryBytes / (1024L * 1024L) else 0L
    return when {
        isLowRamDevice || memoryClassMb in 1..128 || totalMemoryMb in 1..1_535 ->
            VisualPerformanceTier.REDUCED

        memoryClassMb >= 256 && (totalMemoryMb == 0L || totalMemoryMb >= 3_072L) ->
            VisualPerformanceTier.PREMIUM

        else -> VisualPerformanceTier.BALANCED
    }
}

internal fun profileForTier(tier: VisualPerformanceTier): VisualPerformanceProfile = when (tier) {
    VisualPerformanceTier.PREMIUM -> VisualPerformanceProfile(
        tier = tier,
        focusAnimationMs = 125,
        navigationScale = 1.045f,
        cardScale = 1.05f,
        actionScale = 1.06f,
        useSoftGlow = true,
        useHighQualityImageSampling = true
    )

    VisualPerformanceTier.BALANCED -> VisualPerformanceProfile(
        tier = tier,
        focusAnimationMs = 105,
        navigationScale = 1.035f,
        cardScale = 1.04f,
        actionScale = 1.05f,
        useSoftGlow = false,
        useHighQualityImageSampling = true
    )

    VisualPerformanceTier.REDUCED -> VisualPerformanceProfile(
        tier = tier,
        focusAnimationMs = 75,
        navigationScale = 1.025f,
        cardScale = 1.025f,
        actionScale = 1.035f,
        useSoftGlow = false,
        useHighQualityImageSampling = false
    )
}

@Composable
internal fun rememberVisualPerformanceProfile(): VisualPerformanceProfile {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        profileForTier(
            classifyVisualPerformance(
                isLowRamDevice = activityManager.isLowRamDevice,
                memoryClassMb = activityManager.memoryClass,
                totalMemoryBytes = memoryInfo.totalMem
            )
        )
    }
}
