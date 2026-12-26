import { test, expect } from "@playwright/test";

test("theme preference persists and the ambient Lottie layer is non-interactive", async ({ page }) => {
  await page.addInitScript(() => localStorage.setItem("profitlens-tema", "acik"));
  await page.goto("/");
  await expect(page.locator("html")).toHaveAttribute("data-tema", "acik");
  await expect(page.locator("#theme-toggle")).toBeVisible();
  await page.locator("#theme-toggle").click();
  await expect(page.locator("html")).toHaveAttribute("data-tema", "koyu");
  expect(await page.evaluate(() => localStorage.getItem("profitlens-tema"))).toBe("koyu");
  await page.reload();
  await expect(page.locator("html")).toHaveAttribute("data-tema", "koyu");
  const ambient = page.locator("#ambient-lottie");
  await expect(ambient).toBeAttached();
  await expect(ambient).toHaveAttribute("loop");
  await expect(ambient).toHaveAttribute("autoplay");
  expect(await ambient.evaluate(element => getComputedStyle(element).pointerEvents)).toBe("none");
});

test("brand labels retain measurable layout gaps", async ({ page }) => {
  await page.goto("/");
  const subtitleGap = await page.locator(".brand-subtitle").evaluate(element => getComputedStyle(element).columnGap);
  const metricsGap = await page.locator(".visual-metrics").evaluate(element => getComputedStyle(element).columnGap);
  expect(parseFloat(subtitleGap)).toBeGreaterThan(0);
  expect(parseFloat(metricsGap)).toBeGreaterThan(0);
});
