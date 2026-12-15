"use client";
import Link from "next/link";
import { useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { count, date, humanize, money, moneyShort, monthStart, pct, today } from "@/lib/format";
import { Banner, Empty, Loading, Metric, Modal, Panel, Pill, Q } from "@/components/ui";
import { barOption, Chart, donutOption, lineOption, PALETTE } from "@/components/chart";

type Widget = { id: string; title: string; permission: string; size: "full" | "half" | "third" };
type Widgets = { available: Widget[]; layout: string[] };
type Inst = { name: string; campuses: { id: string; name: string }[]; academicYears: { name: string; isCurrent: boolean }[] };
type Data = {
  kpis?: Record<string, number>;
  attendanceTrend?: { day: string; percent: number; absent: number }[];
  feeTrend?: { day: string; amount: number; receipts: number }[];
  outstandingByClass?: { class: string; outstanding: number; overdueStudents: number }[];
  staffToday?: { status: string; count: number }[];
  admissionsFunnel?: { stage: string; count: number }[];
  expenseByCategory?: { category: string; amount: number }[];
  approvals?: Record<string, number>;
  lowAttendance?: { id: string; name: string; class: string; percent: number }[];
  recentPayments?: { receiptNo: string; student: string; amount: number; method: string; issuedAt: string }[];
  communication?: { channel: string; sent: number; failed: number; pending: number; suppressed: number }[];
  upcoming?: { title: string; date: string; kind: string; location?: string }[];
};

const APPROVAL_LINKS: Record<string, [string, string]> = {
  leave: ["Leave requests", "/hr/leave"], expenses: ["Expense vouchers", "/finance"], concessions: ["Fee concessions", "/fees/concessions"],
  payroll: ["Payroll runs", "/payroll"], staffAttendance: ["Staff attendance exceptions", "/hr/attendance"], marks: ["Marks awaiting approval", "/exams"],
};

export default function Dashboard() {
  const { me } = useAuth();
  const [campusId, setCampusId] = useState("");
  const [from, setFrom] = useState(monthStart());
  const [to, setTo] = useState(today());
  const [customise, setCustomise] = useState(false);
  const inst = useGet<Inst>("/institution");
  const widgets = useGet<Widgets>("/dashboard/widgets");
  const data = useGet<Data>("/dashboard/command-centre", { campusId, from, to });
  const year = inst.data?.academicYears.find((y) => y.isCurrent)?.name;

  return (
    <>
      <div className="hero">
        <div className="eyebrow">INSTITUTION OVERVIEW{year ? ` · ACADEMIC YEAR ${year}` : ""}</div>
        <h1>{inst.data?.name ?? "Your campus"}, at a glance.</h1>
        <p>Live figures from attendance, fees, people and approvals. Everything below links through to the records behind it.</p>
      </div>
      <div className="toolbar no-print" style={{ marginBottom: 10 }}>
        <div className="filters">
          <label className="small muted" htmlFor="campus">Campus</label>
          <select id="campus" value={campusId} onChange={(e) => setCampusId(e.target.value)}>
            <option value="">All campuses</option>
            {inst.data?.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
          <label className="small muted" htmlFor="from">From</label>
          <input id="from" type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} />
          <label className="small muted" htmlFor="to">To</label>
          <input id="to" type="date" value={to} min={from} onChange={(e) => setTo(e.target.value)} />
        </div>
        <div className="btn-row">
          <button className="btn" onClick={() => data.refetch()}>Refresh</button>
          <button className="btn" onClick={() => setCustomise(true)}>Customise widgets</button>
        </div>
      </div>
      <Q q={widgets}>{(w) => (
        <Q q={data}>{(d) => (
          <div className="wgrid">
            {w.layout.map((id) => {
              const def = w.available.find((a) => a.id === id);
              if (!def) return null;
              return <div key={id} className={`w-${def.size}`}><WidgetView id={id} title={def.title} d={d} from={from} to={to} /></div>;
            })}
            {w.layout.length === 0 && <div className="w-full"><Empty title="No widgets selected">Use “Customise widgets” to choose what appears here.</Empty></div>}
          </div>
        )}</Q>
      )}</Q>
      {widgets.data && <Customise open={customise} onClose={() => setCustomise(false)} w={widgets.data} />}
      {!me?.permissions["dashboard.admin"] && <Banner tone="warn">Your role does not include the command centre.</Banner>}
    </>
  );
}

function WidgetView({ id, title, d, from, to }: { id: string; title: string; d: Data; from: string; to: string }) {
  switch (id) {
    case "kpis": {
      const k = d.kpis ?? {};
      return (
        <div className="metrics" style={{ marginBottom: 0 }}>
          <Link href="/students" className="kpi-link"><Metric label="Enrolled students" value={count(k.students)} note={`${count(k.openEnquiries)} open admission enquiries`} icon="♙" tone="blue" /></Link>
          <Link href="/attendance" className="kpi-link"><Metric label="Attendance today" value={k.attendanceToday == null ? "Not taken" : pct(k.attendanceToday)} note="Of students marked today" icon="◷" tone="green" /></Link>
          <Link href="/fees" className="kpi-link"><Metric label="Fees collected" value={moneyShort(k.collected)} note={`${date(from, false)} – ${date(to, false)}`} icon="₹" tone="yellow" /></Link>
          <Link href="/fees/defaulters" className="kpi-link"><Metric label="Outstanding dues" value={moneyShort(k.outstanding)} note={`${count(k.overdueStudents)} students overdue`} icon="!" tone="maroon" /></Link>
          <Link href="/hr/attendance" className="kpi-link"><Metric label="Staff present" value={`${count(k.staffPresent)} / ${count(k.staff)}`} note="Checked in or marked today" icon="♧" tone="purple" /></Link>
        </div>
      );
    }
    case "attendanceTrend": {
      const rows = d.attendanceTrend ?? [];
      return <Panel title={title} meta="% PRESENT">{rows.length ? <Chart label={title} option={lineOption(rows.map((r) => date(r.day, false)), [{ name: "Present %", data: rows.map((r) => r.percent), area: true }], { min: 50, max: 100, valueFormatter: (v) => `${v}%` })} /> : <Empty title="No attendance taken in this period" />}</Panel>;
    }
    case "feeTrend": {
      const rows = d.feeTrend ?? [];
      return <Panel title={title} meta="VERIFIED RECEIPTS">{rows.length ? <Chart label={title} option={barOption(rows.map((r) => date(r.day, false)), [{ name: "Collected", data: rows.map((r) => r.amount), color: PALETTE[2] }], { valueFormatter: (v) => money(v) })} /> : <Empty title="No collections in this period">Payments appear here only after they are verified.</Empty>}</Panel>;
    }
    case "outstandingByClass": {
      const rows = d.outstandingByClass ?? [];
      return <Panel title={title} meta="DUE NOW" actions={<Link className="btn sm" href="/fees/defaulters">Defaulters</Link>}>{rows.length ? <Chart label={title} option={barOption(rows.map((r) => r.class), [{ name: "Outstanding", data: rows.map((r) => r.outstanding), color: PALETTE[2] }], { horizontal: true, valueFormatter: (v) => money(v) })} /> : <Empty title="Nothing outstanding" />}</Panel>;
    }
    case "staffToday": {
      const rows = d.staffToday ?? [];
      return <Panel title={title} meta="TODAY">{rows.length ? <Chart label={title} option={donutOption(rows.map((r) => ({ name: humanize(r.status), value: r.count })))} /> : <Empty title="No staff records today" />}</Panel>;
    }
    case "admissionsFunnel": {
      const rows = d.admissionsFunnel ?? [];
      return <Panel title={title} meta="ENQUIRIES" actions={<Link className="btn sm" href="/admissions">Pipeline</Link>}>{rows.length ? <Chart label={title} option={barOption(rows.map((r) => humanize(r.stage)), [{ name: "Enquiries", data: rows.map((r) => r.count), color: PALETTE[3] }])} /> : <Empty title="No enquiries" />}</Panel>;
    }
    case "expenseByCategory": {
      const rows = d.expenseByCategory ?? [];
      return <Panel title={title} meta="APPROVED + PAID" actions={<Link className="btn sm" href="/finance">Expenses</Link>}>{rows.length ? <Chart label={title} option={donutOption(rows.map((r) => ({ name: r.category, value: r.amount })), (v) => money(v))} /> : <Empty title="No expenses in this period" />}</Panel>;
    }
    case "approvals": {
      const a = d.approvals ?? {};
      return (
        <Panel title={title} meta="WAITING ON YOU">
          {Object.entries(APPROVAL_LINKS).map(([k, [label, href]]) => (
            <Link key={k} href={href} className="list-row"><span>{label}</span><Pill status={(a[k] ?? 0) > 0 ? "PENDING" : "DONE"} label={String(a[k] ?? 0)} /></Link>
          ))}
        </Panel>
      );
    }
    case "lowAttendance": {
      const rows = d.lowAttendance ?? [];
      return (
        <Panel title={title} meta="BELOW THRESHOLD" actions={<Link className="btn sm" href="/students/early-warnings">Early warnings</Link>}>
          {rows.length === 0 && <Empty title="No students below the threshold" />}
          {rows.slice(0, 7).map((r) => <Link key={r.id} href={`/students/${r.id}`} className="list-row"><span><b>{r.name}</b> <small className="muted">{r.class}</small></span><span className="pill red">{pct(r.percent)}</span></Link>)}
        </Panel>
      );
    }
    case "recentPayments": {
      const rows = d.recentPayments ?? [];
      return (
        <Panel title={title} meta="RECEIPTS">
          {rows.length === 0 && <Empty title="No payments yet" />}
          {rows.slice(0, 7).map((r) => <div key={r.receiptNo} className="list-row"><span><b>{r.student}</b><br /><small className="muted mono">{r.receiptNo} · {humanize(r.method)}</small></span><b>{money(r.amount)}</b></div>)}
        </Panel>
      );
    }
    case "communication": {
      const rows = d.communication ?? [];
      return (
        <Panel title={title} meta="DELIVERY STATUS" actions={<Link className="btn sm" href="/communication">Messages</Link>}>
          <table className="mini"><thead><tr><th>Channel</th><th className="num">Sent</th><th className="num">Failed</th><th className="num">Queued</th><th className="num">Suppressed</th></tr></thead>
            <tbody>{rows.map((r) => <tr key={r.channel}><td>{humanize(r.channel)}</td><td className="num">{r.sent}</td><td className="num">{r.failed}</td><td className="num">{r.pending}</td><td className="num">{r.suppressed}</td></tr>)}</tbody></table>
          <p className="tiny muted" style={{ marginTop: 6 }}>Suppressed messages had no consent, no address or the channel switched off.</p>
        </Panel>
      );
    }
    case "upcoming": {
      const rows = d.upcoming ?? [];
      return (
        <Panel title={title} meta="NEXT 30 DAYS">
          {rows.length === 0 && <Empty title="Nothing scheduled" />}
          {rows.map((r, i) => <div key={i} className="list-row"><span><b>{r.title}</b><br /><small className="muted">{humanize(r.kind)}{r.location ? ` · ${r.location}` : ""}</small></span><small>{date(r.date)}</small></div>)}
        </Panel>
      );
    }
    default:
      return <Panel title={title}><Loading /></Panel>;
  }
}

function Customise({ open, onClose, w }: { open: boolean; onClose: () => void; w: Widgets }) {
  const [sel, setSel] = useState<string[]>(w.layout);
  const qc = useQueryClient();
  const save = useAction((ids: string[]) => api.put("/dashboard/layout", ids), { success: "Dashboard layout saved", onDone: () => { qc.invalidateQueries({ queryKey: ["/dashboard/widgets"] }); onClose(); } });
  const move = (id: string, dir: -1 | 1) => setSel((s) => { const i = s.indexOf(id); const j = i + dir; if (j < 0 || j >= s.length) return s; const n = [...s]; [n[i], n[j]] = [n[j], n[i]]; return n; });
  const ordered = [...sel.map((id) => w.available.find((a) => a.id === id)!).filter(Boolean), ...w.available.filter((a) => !sel.includes(a.id))];
  return (
    <Modal open={open} onClose={onClose} title="Customise your dashboard" footer={<>
      <button className="btn" onClick={() => setSel(w.available.map((a) => a.id))}>Show all</button>
      <button className="btn primary" disabled={save.isPending} onClick={() => save.mutate(sel)}>Save layout</button>
    </>}>
      <p className="small muted">Only widgets your role is allowed to see are listed. Your layout is saved to your account.</p>
      {ordered.map((a) => {
        const on = sel.includes(a.id);
        return (
          <div key={a.id} className={`list-row${on ? "" : " widget-hidden"}`}>
            <label className="check"><input type="checkbox" checked={on} onChange={() => setSel((s) => (on ? s.filter((x) => x !== a.id) : [...s, a.id]))} /> {a.title}</label>
            {on && <span className="btn-row"><button className="btn sm" aria-label={`Move ${a.title} up`} onClick={() => move(a.id, -1)}>↑</button><button className="btn sm" aria-label={`Move ${a.title} down`} onClick={() => move(a.id, 1)}>↓</button></span>}
          </div>
        );
      })}
    </Modal>
  );
}
