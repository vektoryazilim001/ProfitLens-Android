package com.profitlens.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ProfitMathTest {
    @Test
    public void calculatesContributionAfterCosts() {
        assertEquals(275.0, ProfitMath.contribution(1000, 450, 15, 75, 50, 0), 0.000001);
    }

    @Test
    public void supportsNegativeContribution() {
        assertEquals(-35.0, ProfitMath.contribution(100, 120, 10, 5, 0, 0), 0.000001);
    }

    @Test
    public void includesAdvertisingAndTaxInNetContribution() {
        assertEquals(155.0,
            ProfitMath.contribution(1000, 450, 15, 75, 40, 10, 50, 0), 0.000001);
    }

    @Test
    public void reportsGrossProfitAndTotalExpensesSeparately() {
        assertEquals(550.0, ProfitMath.grossProfit(1000, 450), 0.000001);
        assertEquals(845.0,
            ProfitMath.totalExpenses(1000, 450, 15, 75, 40, 10, 50, 0), 0.000001);
    }

    @Test
    public void calculatesPriceForTargetNetMargin() {
        double price = ProfitMath.targetPrice(450, 15, 75, 40, 10, 50, 0, 20);
        assertEquals(615.0 / 0.55, price, 0.000001);
        assertEquals(0.20,
            ProfitMath.contribution(price, 450, 15, 75, 40, 10, 50, 0) / price, 0.000001);
    }

    @Test
    public void impossibleTargetReturnsNotANumber() {
        assertTrue(Double.isNaN(ProfitMath.targetPrice(100, 60, 0, 0, 0, 0, 0, 40)));
    }
}
