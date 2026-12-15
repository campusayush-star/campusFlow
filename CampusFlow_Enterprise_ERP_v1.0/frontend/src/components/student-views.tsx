"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, dateTime, humanize, money, pct } from "@/lib/format";
import { Banner, Empty, Metric, Modal, Panel, Pill, Progress, Q, Table } from "./ui";
import { barOption, Chart } from "./chart";

export type FeeLine = { id: string; description: string; dueDate: string; amount: number; concession: number; fine: number; fineWaived: number; paid: number; status: string; category: string; outstanding: number; daysOverdue: number; finePolicy?: string };
export type FeeAccount = {
  student: { name: string; admissionNo: string; className: string };
  lines: FeeLine[];
  summary: { fines: number; outstanding: number; nextDueDate?: string; billed: number; paid: number; overdue: number };
  receipts: { id: string; receiptNo: string; amount: number; method: string; issuedAt: string }[];
  ledger: { id: number; type: string; debit: number; credit: number; narration: string; createdAt?: string; postedAt?: string }[];
};
type Attendance = { attended: number; yearPercentage: number; excused: number; sessions: number; absent: number; late: number; monthPercentage: number; month: string; records: { date: string; period: number; subject: string; status: string }[] };
type Result = { examId: string; exam: string; type: string; publishedAt: string; obtained: number; max: number; percentage: number; grade: string; gradePoint: number; status: string; rank?: number; classSize?: number; subjects: { subject: string; component: string; marks: number | null; max: number; pass: number; absent: boolean }[] };
type Assignment = { id: string; title: string; instructions: string; subject: string; maxMarks: number; dueAt: string; allowLate: boolean; status: string; teacher: string; marks?: number; feedback?: string; submittedAt?: string };

export function FeesView({ studentId, canPay }: { studentId: string; canPay?: boolean }) {
  const q = useGet<FeeAccount>(`/fees/students/${studentId}`);
  const [sel, setSel] = useState<string[]>([]);
  const [paying, setPaying] = useState(false);
  return (
    <Q q={q}>{(a) => {
      const due = a.lines.filter((l) => l.outstanding > 0);
      const total = due.filter((l) => sel.includes(l.id)).reduce((s, l) => s + l.outstanding, 0);
      return (
        <>
          <div className="metrics">
            <Metric label="Total billed" value={money(a.summary.billed)} note="This academic year" icon="₹" tone="blue" />
            <Metric label="Paid" value={money(a.summary.paid)} note={`${a.receipts.length} receipts`} icon="✓" tone="green" />
            <Metric label="Outstanding" value={money(a.summary.outstanding)} note={a.summary.nextDueDate ? `Next due ${date(a.summary.nextDueDate)}` : "Nothing due"} icon="!" tone="maroon" />
            <Metric label="Late fines" value={money(a.summary.fines)} note={a.summary.overdue ? `${a.summary.overdue} overdue items` : "No overdue items"} icon="⏱" tone="yellow" />
          </div>
          <Panel title="Fee components" meta="ASSIGNED TO THIS ENROLMENT" actions={canPay && due.length > 0 ? <button className="btn primary" disabled={total <= 0} onClick={() => setPaying(true)}>Pay {total > 0 ? money(total) : "selected"}</button> : undefined} pad={false}>
            <Table rows={a.lines} rowKey={(l) => l.id} cols={[
              ...(canPay ? [{ key: "sel", label: "", width: 28, render: (l: FeeLine) => l.outstanding > 0 ? <input type="checkbox" aria-label={`Select ${l.description}`} checked={sel.includes(l.id)} onChange={(e) => setSel((s) => e.target.checked ? [...s, l.id] : s.filter((x) => x !== l.id))} /> : null }] : []),
              { key: "description", label: "Component", render: (l) => <><b>{l.description}</b><br /><small className="muted">{l.finePolicy}</small></> },
              { key: "dueDate", label: "Due", render: (l) => <>{date(l.dueDate)}{l.daysOverdue > 0 && <><br /><small className="muted">{l.daysOverdue} days overdue</small></>}</> },
              { key: "amount", label: "Amount", num: true, render: (l) => money(l.amount) },
              { key: "concession", label: "Concession", num: true, render: (l) => l.concession ? `− ${money(l.concession)}` : "—" },
              { key: "fine", label: "Fine", num: true, render: (l) => l.fine ? money(l.fine - l.fineWaived) : "—" },
              { key: "paid", label: "Paid", num: true, render: (l) => money(l.paid) },
              { key: "outstanding", label: "Balance", num: true, render: (l) => <b>{money(l.outstanding)}</b> },
              { key: "status", label: "Status", render: (l) => <Pill status={l.status} /> },
            ]} />
          </Panel>
          <div className="grid2" style={{ marginTop: 10 }}>
            <Panel title="Receipts" meta="ISSUED AFTER VERIFIED PAYMENT" pad={false}>
              <Table rows={a.receipts} empty="No receipts yet." cols={[
                { key: "receiptNo", label: "Receipt", render: (r) => <Link className="mono" href={`/receipts/${r.id}`}>{r.receiptNo}</Link> },
                { key: "issuedAt", label: "Date", render: (r) => date(r.issuedAt) },
                { key: "method", label: "Method", render: (r) => humanize(r.method) },
                { key: "amount", label: "Amount", num: true, render: (r) => money(r.amount) },
              ]} />
            </Panel>
            <Panel title="Ledger" meta="IMMUTABLE" pad={false}>
              <Table rows={a.ledger.slice(-12).reverse()} rowKey={(l) => String(l.id)} cols={[
                { key: "type", label: "Entry", render: (l) => <><Pill status={l.type} /><br /><small className="muted">{l.narration}</small></> },
                { key: "debit", label: "Debit", num: true, render: (l) => (l.debit ? money(l.debit) : "") },
                { key: "credit", label: "Credit", num: true, render: (l) => (l.credit ? money(l.credit) : "") },
              ]} />
            </Panel>
          </div>
          {paying && <Checkout studentId={studentId} lineIds={sel} onClose={() => { setPaying(false); setSel([]); q.refetch(); }} />}
        </>
      );
    }}</Q>
  );
}

type Order = { id: string; orderRef: string; amount: number; status: string; expiresAt: string; qrDataUrl?: string; sandbox: boolean; receiptId?: string; failureReason?: string; gatewayKey?: string; items?: { description: string; amount: number }[] };
const METHODS = [["UPI_QR", "UPI QR"], ["UPI", "UPI ID / app"], ["CARD", "Debit / credit card"], ["NETBANKING", "Net banking"]] as const;

/** Server-side order with a 5-minute window. A receipt only appears after the backend verifies the payment. */
export function Checkout({ studentId, lineIds, onClose }: { studentId: string; lineIds: string[]; onClose: () => void }) {
  const [method, setMethod] = useState<string>("UPI_QR");
  const [order, setOrder] = useState<Order | null>(null);
  const [left, setLeft] = useState(0);
  const [err, setErr] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const create = async () => {
    setBusy(true); setErr(null);
    try { setOrder(await api.post<Order>("/payments/orders", { studentId, lineIds, method })); } catch (e) { setErr((e as Error).message); } finally { setBusy(false); }
  };
  useEffect(() => {
    if (!order || order.status !== "CREATED") return;
    const tick = () => setLeft(Math.max(0, Math.round((new Date(order.expiresAt).getTime() - Date.now()) / 1000)));
    tick();
    const t = setInterval(tick, 1000);
    const poll = setInterval(async () => { try { const o = await api.get<Order>(`/payments/orders/${order.id}`); if (o.status !== order.status) setOrder({ ...order, ...o }); } catch { /* keep */ } }, 4000);
    return () => { clearInterval(t); clearInterval(poll); };
  }, [order]);

  const simulate = async (outcome: "SUCCESS" | "FAILURE") => {
    if (!order) return;
    setBusy(true); setErr(null);
    try {
      await api.post(`/payments/orders/${order.id}/sandbox-simulate`, { outcome, method });
      setOrder({ ...order, ...(await api.get<Order>(`/payments/orders/${order.id}`)) });
    } catch (e) { setErr((e as Error).message); } finally { setBusy(false); }
  };

  const expired = order?.status === "CREATED" && left === 0;
  return (
    <Modal open title="Secure fee payment" onClose={onClose} width={620}>
      {!order && (
        <>
          <p className="small muted">Choose a payment method. A payment request is valid for 5 minutes, and a receipt is issued only after the payment is confirmed by the gateway.</p>
          <div className="pay-methods">
            {METHODS.map(([k, l]) => <button key={k} className={`method${method === k ? " active" : ""}`} onClick={() => setMethod(k)}>{l}</button>)}
          </div>
          {err && <Banner tone="danger">{err}</Banner>}
          <div className="btn-row" style={{ marginTop: 12 }}><button className="btn primary" disabled={busy} onClick={create}>{busy ? "Creating…" : "Continue to payment"}</button></div>
        </>
      )}
      {order && (
        <div className="pay-layout" style={{ gridTemplateColumns: "1fr 1fr" }}>
          <div>
            {order.status === "CREATED" && !expired && (
              <>
                <div className="qrbox">{order.qrDataUrl ? /* eslint-disable-next-line @next/next/no-img-element */ <img className="qr-img" src={order.qrDataUrl} alt="UPI payment QR code" width={170} height={170} /> : <div className="qrplaceholder">Gateway checkout</div>}</div>
                <div className={`timer ${left > 60 ? "ok" : ""}`} aria-live="polite">Expires in {Math.floor(left / 60)}:{String(left % 60).padStart(2, "0")}</div>
              </>
            )}
            {expired && <Banner tone="warn">This payment request has expired. No money was taken through it. Close and start again.</Banner>}
            {order.status === "PAID" && <Banner tone="ok">Payment verified. Your receipt is ready.</Banner>}
            {order.status === "FAILED" && <Banner tone="danger">The payment failed{order.failureReason ? `: ${order.failureReason}` : ""}. No receipt was issued.</Banner>}
            {order.status === "EXPIRED" && <Banner tone="warn">This payment request expired.</Banner>}
          </div>
          <div className="pay-summary">
            <div className="small muted">Order <span className="mono">{order.orderRef}</span></div>
            {(order.items ?? []).map((i, n) => <div key={n} className="sumrow"><span>{i.description}</span><b>{money(i.amount)}</b></div>)}
            <div className="sumrow total"><span>Total</span><b>{money(order.amount)}</b></div>
            {order.sandbox && order.status === "CREATED" && !expired && (
              <>
                <Banner tone="info">Sandbox gateway: no real money moves. Use these buttons to send a signed sandbox webhook through the same verification path as live payments.</Banner>
                <div className="btn-row"><button className="btn green" disabled={busy} onClick={() => simulate("SUCCESS")}>Simulate success</button><button className="btn danger" disabled={busy} onClick={() => simulate("FAILURE")}>Simulate failure</button></div>
              </>
            )}
            {order.status === "PAID" && order.receiptId && <Link className="btn primary full" href={`/receipts/${order.receiptId}`}>View receipt</Link>}
            {err && <Banner tone="danger">{err}</Banner>}
          </div>
        </div>
      )}
    </Modal>
  );
}

export function AttendanceView({ studentId }: { studentId: string }) {
  const q = useGet<Attendance>(`/attendance/students/${studentId}`);
  return (
    <Q q={q}>{(a) => (
      <>
        <div className="metrics">
          <Metric label="This year" value={pct(a.yearPercentage)} note={`${a.attended} of ${a.sessions} sessions`} icon="◷" tone={a.yearPercentage < 75 ? "maroon" : "green"} />
          <Metric label="This month" value={pct(a.monthPercentage)} note={a.month} icon="▤" tone="blue" />
          <Metric label="Absences" value={a.absent} note={`${a.excused} excused`} icon="✕" tone="maroon" />
          <Metric label="Late arrivals" value={a.late} note="This year" icon="⏱" tone="yellow" />
        </div>
        {a.yearPercentage < 75 && <Banner tone="warn">Attendance is below the 75% threshold. Please speak to the class teacher.</Banner>}
        <Panel title="Recent attendance" meta="LAST 15 SESSIONS" pad={false}>
          <Table rows={a.records} rowKey={(r, i) => `${r.date}-${r.period}-${i}`} cols={[
            { key: "date", label: "Date", render: (r) => date(r.date) },
            { key: "subject", label: "Session", render: (r) => r.period ? `Period ${r.period} · ${r.subject}` : r.subject },
            { key: "status", label: "Status", render: (r) => <Pill status={r.status} /> },
          ]} />
        </Panel>
      </>
    )}</Q>
  );
}

export function ResultsView({ studentId }: { studentId: string }) {
  const q = useGet<Result[]>(`/exams/students/${studentId}/results`);
  return (
    <Q q={q}>{(rows) => rows.length === 0 ? <Empty title="No published results yet">Results appear after the examination cell publishes them.</Empty> : (
      <>
        <Panel title="Progress across examinations" meta="PERCENTAGE">
          <Chart label="Exam percentages" option={barOption([...rows].reverse().map((r) => r.exam), [{ name: "Percentage", data: [...rows].reverse().map((r) => r.percentage) }], { valueFormatter: (v) => `${v}%` })} height={190} />
        </Panel>
        {rows.map((r) => (
          <Panel key={r.examId} title={r.exam} meta={`PUBLISHED ${date(r.publishedAt)}`} actions={<Link className="btn sm" href={`/report-card/${studentId}/${r.examId}`}>Report card</Link>}>
            <div className="spread" style={{ marginBottom: 8 }}>
              <span><b style={{ fontSize: 16 }}>{pct(r.percentage)}</b> <span className="muted small">{r.obtained} / {r.max}</span></span>
              <span className="btn-row"><Pill status="INFO" label={`Grade ${r.grade}`} /><Pill status={r.status} />{r.rank && <span className="pill purple">Rank {r.rank} of {r.classSize}</span>}</span>
            </div>
            <table className="mini"><thead><tr><th>Subject</th><th className="num">Marks</th><th className="num">Max</th><th style={{ width: "35%" }}>Score</th></tr></thead>
              <tbody>{r.subjects.map((s, i) => <tr key={i}><td>{s.subject} <small className="muted">{humanize(s.component)}</small></td><td className="num">{s.absent ? "AB" : s.marks}</td><td className="num">{s.max}</td><td><Progress value={s.absent || s.marks == null ? 0 : (s.marks / s.max) * 100} tone={s.absent || (s.marks ?? 0) < s.pass ? "red" : undefined} /></td></tr>)}</tbody></table>
          </Panel>
        ))}
      </>
    )}</Q>
  );
}

export function AssignmentsView({ studentId }: { studentId: string }) {
  const { me } = useAuth();
  const q = useGet<Assignment[]>(`/learning/students/${studentId}/assignments`);
  const [open, setOpen] = useState<Assignment | null>(null);
  const canSubmit = me?.studentId === studentId;
  return (
    <>
      <Panel title="Assignments" meta="CURRENT TERM" pad={false}>
        <Table rows={q.data} empty="No assignments." cols={[
          { key: "title", label: "Assignment", render: (a) => <><b>{a.title}</b><br /><small className="muted">{a.subject} · {a.teacher}</small></> },
          { key: "dueAt", label: "Due", render: (a) => dateTime(a.dueAt) },
          { key: "maxMarks", label: "Marks", num: true, render: (a) => a.marks != null ? `${a.marks} / ${a.maxMarks}` : `— / ${a.maxMarks}` },
          { key: "status", label: "Status", render: (a) => <Pill status={a.status} /> },
          ...(canSubmit ? [{ key: "act", label: "", render: (a: Assignment) => ["NOT_STARTED", "RESUBMISSION_REQUIRED"].includes(a.status) ? <button className="btn sm primary" onClick={() => setOpen(a)}>Submit</button> : a.feedback ? <small className="muted">{a.feedback}</small> : null }] : []),
        ]} />
      </Panel>
      {open && <SubmitAssignment a={open} onClose={() => { setOpen(null); q.refetch(); }} />}
    </>
  );
}

function SubmitAssignment({ a, onClose }: { a: Assignment; onClose: () => void }) {
  const [file, setFile] = useState<File | null>(null);
  const [text, setText] = useState("");
  const submit = useAction(async () => {
    const fd = new FormData();
    if (file) fd.append("file", file);
    fd.append("text", text);
    return api.post(`/learning/assignments/${a.id}/submit`, fd);
  }, { success: "Submission received", onDone: onClose });
  const late = new Date(a.dueAt).getTime() < Date.now();
  return (
    <Modal open title={`Submit: ${a.title}`} onClose={onClose} footer={<button className="btn primary" disabled={submit.isPending || (!file && !text.trim())} onClick={() => submit.mutate()}>Submit</button>}>
      <p className="small">{a.instructions}</p>
      {late && <Banner tone="warn">The due date has passed. {a.allowLate ? "This will be marked as a late submission." : "Late submissions are not accepted for this assignment."}</Banner>}
      <div className="formfield full"><label htmlFor="sub-text">Answer or note</label><textarea id="sub-text" rows={4} value={text} onChange={(e) => setText(e.target.value)} /></div>
      <div className="formfield full"><label htmlFor="sub-file">Attachment (PDF, JPG or PNG, up to 10 MB)</label><input id="sub-file" type="file" accept=".pdf,.jpg,.jpeg,.png" onChange={(e) => setFile(e.target.files?.[0] ?? null)} /></div>
    </Modal>
  );
}
