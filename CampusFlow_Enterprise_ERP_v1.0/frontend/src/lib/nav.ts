import type { Me } from "./auth";

export type NavChild = { label: string; href: string; perm?: string | string[] };
export type NavItem = { key: string; label: string; icon: string; href: string; perm?: string | string[]; when?: (me: Me) => boolean; children?: NavChild[] };

const anyOf = (me: Me, perm?: string | string[]) => !perm || (Array.isArray(perm) ? perm.some((p) => me.permissions[p]) : !!me.permissions[perm]);
const isFamily = (me: Me) => me.portal === "STUDENT" || me.portal === "PARENT";

/** One navigation model; every entry is filtered by the permissions the backend issued. Hiding is cosmetic: the API enforces access. */
export const NAV: NavItem[] = [
  { key: "platform", label: "Tenants", icon: "▦", href: "/platform", perm: "platform.manage" },
  { key: "dashboard", label: "Overview", icon: "⌂", href: "/dashboard", perm: "dashboard.admin" },
  { key: "family", label: "Overview", icon: "⌂", href: "/family", when: isFamily, children: [
    { label: "Overview", href: "/family" }, { label: "Academics & results", href: "/family/academics" }, { label: "Attendance", href: "/family/attendance" },
    { label: "Fee centre", href: "/family/fees" }, { label: "Campus services", href: "/family/services" }, { label: "Requests", href: "/family/requests" } ] },
  { key: "teacher", label: "My day", icon: "⌂", href: "/teacher", when: (me) => me.portal === "TEACHER" || (!!me.employeeId && !!me.permissions["attendance.mark"] && !me.permissions["dashboard.admin"]) },
  { key: "students", label: "Students", icon: "♙", href: "/students", perm: "student.read", when: (me) => !isFamily(me), children: [
    { label: "Student directory", href: "/students" }, { label: "Admit a student", href: "/students/new", perm: "student.create" }, { label: "Early warnings", href: "/students/early-warnings", perm: "student.read" } ] },
  { key: "admissions", label: "Admissions", icon: "✚", href: "/admissions", perm: "admission.manage" },
  { key: "academics", label: "Academics", icon: "▤", href: "/academics", perm: ["academic.manage", "syllabus.manage", "assignment.manage"], when: (me) => !isFamily(me), children: [
    { label: "Classes & timetable", href: "/academics", perm: "academic.read" }, { label: "Assignments", href: "/learning", perm: "assignment.manage" },
    { label: "Syllabus & materials", href: "/learning/syllabus", perm: ["syllabus.manage", "material.manage"] } ] },
  { key: "attendance", label: "Attendance", icon: "◷", href: "/attendance", perm: ["attendance.mark", "attendance.read"], when: (me) => !isFamily(me), children: [
    { label: "Mark attendance", href: "/attendance/mark", perm: "attendance.mark" }, { label: "Registers & reports", href: "/attendance", perm: "attendance.read" } ] },
  { key: "exams", label: "Exams", icon: "★", href: "/exams", perm: ["exam.manage", "marks.enter", "marks.approve"], children: [
    { label: "Examinations", href: "/exams" }, { label: "My marks entry", href: "/exams/marking", perm: "marks.enter" } ] },
  { key: "fees", label: "Fees", icon: "₹", href: "/fees", perm: ["fees.collect", "fees.configure"], children: [
    { label: "Collections", href: "/fees" }, { label: "Defaulters", href: "/fees/defaulters" }, { label: "Fee setup", href: "/fees/setup", perm: "fees.configure" },
    { label: "Concessions", href: "/fees/concessions" } ] },
  { key: "finance", label: "Finance", icon: "▥", href: "/finance", perm: "finance.read", children: [
    { label: "Expenses", href: "/finance" }, { label: "Budgets", href: "/finance/budgets" }, { label: "Cash book", href: "/finance/cashbook" }, { label: "Income & expenditure", href: "/finance/statement" } ] },
  { key: "hr", label: "People", icon: "♧", href: "/hr", perm: ["employee.manage", "staff_attendance.manage", "leave.approve"], children: [
    { label: "Staff directory", href: "/hr" }, { label: "Staff attendance", href: "/hr/attendance", perm: "staff_attendance.manage" },
    { label: "Leave approvals", href: "/hr/leave", perm: "leave.approve" }, { label: "Recruitment", href: "/hr/recruitment", perm: "employee.manage" } ] },
  { key: "payroll", label: "Payroll", icon: "▣", href: "/payroll", perm: ["payroll.prepare", "payroll.approve"] },
  { key: "operations", label: "Campus", icon: "⌘", href: "/operations", perm: ["hostel.manage", "transport.manage", "library.manage", "operations.manage", "wellbeing.manage"], when: (me) => !isFamily(me) },
  { key: "communication", label: "Messages", icon: "✉", href: "/communication", perm: ["communication.send", "automation.manage"] },
  { key: "automation", label: "Automation", icon: "⟳", href: "/automation", perm: "automation.manage" },
  { key: "reports", label: "Reports", icon: "▦", href: "/reports", perm: "reports.read" },
  { key: "access", label: "Access", icon: "⚿", href: "/access", perm: ["access.manage", "users.manage"] },
  { key: "integrations", label: "Integrations", icon: "⇄", href: "/integrations", perm: "integrations.manage" },
  { key: "audit", label: "Audit", icon: "◴", href: "/audit", perm: "audit.read" },
  { key: "settings", label: "Settings", icon: "⚙", href: "/settings", perm: "institution.manage" },
  { key: "me", label: "My work", icon: "☺", href: "/me", when: (me) => !!me.employeeId, children: [
    { label: "Attendance & check-in", href: "/me" }, { label: "Leave", href: "/me/leave" }, { label: "Payslips", href: "/me/payslips" } ] },
];

export function navFor(me: Me): NavItem[] {
  return NAV.filter((n) => anyOf(me, n.perm) && (!n.when || n.when(me)))
    .map((n) => ({ ...n, children: n.children?.filter((c) => anyOf(me, c.perm)) }));
}

export function activeItem(items: NavItem[], pathname: string): NavItem | undefined {
  let best: NavItem | undefined;
  let len = -1;
  for (const n of items) {
    const hrefs = [n.href, ...(n.children?.map((c) => c.href) ?? [])].map((h) => h.split("?")[0]);
    for (const h of hrefs) if ((pathname === h || pathname.startsWith(h + "/")) && h.length > len) { best = n; len = h.length; }
  }
  return best;
}

export const PORTAL_LABEL: Record<string, string> = {
  ADMIN: "Admin portal", TEACHER: "Faculty portal", STAFF: "Staff portal", FINANCE: "Finance portal", HR: "HR portal",
  STUDENT: "Student portal", PARENT: "Parent portal", PLATFORM: "Platform console",
};
