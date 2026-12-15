import { describe, expect, it } from "vitest";
import type { Me } from "./auth";
import { homeFor } from "./auth";
import { activeItem, navFor } from "./nav";

const me = (portal: string, perms: string[], extra: Partial<Me> = {}): Me => ({
  id: "u", institutionId: "i", email: "x@example.test", fullName: "Test User", roles: [], portal, campusIds: [],
  permissions: Object.fromEntries(perms.map((p) => [p, "ALL"])), ...extra,
});

describe("navigation follows permissions", () => {
  it("a teacher never sees payroll, finance or access control", () => {
    const keys = navFor(me("TEACHER", ["attendance.mark", "attendance.read", "assignment.manage", "marks.enter", "student.read"], { employeeId: "e" })).map((n) => n.key);
    expect(keys).not.toContain("payroll");
    expect(keys).not.toContain("finance");
    expect(keys).not.toContain("access");
    expect(keys).toContain("me");
  });
  it("an approver with payroll.approve sees payroll", () => {
    expect(navFor(me("ADMIN", ["payroll.approve", "dashboard.admin"])).map((n) => n.key)).toContain("payroll");
  });
  it("picks the most specific nav item for a path", () => {
    const items = navFor(me("ADMIN", ["payroll.prepare", "fees.read", "fees.configure", "student.read", "dashboard.admin"]));
    expect(activeItem(items, "/fees/setup")?.key).toBe("fees");
    expect(activeItem(items, "/payroll/abc")?.key).toBe("payroll");
    expect(activeItem(items, "/nowhere")).toBeUndefined();
  });
  it("sends each portal to its own home page", () => {
    expect(homeFor(me("PARENT", []))).toBe("/family");
    expect(homeFor(me("TEACHER", []))).toBe("/teacher");
    expect(homeFor(me("ADMIN", ["dashboard.admin"]))).toBe("/dashboard");
    expect(homeFor(me("PLATFORM", []))).toBe("/platform");
  });
});
