package com.spoollabeler.measurement

import org.junit.Assert.*
import org.junit.Test

class PatchConsistencyTest {
    private fun patches(excluded: Set<Int> = emptySet()): List<PatchReading> = DkcProReference.patches.map { reference ->
        PatchReading(reference, PixelSample(Rgb(0.3, 0.4, 0.5), 100, 70, 0.01, 0.0), if (reference.index in excluded) "Uneven patch / possible glare" else null)
    }

    private fun errors(patches: List<PatchReading>, outliers: Set<Int>): Map<Int, Double> =
        patches.filter { it.excludedReason == null }.associate { it.reference.index to if (it.reference.index in outliers) 40.0 else 5.0 }

    @Test fun excludedOutliersRetainTheirInitialErrorAndAreNotLabeledUsed() {
        val input = patches()
        val result = PatchConsistency.check(input, errors(input, setOf(8, 10)))
        assertEquals(16, result.count { it.excludedReason == null })
        result.filter { it.reference.index in setOf(8, 10) }.forEach { patch ->
            assertEquals("Inconsistent with other patches", patch.excludedReason)
            assertEquals(40.0, patch.initialHeldOutError!!, 0.0)
            assertNull(patch.consistencyWarning)
            assertFalse(patch.usageDescription.contains("used"))
        }
    }

    @Test fun outliersKeptToPreserveColoredCoverageCarryExplicitWarnings() {
        val input = patches(setOf(13, 14))
        val outliers = setOf(7, 8, 10, 15)
        val result = PatchConsistency.check(input, errors(input, outliers))
        assertEquals(16, result.count { it.excludedReason == null })
        assertEquals(outliers, result.filter { it.consistencyWarning != null }.map { it.reference.index }.toSet())
        result.filter { it.reference.index in outliers }.forEach { patch ->
            assertNull(patch.excludedReason)
            assertTrue(patch.usageDescription.startsWith("used with warning:"))
            assertEquals(40.0, patch.initialHeldOutError!!, 0.0)
        }
        result.filter { it.reference.index in setOf(13, 14) }.forEach { patch ->
            assertEquals("Uneven patch / possible glare", patch.excludedReason)
            assertNull(patch.initialHeldOutError)
            assertNull(patch.consistencyWarning)
        }
    }

    @Test fun totalCoverageGuardAlsoWarnsRatherThanSilentlyKeepingOutliers() {
        val input = patches(setOf(1, 2))
        val result = PatchConsistency.check(input, errors(input, setOf(3, 4, 5, 6, 7)))
        assertEquals(5, result.count { it.consistencyWarning != null })
        assertEquals(16, result.count { it.excludedReason == null })
    }

    @Test fun agreeingPatchesRemainUsedWithoutWarnings() {
        val input = patches()
        val result = PatchConsistency.check(input, errors(input, emptySet()))
        assertTrue(result.all { it.usageDescription == "used" && it.consistencyWarning == null })
        assertTrue(result.all { it.initialHeldOutError == 5.0 })
    }

    @Test fun invalidErrorMapsCannotSilentlyMislabelPatches() {
        val input = patches()
        assertTrue(runCatching { PatchConsistency.check(input, errors(input, emptySet()) - 8) }.isFailure)
        assertTrue(runCatching { PatchConsistency.check(input, errors(input, emptySet()) + (8 to Double.NaN)) }.isFailure)
    }
}
