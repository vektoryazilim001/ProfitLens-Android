import { test, expect } from "@playwright/test";

test("workspace upgrade markup keeps unique IDs and requested controls", async ({ page }) => {
  const response = await page.request.get("/workspace.html");
  expect(response.ok()).toBeTruthy();
  const markup = await response.text();
  const result = await page.evaluate(source => {
    const document = new DOMParser().parseFromString(source, "text/html");
    const ids = [...document.querySelectorAll("[id]")].map(element => element.id);
    return {
      duplicates: ids.filter((id, index) => ids.indexOf(id) !== index),
      hasProBadge: Boolean(document.querySelector("#user-plan-badge")),
      hasThemeToggle: Boolean(document.querySelector("[data-theme-toggle]")),
      hasDeleteActionSlot: document.querySelector("#records-body") !== null,
      hasPlayStoreCta: Boolean(document.querySelector("#google-play-sidebar-cta")),
      saveAnimationIsOneShot: Boolean(document.querySelector("#save-success-lottie")) && !document.querySelector("#save-success-lottie").hasAttribute("loop")
    };
  }, markup);
  expect(result.duplicates).toEqual([]);
  expect(result.hasProBadge).toBeTruthy();
  expect(result.hasThemeToggle).toBeTruthy();
  expect(result.hasDeleteActionSlot).toBeTruthy();
  expect(result.hasPlayStoreCta).toBeTruthy();
  expect(result.saveAnimationIsOneShot).toBeTruthy();
});

test("all ProfitLens motion assets are valid Lottie JSON", async ({ page }) => {
  for (const name of ["profitlens-ambient.json", "profitlens-radar.json", "profitlens-empty.json", "profitlens-check.json"]) {
    const response = await page.request.get("/assets/lottie/" + name);
    expect(response.ok()).toBeTruthy();
    const animation = await response.json();
    expect(animation.v).toBeTruthy();
    expect(animation.fr).toBeGreaterThan(0);
    expect(animation.op).toBeGreaterThan(animation.ip);
    expect(animation.layers.length).toBeGreaterThan(0);
  }
});
