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

test("ambient, radar, empty and save Lottie assets render as vectors", async ({ page }) => {
  await page.goto("/");
  await page.waitForFunction(() => Boolean(customElements.get("lottie-player")));
  await page.evaluate(() => {
    for (const name of ["profitlens-radar.json", "profitlens-empty.json", "profitlens-check.json"]) {
      const player = document.createElement("lottie-player");
      player.setAttribute("src", "/assets/lottie/" + name);
      player.setAttribute("background", "transparent");
      player.setAttribute("loop", "");
      player.setAttribute("autoplay", "");
      player.style.width = "120px";
      player.style.height = "120px";
      document.body.append(player);
    }
  });
  await expect.poll(async () => page.evaluate(() =>
    [...document.querySelectorAll("lottie-player")].every(player => Boolean(player.shadowRoot?.querySelector("svg")))
  ), { timeout: 20000 }).toBeTruthy();
});
