import test from "node:test";
import assert from "node:assert/strict";
import { calculateProfit, getMarketplacePreset } from "../calculator.js";

test("calculates legacy-compatible net contribution when VAT is zero", () => {
  const result = calculateProfit({
    price: 799, cost: 320, fee: 12, shipping: 35, advertising: 80,
    tax: 18, extra: 20, reserve: 15, reserveMode: "fixed",
    vatMode: "excluded", vatRate: 0, quantity: 1, target: 25
  });
  assert.equal(result.unitContribution, 89.3);
  assert.equal(result.quantity, 1);
  assert.equal(result.totalContribution, 89.3);
});

test("treats a fixed return reserve as a fixed amount per unit", () => {
  const result = calculateProfit({
    price: 500, cost: 100, fee: 0, shipping: 0, advertising: 0,
    tax: 0, extra: 0, reserve: 25, reserveMode: "fixed",
    vatMode: "excluded", vatRate: 0, quantity: 2
  });
  assert.equal(result.unitContribution, 375);
  assert.equal(result.totalContribution, 750);
});

test("calculates percentage return reserve from the customer sale price", () => {
  const result = calculateProfit({
    price: 500, cost: 100, fee: 0, shipping: 0, advertising: 0,
    tax: 0, extra: 0, reserve: 10, reserveMode: "percent",
    vatMode: "excluded", vatRate: 0, quantity: 1
  });
  assert.equal(result.returnReserve, 50);
  assert.equal(result.unitContribution, 350);
});

test("separates VAT included in price from VAT added to the entered price", () => {
  const included = calculateProfit({
    price: 120, cost: 0, fee: 0, shipping: 0, advertising: 0,
    tax: 0, extra: 0, reserve: 0, reserveMode: "fixed",
    vatMode: "included", vatRate: 20, quantity: 1
  });
  const excluded = calculateProfit({
    price: 100, cost: 0, fee: 0, shipping: 0, advertising: 0,
    tax: 0, extra: 0, reserve: 0, reserveMode: "fixed",
    vatMode: "excluded", vatRate: 20, quantity: 1
  });
  assert.equal(included.netRevenue, 100);
  assert.equal(included.grossCustomerPrice, 120);
  assert.equal(excluded.netRevenue, 100);
  assert.equal(excluded.grossCustomerPrice, 120);
});

test("returns a per-unit break-even price and quantity-scaled totals", () => {
  const result = calculateProfit({
    price: 150, cost: 100, fee: 10, shipping: 5, advertising: 0,
    tax: 0, extra: 0, reserve: 0, reserveMode: "fixed",
    vatMode: "excluded", vatRate: 0, quantity: 4
  });
  assert.equal(result.breakEvenPrice, 116.67);
  assert.equal(result.totalContribution, 120);
});

test("returns no finite break-even price when variable deductions consume all revenue", () => {
  const result = calculateProfit({
    price: 100, cost: 1, fee: 100, shipping: 0, advertising: 0,
    tax: 0, extra: 0, reserve: 0, reserveMode: "fixed",
    vatMode: "excluded", vatRate: 0, quantity: 1
  });
  assert.equal(result.breakEvenPrice, null);
});

test("provides editable planning presets for the requested marketplaces", () => {
  assert.deepEqual(getMarketplacePreset("trendyol"), { marketplace: "trendyol", commissionPercent: 18 });
  assert.deepEqual(getMarketplacePreset("hepsiburada"), { marketplace: "hepsiburada", commissionPercent: 15 });
  assert.deepEqual(getMarketplacePreset("amazon_tr"), { marketplace: "amazon_tr", commissionPercent: 12 });
  assert.deepEqual(getMarketplacePreset("n11"), { marketplace: "n11", commissionPercent: 15 });
  assert.equal(getMarketplacePreset("unknown"), null);
});

test("scales total costs and contribution by entered quantity",()=>{const r=calculateProfit({price:200,cost:80,fee:10,shipping:5,advertising:0,tax:0,extra:0,reserve:0,reserveMode:"fixed",vatMode:"excluded",vatRate:0,quantity:3});assert.equal(r.unitContribution,95);assert.equal(r.totalContribution,285);assert.equal(r.totalExpenses,315);});

test("includes ecommerce withholding and matches VAT-inclusive/exclusive pricing", () => {
  const common = { cost: 50, fee: 10, shipping: 0, advertising: 0, tax: 0, withholding: 1, extra: 0, reserve: 0, reserveMode: "fixed", vatRate: 20, quantity: 1 };
  const included = calculateProfit({ ...common, price: 120, vatMode: "included" });
  const excluded = calculateProfit({ ...common, price: 100, vatMode: "excluded" });
  assert.equal(included.withholding, 1.2);
  assert.equal(included.unitContribution, 36.8);
  assert.equal(excluded.unitContribution, 36.8);
  assert.equal(included.breakEvenPrice, 69.12);
});
