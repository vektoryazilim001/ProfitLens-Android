const toNumber = (value, fallback = 0) => {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? Math.max(0, parsed) : fallback;
};

const roundMoney = value => Math.round((value + Number.EPSILON) * 100) / 100;

export function getMarketplacePreset(marketplace) {
  const presets = {
    trendyol: 18,
    hepsiburada: 15,
    amazon_tr: 12,
    n11: 15
  };
  const key = String(marketplace || "").trim().toLowerCase();
  if (!Object.hasOwn(presets, key)) return null;
  return { marketplace: key, commissionPercent: presets[key] };
}

export function calculateProfit(input = {}) {
  const price = toNumber(input.price);
  const cost = toNumber(input.cost);
  const commissionPercent = Math.min(100, toNumber(input.fee ?? input.commissionPercent));
  const shipping = toNumber(input.shipping);
  const advertising = toNumber(input.advertising);
  const taxSharePercent = Math.min(100, toNumber(input.tax ?? input.taxSharePercent));
  const withholdingPercent = Math.min(100, toNumber(input.withholding ?? input.withholdingPercent, 0));
  const otherCosts = toNumber(input.extra ?? input.otherCosts);
  const reserveMode = input.reserveMode === "percent" ? "percent" : "fixed";
  const reserveValue = toNumber(input.reserve ?? input.returnReserveValue);
  const vatMode = input.vatMode === "included" ? "included" : "excluded";
  const vatRatePercent = Math.min(100, toNumber(input.vatRate ?? input.vatRatePercent));
  const quantity = Math.max(1, Math.min(1000000, Math.floor(toNumber(input.quantity, 1) || 1)));
  const targetMarginPercent = Math.min(99.99, toNumber(input.target ?? input.targetMarginPercent));
  const vatFactor = 1 + vatRatePercent / 100;
  const netRevenue = vatMode === "included" ? price / vatFactor : price;
  const grossCustomerPrice = vatMode === "included" ? price : price * vatFactor;
  const commission = grossCustomerPrice * commissionPercent / 100;
  const withholding = grossCustomerPrice * withholdingPercent / 100;
  const taxShare = netRevenue * taxSharePercent / 100;
  const returnReserve = reserveMode === "percent"
    ? grossCustomerPrice * reserveValue / 100
    : reserveValue;
  const fixedCosts = cost + shipping + advertising + otherCosts + (reserveMode === "fixed" ? reserveValue : 0);
  const unitExpenses = cost + commission + taxShare + withholding + shipping + advertising + otherCosts + returnReserve;
  const unitContribution = netRevenue - unitExpenses;
  const marginPercent = netRevenue > 0 ? unitContribution / netRevenue * 100 : 0;
  const netRevenueCoefficient = vatMode === "included" ? 1 / vatFactor : 1;
  const commissionCoefficient = commissionPercent / 100 * (vatMode === "included" ? 1 : vatFactor);
  const taxCoefficient = taxSharePercent / 100 * netRevenueCoefficient;
  const withholdingCoefficient = withholdingPercent / 100 * (vatMode === "included" ? 1 : vatFactor);
  const reserveCoefficient = reserveMode === "percent"
    ? reserveValue / 100 * (vatMode === "included" ? 1 : vatFactor)
    : 0;
  const variableContributionCoefficient = netRevenueCoefficient
    - commissionCoefficient
    - taxCoefficient
    - withholdingCoefficient
    - reserveCoefficient;
  const breakEvenPrice = variableContributionCoefficient > 0
    ? roundMoney(fixedCosts / variableContributionCoefficient)
    : null;
  const targetCoefficient = variableContributionCoefficient
    - targetMarginPercent / 100 * netRevenueCoefficient;
  const targetPrice = targetCoefficient > 0
    ? roundMoney(fixedCosts / targetCoefficient)
    : null;
  const totalContribution = roundMoney(unitContribution * quantity);
  const totalRevenue = roundMoney(netRevenue * quantity);
  const totalExpenses = roundMoney(unitExpenses * quantity);

  return {
    price: roundMoney(price),
    currency: input.currency || "TRY",
    quantity,
    vatMode,
    vatRatePercent,
    netRevenue: roundMoney(netRevenue),
    grossCustomerPrice: roundMoney(grossCustomerPrice),
    commission: roundMoney(commission),
    taxShare: roundMoney(taxShare),
    withholding: roundMoney(withholding),
    withholdingPercent,
    returnReserve: roundMoney(returnReserve),
    unitExpenses: roundMoney(unitExpenses),
    totalExpenses,
    grossProfit: roundMoney(netRevenue - cost),
    unitContribution: roundMoney(unitContribution),
    totalContribution,
    marginPercent: roundMoney(marginPercent),
    totalRevenue,
    breakEvenPrice,
    targetPrice
  };
}
