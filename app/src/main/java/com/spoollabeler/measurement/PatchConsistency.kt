package com.spoollabeler.measurement

import kotlin.math.max

internal object PatchConsistency {
    fun check(patches: List<PatchReading>, errorsByIndex: Map<Int, Double>): List<PatchReading> {
        val usable = patches.filter { it.excludedReason == null }
        require(errorsByIndex.keys == usable.map { it.reference.index }.toSet())
        require(errorsByIndex.values.all { it.isFinite() && it >= 0.0 })
        val threshold = max(15.0, PixelSampling.quantile(errorsByIndex.values.sorted(), 0.5) * 2.5)
        val outliers = errorsByIndex.filterValues { it > threshold }.keys
        val remaining = usable.filter { it.reference.index !in outliers }
        val canExclude = remaining.size >= 12 && remaining.count { it.reference.index > 6 } >= 7
        return patches.map { patch ->
            val index = patch.reference.index
            patch.copy(
                initialHeldOutError = errorsByIndex[index],
                excludedReason = if (index in outliers && canExclude) "Inconsistent with other patches" else patch.excludedReason,
                consistencyWarning = if (index in outliers && !canExclude) "High mismatch; excluding all flagged patches would leave too few reference patches." else null,
            )
        }
    }
}
