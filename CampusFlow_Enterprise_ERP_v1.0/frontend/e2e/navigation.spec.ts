import { expect, test } from "@playwright/test";
import { login, watchErrors } from "./helpers";

/** Every navigation entry a role can see must load without an error state. */
const ROLES = [
  "admin@sunrise.test", "principal@sunrise.test", "teacher@sunrise.test", "accounts@sunrise.test", "hr@sunrise.test",
  "library@sunrise.test", "transport@sunrise.test", "warden@sunrise.test", "exams@sunrise.test", "admissions@sunrise.test",
  "parent@sunrise.test", "student@sunrise.test", "director@kaveri.test", "admin@pinnacle.test", "platform@campusflow.test",
];

for (const email of ROLES) {
  test(`navigation works for ${email}`, async ({ page }) => {
    const errors = watchErrors(page);
    await login(page, email);
    const links = await page.locator("aside.side .side-links a").evaluateAll((as) => [...new Set(as.map((a) => (a as HTMLAnchorElement).getAttribute("href")!))]);
    expect(links.length).toBeGreaterThan(0);
    const visited = new Set<string>();
    const queue = [...links];
    while (queue.length) {
      const href = queue.shift()!;
      if (visited.has(href)) continue;
      visited.add(href);
      await page.goto(href);
      await expect(page.locator("main")).toBeVisible();
      await page.waitForLoadState("networkidle");
      const failed = await page.locator(".state.error").allInnerTexts();
      expect(failed, `${email} ${href} shows an error`).toEqual([]);
      for (const sub of await page.locator("aside.side .side-links a").evaluateAll((as) => as.map((a) => (a as HTMLAnchorElement).getAttribute("href")!))) if (!visited.has(sub)) queue.push(sub);
    }
    expect(errors, `${email} console errors`).toEqual([]);
    test.info().annotations.push({ type: "pages", description: `${visited.size} pages: ${[...visited].join(" ")}` });
  });
}
