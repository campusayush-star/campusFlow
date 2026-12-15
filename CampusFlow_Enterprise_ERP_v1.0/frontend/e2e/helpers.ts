import { expect, type Page } from "@playwright/test";

export const PASSWORD = process.env.DEMO_PASSWORD ?? "CampusFlow@Demo1";

export async function login(page: Page, email: string) {
  await page.goto("/login");
  await page.getByLabel("EMAIL / USER ID").fill(email);
  await page.getByLabel("PASSWORD", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Sign in securely" }).click();
  await expect(page.getByRole("button", { name: "Logout" })).toBeVisible();
}

/** Fails on uncaught page errors; returns console errors for the caller to assert on. */
export function watchErrors(page: Page) {
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(`pageerror: ${e.message}`));
  page.on("console", (m) => { if (m.type() === "error" && !/Failed to load resource/.test(m.text())) errors.push(`console: ${m.text()}`); });
  return errors;
}
