package com.profitlens.app

import kotlin.math.floor

enum class ReturnReserveMode { FIXED, PERCENT }
enum class VatMode { INCLUDED, EXCLUDED }

data class ProfitInputs(
    val price: Double = 0.0,
    val cost: Double = 0.0,
    val commissionPercent: Double = 0.0,
    val shipping: Double = 0.0,
    val advertising: Double = 0.0,
    val taxSharePercent: Double = 0.0,
    val withholdingPercent: Double = 0.0,
    val otherCosts: Double = 0.0,
    val returnReserveValue: Double = 0.0,
    val returnReserveMode: ReturnReserveMode = ReturnReserveMode.FIXED,
    val vatMode: VatMode = VatMode.EXCLUDED,
    val vatRatePercent: Double = 0.0,
    val quantity: Int = 1,
    val targetMarginPercent: Double = 0.0
)

data class ProfitResult(
    val netRevenue: Double,
    val grossCustomerPrice: Double,
    val commission: Double,
    val taxShare: Double,
    val withholding: Double,
    val returnReserve: Double,
    val unitExpenses: Double,
    val totalExpenses: Double,
    val grossProfit: Double,
    val unitContribution: Double,
    val totalContribution: Double,
    val marginPercent: Double,
    val breakEvenPrice: Double?,
    val targetPrice: Double?,
    val quantity: Int
)

object ProfitCalculationEngine {
    private fun safe(value: Double): Double = if (value.isFinite()) value.coerceAtLeast(0.0) else 0.0
    private fun money(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

    fun calculate(input: ProfitInputs): ProfitResult {
        val price = safe(input.price)
        val cost = safe(input.cost)
        val commissionRate = safe(input.commissionPercent).coerceAtMost(100.0) / 100.0
        val shipping = safe(input.shipping)
        val advertising = safe(input.advertising)
        val taxRate = safe(input.taxSharePercent).coerceAtMost(100.0) / 100.0
        val withholdingRate = safe(input.withholdingPercent).coerceAtMost(100.0) / 100.0
        val otherCosts = safe(input.otherCosts)
        val reserveValue = safe(input.returnReserveValue)
        val vatRate = safe(input.vatRatePercent).coerceAtMost(100.0) / 100.0
        val quantity = input.quantity.coerceIn(1, 1_000_000)
        val targetRate = safe(input.targetMarginPercent).coerceAtMost(99.99) / 100.0
        val vatFactor = 1.0 + vatRate
        val netRevenue = if (input.vatMode == VatMode.INCLUDED) price / vatFactor else price
        val grossCustomerPrice = if (input.vatMode == VatMode.INCLUDED) price else price * vatFactor
        val commission = grossCustomerPrice * commissionRate
        val taxShare = netRevenue * taxRate
        val withholding = grossCustomerPrice * withholdingRate
        val returnReserve = if (input.returnReserveMode == ReturnReserveMode.PERCENT) {
            grossCustomerPrice * reserveValue / 100.0
        } else {
            reserveValue
        }
        val fixedCosts = cost + shipping + advertising + otherCosts +
            if (input.returnReserveMode == ReturnReserveMode.FIXED) reserveValue else 0.0
        val unitExpenses = cost + commission + taxShare + withholding + shipping + advertising + otherCosts + returnReserve
        val contribution = netRevenue - unitExpenses
        val margin = if (netRevenue > 0.0) contribution / netRevenue * 100.0 else 0.0
        val netCoefficient = if (input.vatMode == VatMode.INCLUDED) 1.0 / vatFactor else 1.0
        val commissionCoefficient = commissionRate * if (input.vatMode == VatMode.INCLUDED) 1.0 else vatFactor
        val taxCoefficient = taxRate * netCoefficient
        val withholdingCoefficient = withholdingRate * if (input.vatMode == VatMode.INCLUDED) 1.0 else vatFactor
        val reserveCoefficient = if (input.returnReserveMode == ReturnReserveMode.PERCENT) {
            reserveValue / 100.0 * if (input.vatMode == VatMode.INCLUDED) 1.0 else vatFactor
        } else 0.0
        val variableCoefficient = netCoefficient - commissionCoefficient - taxCoefficient - withholdingCoefficient - reserveCoefficient
        val breakEven = if (variableCoefficient > 0.0) money(fixedCosts / variableCoefficient) else null
        val targetCoefficient = variableCoefficient - targetRate * netCoefficient
        val targetPrice = if (targetCoefficient > 0.0) money(fixedCosts / targetCoefficient) else null

        return ProfitResult(
            netRevenue = money(netRevenue),
            grossCustomerPrice = money(grossCustomerPrice),
            commission = money(commission),
            taxShare = money(taxShare),
            withholding = money(withholding),
            returnReserve = money(returnReserve),
            unitExpenses = money(unitExpenses),
            totalExpenses = money(unitExpenses * quantity),
            grossProfit = money(netRevenue - cost),
            unitContribution = money(contribution),
            totalContribution = money(contribution * quantity),
            marginPercent = money(margin),
            breakEvenPrice = breakEven,
            targetPrice = targetPrice,
            quantity = quantity
        )
    }
}
