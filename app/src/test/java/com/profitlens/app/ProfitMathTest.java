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
    public void calculatesPriceForTargetMargin() {
        double price = ProfitMath.targetPrice(450, 15, 75, 50, 0, 25);
        assertEquals(575.0 / 0.60, price, 0.000001);
        assertEquals(0.25,
            ProfitMath.contribution(price, 450, 15, 75, 50, 0) / price, 0.000001);
    }

    @Test
    public void impossibleTargetReturnsNotANumber() {
        assertTrue(Double.isNaN(ProfitMath.targetPrice(100, 60, 0, 0, 0, 40)));
    }
}
