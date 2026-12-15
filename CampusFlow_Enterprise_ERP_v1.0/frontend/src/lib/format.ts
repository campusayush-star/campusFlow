const inr = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 0 });
const inr2 = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", minimumFractionDigits: 2, maximumFractionDigits: 2 });
const num = new Intl.NumberFormat("en-IN");

export function money(v: unknown, decimals = false): string {
  const n = typeof v === "number" ? v : Number(v ?? 0);
  if (!Number.isFinite(n)) return "—";
  return (decimals ? inr2 : inr).format(n);
}

/** Compact Indian notation: ₹18.4L, ₹2.1Cr. */
export function moneyShort(v: unknown): string {
  const n = Number(v ?? 0);
  if (Math.abs(n) >= 1e7) return `₹${(n / 1e7).toFixed(2)}Cr`;
  if (Math.abs(n) >= 1e5) return `₹${(n / 1e5).toFixed(1)}L`;
  if (Math.abs(n) >= 1e3) return `₹${(n / 1e3).toFixed(1)}k`;
  return money(n);
}

export function count(v: unknown) { return num.format(Number(v ?? 0)); }

export function pct(v: unknown) {
  if (v === null || v === undefined || v === "") return "—";
  return `${Number(v).toFixed(1)}%`;
}

/** Dates from the API are ISO dates (YYYY-MM-DD) or ISO instants. */
export function date(v: unknown, withYear = true): string {
  if (!v) return "—";
  const s = String(v);
  const d = /^\d{4}-\d{2}-\d{2}$/.test(s) ? new Date(`${s}T00:00:00`) : new Date(s);
  if (Number.isNaN(d.getTime())) return s;
  return d.toLocaleDateString("en-IN", { day: "2-digit", month: "short", ...(withYear ? { year: "numeric" } : {}) });
}

export function dateTime(v: unknown): string {
  if (!v) return "—";
  const d = new Date(String(v));
  if (Number.isNaN(d.getTime())) return String(v);
  return d.toLocaleString("en-IN", { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" });
}

export function time(v: unknown): string {
  if (!v) return "—";
  const s = String(v);
  if (/^\d{2}:\d{2}/.test(s)) return s.slice(0, 5);
  return new Date(s).toLocaleTimeString("en-IN", { hour: "2-digit", minute: "2-digit" });
}

export function initials(name?: string | null) {
  return (name ?? "?").split(/\s+/).filter(Boolean).map((x) => x[0]).slice(0, 2).join("").toUpperCase();
}

export function today(): string {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}

export function monthStart(): string { return today().slice(0, 8) + "01"; }

export function humanize(code?: string | null) {
  if (!code) return "—";
  return code.toLowerCase().replace(/_/g, " ").replace(/^\w/, (c) => c.toUpperCase());
}

const tone: Record<string, string> = {
  PAID: "", PRESENT: "", APPROVED: "", ACTIVE: "", SENT: "", COMPLETED: "", PUBLISHED: "", LOCKED: "", EVALUATED: "", PASS: "", ENROLLED: "", CONNECTED: "", RESOLVED: "", ADMITTED: "",
  DUE: "warn", PARTIAL: "warn", PENDING: "warn", LATE: "warn", SUBMITTED: "blue", UNDER_REVIEW: "blue", CALCULATED: "blue", DRAFT: "grey", QUEUED: "grey", DEFERRED: "warn",
  ABSENT: "red", FAILED: "red", REJECTED: "red", FAIL: "red", OVERDUE: "red", ERROR: "red", EXPIRED: "grey", CANCELLED: "grey", SUPPRESSED: "grey", SKIPPED: "grey",
  EXCUSED: "sky", HALF_DAY: "warn", ON_LEAVE: "purple", SANDBOX: "purple", MOCK: "purple", NOT_CONFIGURED: "grey", DISCONNECTED: "grey", RESUBMISSION_REQUIRED: "pink",
  MARKS_ENTRY: "blue", SCHEDULED: "grey", UNDER_APPROVAL: "warn", OPEN: "warn", IN_PROGRESS: "blue", NEW: "blue", CONTACTED: "sky", VISIT_SCHEDULED: "purple", APPLICATION: "warn", LOST: "grey",
  NOT_STARTED: "grey", MISSED: "red", NOT_MARKED: "grey", CREATED: "grey",
};
export function toneOf(status?: string | null) { return tone[status ?? ""] ?? "grey"; }

export function monthName(y: number, m: number) {
  return new Date(y, m - 1, 1).toLocaleDateString("en-IN", { month: "long", year: "numeric" });
}
