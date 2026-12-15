import { defineConfig } from "@playwright/test";

/**
 * End-to-end tests run against a running stack (backend on :8080 with demo data,
 * frontend on :3000). Start it with `docker compose up` or scripts/dev.sh first.
 * Set PW_CHROME=/path/to/chrome to use an installed Chrome instead of the bundled browser.
 */
export default defineConfig({
  testDir: "./e2e",
  timeout: 120_000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [["list"], ["json", { outputFile: "e2e-results.json" }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? "http://localhost:3000",
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
    launchOptions: process.env.PW_CHROME ? { executablePath: process.env.PW_CHROME } : {},
  },
});
