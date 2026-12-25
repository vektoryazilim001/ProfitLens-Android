package com.profitlens.app;

public final class ProfitMath {
    private ProfitMath() {}
    public static double contribution(double price,double cost,double fee,double shipping,double extra,double reserve) {
        return price*(1-fee/100)-cost-shipping-extra-reserve;
    }
    public static double targetPrice(double cost,double fee,double shipping,double extra,double reserve,double target) {
        double denominator=1-fee/100-target/100;
        return denominator>1e-10 ? (cost+shipping+extra+reserve)/denominator : Double.NaN;
    }
}
