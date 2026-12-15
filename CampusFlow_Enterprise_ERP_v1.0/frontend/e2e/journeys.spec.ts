import { expect, test } from "@playwright/test";
import { login } from "./helpers";

test("teacher takes live attendance with photos and the live strength updates", async ({ page }) => {
  await login(page, "teacher2@sunrise.test");
  await page.goto("/attendance/mark");
  await page.getByRole("heading", { name: "My classes" }).waitFor();
  // Wait until today's timetable has loaded: either slot buttons or the "no classes" message.
  await page.locator(".btnlike").or(page.getByText("No timetabled classes for you on this day.")).first().waitFor();
  const markAll = page.getByRole("button", { name: "Mark all present" });
  const slots = page.locator(".btnlike").filter({ hasText: "To mark" });
  let opened = false;
  if (await slots.count()) {
    await slots.first().click();
    opened = await markAll.waitFor({ timeout: 10_000 }).then(() => true, () => false);
  }
  if (!opened) {
    // No unmarked slot: use the daily register of a class the teacher can access that is not yet submitted.
    const pick = page.getByRole("combobox", { name: "Class" });
    const values = await pick.locator("option").evaluateAll((os) => os.map((o) => (o as HTMLOptionElement).value).filter(Boolean));
    for (const v of values) {
      await pick.selectOption(v);
      await page.waitForLoadState("networkidle");
      if (await markAll.isVisible()) { opened = true; break; }
    }
  }
  test.skip(!opened, "every class this teacher can access is already marked today");
  await page.getByRole("button", { name: "Mark all present" }).click();
  const cards = page.locator(".rcard");
  await expect(cards.first()).toHaveClass(/PRESENT/);
  await cards.first().click();
  await expect(cards.first()).toHaveClass(/ABSENT/);
  await expect(page.locator(".strength")).toContainText("1 absent");
  await page.getByRole("button", { name: /^Submit/ }).click();
  await expect(page.getByText(/Attendance saved/)).toBeVisible();
  await expect(page.getByText("Attendance for this session is submitted")).toBeVisible();
});

test("parent pays a fee through the sandbox gateway and gets a verified receipt", async ({ page }) => {
  await login(page, "parent@sunrise.test");
  await page.goto("/family/fees");
  await page.getByText("Fee components").waitFor();
  await page.locator("table tbody tr").first().waitFor();
  const box = page.locator('input[type="checkbox"][aria-label^="Select"]').first();
  test.skip(!(await box.count()), "nothing outstanding for this child");
  await box.check();
  await page.getByRole("button", { name: /^Pay / }).click();
  await page.getByRole("button", { name: "Continue to payment" }).click();
  await expect(page.getByText(/Expires in/)).toBeVisible();
  await expect(page.getByAltText("UPI payment QR code")).toBeVisible();
  await page.getByRole("button", { name: "Simulate success" }).click();
  await expect(page.getByText("Payment verified")).toBeVisible();
  await page.getByRole("link", { name: "View receipt" }).click();
  await expect(page.getByText("FEE RECEIPT")).toBeVisible();
  await expect(page.getByText(/sandbox, no real money/)).toBeVisible();
});

test("a teacher cannot open payroll: the API refuses even when the URL is typed", async ({ page }) => {
  await login(page, "teacher@sunrise.test");
  await expect(page.locator("nav.topnav")).not.toContainText("Payroll");
  await page.goto("/payroll");
  await expect(page.locator(".state.error")).toContainText("You do not have access to this");
  const api = await page.request.get("/api/v1/payroll/runs");
  expect(api.status()).toBe(401);
});

test("maker-checker: the accountant who raises a voucher cannot approve it", async ({ page }) => {
  await login(page, "accounts@sunrise.test");
  await page.goto("/finance");
  await page.getByRole("button", { name: "＋ New voucher" }).click();
  await page.getByLabel("Category").selectOption({ index: 1 });
  await page.getByLabel("Description").fill("E2E test: stationery");
  await page.getByLabel("Amount (₹)").fill("1234");
  await page.getByRole("button", { name: "Submit for approval" }).click();
  await expect(page.getByText(/sent for approval/)).toBeVisible();
  const row = page.locator("tr", { hasText: "E2E test: stationery" }).first();
  await expect(row).toBeVisible();
  await expect(row.getByRole("button", { name: "Review" })).toHaveCount(0);
});

test("tenant isolation: an admin of one institution cannot read another institution's student", async ({ page, request }) => {
  const token = async (email: string) => (await (await request.post("/api/v1/auth/login", { data: { email, password: "CampusFlow@Demo1" } })).json()).accessToken as string;
  const svps = await token("admin@sunrise.test");
  const kiem = await token("admin@kaveri.test");
  const list = await (await request.get("/api/v1/students?size=1", { headers: { Authorization: `Bearer ${svps}` } })).json();
  const id = list.items[0].id;
  const own = await request.get(`/api/v1/students/${id}`, { headers: { Authorization: `Bearer ${svps}` } });
  expect(own.status()).toBe(200);
  const other = await request.get(`/api/v1/students/${id}`, { headers: { Authorization: `Bearer ${kiem}` } });
  expect(other.status()).toBe(404);
  const anon = await request.get(`/api/v1/students/${id}`);
  expect(anon.status()).toBe(401);
  await page.goto("/login");
});
