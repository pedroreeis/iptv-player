package br.com.pedroflix.tv.core.performance

import android.app.ActivityManager
import android.content.Context

/**
 * Rendering profiles are intentionally coarse. Content, navigation and focus affordances must
 * remain identical; only decorative effects whose cost is mostly GPU/CPU work may be reduced.
 */
enum class VisualPerformanceProfile {
    PREMIUM,
    REDUCED
}

/** Raw memory signals kept independent from Android so classification can be unit tested. */
data class DeviceMemorySignals(
    val isLowRamDevice: Boolean,
    val memoryClassMb: Int,
    val totalMemoryMb: Long
)

/**
 * Conservative hardware classifier for television devices.
 *
 * A device is classified as [VisualPerformanceProfile.REDUCED] only when one of these conditions
 * is true:
 *
 * 1. Android itself reports a low-RAM device through [ActivityManager.isLowRamDevice]. This is the
 *    strongest signal because the platform classification can account for device characteristics
 *    beyond a nominal RAM figure.
 * 2. Usable physical memory is at most 1 GiB. This is unambiguously constrained for an image-heavy
 *    TV interface, even if a vendor forgot to expose the low-RAM flag.
 * 3. Usable physical memory is at most 1.5 GiB *and* the application heap class is at most 128 MiB.
 *    Requiring both weak signals prevents a single unusual vendor setting from degrading visuals.
 *
 * Unknown or invalid numeric values never activate reduced mode on their own. A typical 2 GiB TV,
 * or a device with only one constrained metric, therefore remains on the premium profile.
 */
object VisualPerformanceClassifier {
    const val VERY_LOW_TOTAL_MEMORY_MB = 1_024L
    const val CONSTRAINED_TOTAL_MEMORY_MB = 1_536L
    const val CONSTRAINED_MEMORY_CLASS_MB = 128

    fun classify(signals: DeviceMemorySignals): VisualPerformanceProfile {
        if (signals.isLowRamDevice) return VisualPerformanceProfile.REDUCED

        val hasKnownTotalMemory = signals.totalMemoryMb > 0L
        val hasKnownMemoryClass = signals.memoryClassMb > 0

        if (hasKnownTotalMemory && signals.totalMemoryMb <= VERY_LOW_TOTAL_MEMORY_MB) {
            return VisualPerformanceProfile.REDUCED
        }

        if (
            hasKnownTotalMemory &&
            hasKnownMemoryClass &&
            signals.totalMemoryMb <= CONSTRAINED_TOTAL_MEMORY_MB &&
            signals.memoryClassMb <= CONSTRAINED_MEMORY_CLASS_MB
        ) {
            return VisualPerformanceProfile.REDUCED
        }

        return VisualPerformanceProfile.PREMIUM
    }
}

/**
 * Values consumed by Compose should remain plain primitives so this policy has no dependency on
 * Compose and can be reused by previews or non-UI tests.
 *
 * Both profiles retain a scale change and should be combined with the same high-contrast focus
 * border. Reduced mode only avoids blurred glow and decorative motion; it never removes focus
 * feedback or any product capability.
 */
data class VisualEffectBudget(
    val cardFocusScale: Float,
    val focusAnimationDurationMs: Int,
    val focusedGlowRadiusDp: Float,
    val unfocusedShadowDp: Float,
    val useBlurredGlow: Boolean,
    val enableDecorativeMotion: Boolean
)

fun VisualPerformanceProfile.effectBudget(): VisualEffectBudget = when (this) {
    VisualPerformanceProfile.PREMIUM -> VisualEffectBudget(
        cardFocusScale = 1.055f,
        focusAnimationDurationMs = 100,
        focusedGlowRadiusDp = 10f,
        unfocusedShadowDp = 0f,
        useBlurredGlow = true,
        enableDecorativeMotion = true
    )

    VisualPerformanceProfile.REDUCED -> VisualEffectBudget(
        cardFocusScale = 1.035f,
        focusAnimationDurationMs = 70,
        focusedGlowRadiusDp = 0f,
        unfocusedShadowDp = 0f,
        useBlurredGlow = false,
        enableDecorativeMotion = false
    )
}

/** Android adapter. All policy decisions stay in [VisualPerformanceClassifier]. */
class AndroidVisualPerformanceProfileProvider(context: Context) {
    private val applicationContext = context.applicationContext

    fun memorySignals(): DeviceMemorySignals {
        val activityManager = applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return DeviceMemorySignals(
                isLowRamDevice = false,
                memoryClassMb = 0,
                totalMemoryMb = 0L
            )

        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        return DeviceMemorySignals(
            isLowRamDevice = activityManager.isLowRamDevice,
            memoryClassMb = activityManager.memoryClass,
            totalMemoryMb = memoryInfo.totalMem.bytesToMiB()
        )
    }

    fun currentProfile(): VisualPerformanceProfile =
        VisualPerformanceClassifier.classify(memorySignals())

    private fun Long.bytesToMiB(): Long =
        takeIf { it > 0L }?.div(BYTES_PER_MEBIBYTE) ?: 0L

    private companion object {
        const val BYTES_PER_MEBIBYTE = 1_024L * 1_024L
    }
}
