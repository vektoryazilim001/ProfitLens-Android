package com.profitlens.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfitCalculationEngineComposeTest {
    @Test
    fun legacyCalculationRemainsCompatibleWhenVatIsZero() {
        val result = ProfitCalculationEngine.calculate(
            ProfitInputs(
                price = 799.0, cost = 320.0, commissionPercent = 12.0,
                shipping = 35.0, advertising = 80.0, taxSharePercent = 18.0,
                otherCosts = 20.0, returnReserveValue = 15.0,
                returnReserveMode = ReturnReserveMode.FIXED, vatRatePercent = 0.0
            )
        )
        assertEquals(89.3, result.unitContribution, 0.001)
    }

    @Test
    fun fixedReturnReserveIsAppliedPerUnitAndTotalsScaleByQuantity() {
        val result = ProfitCalculationEngine.calculate(
            ProfitInputs(price = 500.0, cost = 100.0, returnReserveValue = 25.0, quantity = 2)
        )
        assertEquals(375.0, result.unitContribution, 0.001)
        assertEquals(750.0, result.totalContribution, 0.001)
    }

    @Test
    fun percentageReserveUsesCustomerSalePrice() {
        val result = ProfitCalculationEngine.calculate(
            ProfitInputs(
                price = 500.0, cost = 100.0, returnReserveValue = 10.0,
                returnReserveMode = ReturnReserveMode.PERCENT
            )
        )
        assertEquals(50.0, result.returnReserve, 0.001)
        assertEquals(350.0, result.unitContribution, 0.001)
    }

    @Test
    fun vatIncludedAndExcludedModesHaveTheSameNetRevenueAtEquivalentPrices() {
        val included = ProfitCalculationEngine.calculate(
            ProfitInputs(price = 120.0, vatMode = VatMode.INCLUDED, vatRatePercent = 20.0)
        )
        val excluded = ProfitCalculationEngine.calculate(
            ProfitInputs(price = 100.0, vatMode = VatMode.EXCLUDED, vatRatePercent = 20.0)
        )
        assertEquals(100.0, included.netRevenue, 0.001)
        assertEquals(100.0, excluded.netRevenue, 0.001)
        assertEquals(120.0, excluded.grossCustomerPrice, 0.001)
    }

    @Test
    fun breakEvenPriceIsPerUnitAndUndefinedWhenVariableDeductionsConsumeRevenue() {
        val result = ProfitCalculationEngine.calculate(
            ProfitInputs(price = 150.0, cost = 100.0, commissionPercent = 10.0, shipping = 5.0, quantity = 4)
        )
        assertEquals(116.67, result.breakEvenPrice!!, 0.001)
        val impossible = ProfitCalculationEngine.calculate(ProfitInputs(price = 100.0, cost = 1.0, commissionPercent = 100.0))
        assertNull(impossible.breakEvenPrice)
    }
    @Test
    fun appliesOnePercentWithholdingAndVATModeConsistently() {
        val included = ProfitCalculationEngine.calculate(
            ProfitInputs(price = 120.0, cost = 50.0, commissionPercent = 10.0, withholdingPercent = 1.0, vatMode = VatMode.INCLUDED, vatRatePercent = 20.0)
        )
        val excluded = ProfitCalculationEngine.calculate(
            ProfitInputs(price = 100.0, cost = 50.0, commissionPercent = 10.0, withholdingPercent = 1.0, vatMode = VatMode.EXCLUDED, vatRatePercent = 20.0)
        )
        assertEquals(1.2, included.withholding, 0.001)
        assertEquals(36.8, included.unitContribution, 0.001)
        assertEquals(36.8, excluded.unitContribution, 0.001)
    }
}
