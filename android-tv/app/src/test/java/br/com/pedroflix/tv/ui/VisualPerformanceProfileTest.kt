package br.com.pedroflix.tv.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class VisualPerformanceProfileTest {
    @Test fun `low ram flag always selects reduced effects`() {
        assertEquals(
            VisualPerformanceTier.REDUCED,
            classifyVisualPerformance(true, memoryClassMb = 512, totalMemoryBytes = gib(8))
        )
    }

    @Test fun `very small heap or physical memory selects reduced effects`() {
        assertEquals(VisualPerformanceTier.REDUCED, classifyVisualPerformance(false, 128, gib(4)))
        assertEquals(VisualPerformanceTier.REDUCED, classifyVisualPerformance(false, 256, mib(1_500)))
    }

    @Test fun `typical two gigabyte television keeps balanced animations`() {
        assertEquals(
            VisualPerformanceTier.BALANCED,
            classifyVisualPerformance(false, memoryClassMb = 192, totalMemoryBytes = mib(1_862))
        )
    }

    @Test fun `capable television receives premium effects`() {
        assertEquals(
            VisualPerformanceTier.PREMIUM,
            classifyVisualPerformance(false, memoryClassMb = 384, totalMemoryBytes = gib(4))
        )
    }

    private fun mib(value: Long) = value * 1024L * 1024L
    private fun gib(value: Long) = mib(value * 1024L)
}
