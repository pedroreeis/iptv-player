package br.com.pedroflix.tv.core.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualPerformanceProfileTest {
    @Test
    fun `platform low ram signal is decisive even with generous numeric values`() {
        assertEquals(
            VisualPerformanceProfile.REDUCED,
            classify(lowRam = true, memoryClassMb = 512, totalMemoryMb = 4_096)
        )
    }

    @Test
    fun `one gibibyte or less is unambiguously reduced hardware`() {
        assertEquals(
            VisualPerformanceProfile.REDUCED,
            classify(lowRam = false, memoryClassMb = 256, totalMemoryMb = 1_024)
        )
        assertEquals(
            VisualPerformanceProfile.PREMIUM,
            classify(lowRam = false, memoryClassMb = 256, totalMemoryMb = 1_025)
        )
    }

    @Test
    fun `moderately low total memory requires a constrained heap too`() {
        assertEquals(
            VisualPerformanceProfile.REDUCED,
            classify(lowRam = false, memoryClassMb = 128, totalMemoryMb = 1_536)
        )
        assertEquals(
            VisualPerformanceProfile.PREMIUM,
            classify(lowRam = false, memoryClassMb = 129, totalMemoryMb = 1_536)
        )
        assertEquals(
            VisualPerformanceProfile.PREMIUM,
            classify(lowRam = false, memoryClassMb = 128, totalMemoryMb = 1_537)
        )
    }

    @Test
    fun `a single weak heap signal does not downgrade a normal device`() {
        assertEquals(
            VisualPerformanceProfile.PREMIUM,
            classify(lowRam = false, memoryClassMb = 64, totalMemoryMb = 2_048)
        )
    }

    @Test
    fun `unknown metrics default safely to premium`() {
        assertEquals(
            VisualPerformanceProfile.PREMIUM,
            classify(lowRam = false, memoryClassMb = 0, totalMemoryMb = 0)
        )
        assertEquals(
            VisualPerformanceProfile.PREMIUM,
            classify(lowRam = false, memoryClassMb = -1, totalMemoryMb = -1)
        )
    }

    @Test
    fun `reduced budget keeps visible focus feedback while disabling expensive decoration`() {
        val budget = VisualPerformanceProfile.REDUCED.effectBudget()

        assertTrue(budget.cardFocusScale > 1f)
        assertTrue(budget.focusAnimationDurationMs > 0)
        assertEquals(0f, budget.focusedGlowRadiusDp)
        assertEquals(0f, budget.unfocusedShadowDp)
        assertFalse(budget.useBlurredGlow)
        assertFalse(budget.enableDecorativeMotion)
    }

    @Test
    fun `premium budget still avoids permanent shadows on every card`() {
        val budget = VisualPerformanceProfile.PREMIUM.effectBudget()

        assertTrue(budget.useBlurredGlow)
        assertTrue(budget.focusedGlowRadiusDp > 0f)
        assertEquals(0f, budget.unfocusedShadowDp)
    }

    private fun classify(
        lowRam: Boolean,
        memoryClassMb: Int,
        totalMemoryMb: Long
    ): VisualPerformanceProfile = VisualPerformanceClassifier.classify(
        DeviceMemorySignals(
            isLowRamDevice = lowRam,
            memoryClassMb = memoryClassMb,
            totalMemoryMb = totalMemoryMb
        )
    )
}
