import { test, expect } from "@playwright/test";

test("theme preference persists and the ambient Lottie layer is non-interactive", async ({ page }) => {
  await page.addInitScript(() => { if (localStorage.getItem("profitlens-tema") === null) localStorage.setItem("profitlens-tema", "acik"); });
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

test("brand label styles retain measurable layout gaps", async ({ page }) => {
  await page.goto("/");
  const gaps = await page.evaluate(() => {
    const subtitle = document.createElement("div");
    subtitle.className = "brand-subtitle";
    const metrics = document.createElement("div");
    metrics.className = "visual-metrics";
    document.body.append(subtitle, metrics);
    return {
      subtitle: getComputedStyle(subtitle).columnGap,
      metrics: getComputedStyle(metrics).columnGap
    };
  });
  expect(parseFloat(gaps.subtitle)).toBeGreaterThan(0);
  expect(parseFloat(gaps.metrics)).toBeGreaterThan(0);
});
