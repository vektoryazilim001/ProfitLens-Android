package com.profitlens.app;

public final class ProfitMath {
    private ProfitMath() {}

    /** Backward-compatible calculation for legacy saved records. */
    public static double contribution(double price,double cost,double fee,double shipping,double extra,double reserve) {
        return contribution(price,cost,fee,shipping,0,0,extra,reserve);
    }

    /** Net contribution after commission, shipping, advertising, tax, other costs and returns allowance. */
    public static double contribution(double price,double cost,double fee,double shipping,
                                      double advertising,double tax,double other,double reserve) {
        return price*(1-fee/100-tax/100)-cost-shipping-advertising-other-reserve;
    }

    public static double grossProfit(double price,double cost) {
        return price-cost;
    }

    public static double totalExpenses(double price,double cost,double fee,double shipping,
                                       double advertising,double tax,double other,double reserve) {
        return cost + price*fee/100 + shipping + advertising + price*tax/100 + other + reserve;
    }

    public static double targetPrice(double cost,double fee,double shipping,double extra,double reserve,double target) {
        return targetPrice(cost,fee,shipping,0,0,extra,reserve,target);
    }

    public static double targetPrice(double cost,double fee,double shipping,double advertising,
                                     double tax,double other,double reserve,double target) {
        double denominator=1-fee/100-tax/100-target/100;
        return denominator>1e-10 ? (cost+shipping+advertising+other+reserve)/denominator : Double.NaN;
    }
}
