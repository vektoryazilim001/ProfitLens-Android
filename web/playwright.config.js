import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./tests",
  fullyParallel: false,
  timeout: 45000,
  globalTimeout: 180000,
  reporter: "list",
  use: { baseURL: "http://127.0.0.1:5173", browserName: "chromium", headless: true },
  webServer: { command: "npm run dev -- --host 127.0.0.1 --port 5173", url: "http://127.0.0.1:5173", reuseExistingServer: !process.env.CI, timeout: 30000 }
});
