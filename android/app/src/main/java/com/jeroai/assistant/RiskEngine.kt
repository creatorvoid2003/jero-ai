package com.jeroai.assistant

import kotlin.math.abs

internal data class RiskMetrics(
    val riskAmount: Double,
    val stopDistance: Double,
    val rewardRisk: Double,
    val theoreticalUnits: Double,
    val illustrativeReward: Double
)

/**
 * Calculates hypothetical educational risk metrics only.
 * Returns null for invalid inputs, incorrect long/short level placement,
 * or arithmetic overflow. It does not size or submit a real order.
 */
internal fun calculateRiskMetrics(
    balance: Double?,
    riskPercent: Double?,
    entry: Double?,
    stop: Double?,
    target: Double?,
    isLong: Boolean
): RiskMetrics? {
    if (balance == null || riskPercent == null || entry == null || stop == null || target == null) return null
    if (!balance.isFinite() || !riskPercent.isFinite() || !entry.isFinite() ||
        !stop.isFinite() || !target.isFinite()) return null
    if (balance <= 0.0 || riskPercent <= 0.0 || riskPercent > 100.0 ||
        entry <= 0.0 || stop <= 0.0 || target <= 0.0) return null

    val correctlyPlaced = if (isLong) stop < entry && target > entry else stop > entry && target < entry
    if (!correctlyPlaced) return null

    val stopDistance = abs(entry - stop)
    val targetDistance = abs(target - entry)
    if (!stopDistance.isFinite() || !targetDistance.isFinite() || stopDistance <= 0.0) return null

    val riskAmount = balance * riskPercent / 100.0
    val rewardRisk = targetDistance / stopDistance
    val theoreticalUnits = riskAmount / stopDistance
    val illustrativeReward = riskAmount * rewardRisk

    if (!riskAmount.isFinite() || !rewardRisk.isFinite() ||
        !theoreticalUnits.isFinite() || !illustrativeReward.isFinite()) return null

    return RiskMetrics(
        riskAmount = riskAmount,
        stopDistance = stopDistance,
        rewardRisk = rewardRisk,
        theoreticalUnits = theoreticalUnits,
        illustrativeReward = illustrativeReward
    )
}
