import { test, expect } from "@playwright/test";

test("Product Radar presents a concise decision summary before technical evidence", async ({ page }) => {
  const response = await page.request.get("/workspace.html");
  expect(response.ok()).toBeTruthy();
  await page.setContent(await response.text());
  await expect(page.locator("#radar-decision-title")).toHaveText("Sonuçlar inceleniyor");
  await expect(page.locator("#radar-buy-value")).toHaveText("Girilmedi");
  await expect(page.locator("#radar-sale-value")).toHaveText("Doğrulanmadı");
  await expect(page.locator("#radar-risk-list")).toBeAttached();
  await expect(page.locator("details.radar-details summary")).toHaveText("Teknik araştırma ayrıntıları ve kaynaklar");
  await expect(page.locator("#radar-report")).toBeAttached();
});

test("Product Radar exposes user-entered price assumptions without claiming market verification", async ({ page }) => {
  const response = await page.request.get("/workspace.html");
  expect(response.ok()).toBeTruthy();
  await page.setContent(await response.text());
  await expect(page.locator("#radar-sale-price")).toBeAttached();
  await expect(page.locator("#radar-cost")).toBeAttached();
  await expect(page.locator("#radar-other-costs")).toBeAttached();
  await expect(page.locator("#radar-sale-note")).toContainText("Piyasa fiyatı kaynaktan doğrulanmadı");
});
