"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { money, monthName } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Table } from "@/components/ui";

type Run = { id: string; year: number; month: number; status: string; workingDays: number; employees: number; totalGross: number; totalDeductions: number; totalNet: number; createdBy?: string; submittedBy?: string; approvedBy?: string };

export default function Payroll() {
  const { can } = useAuth();
  const router = useRouter();
  const runs = useGet<Run[]>("/payroll/runs");
  const [creating, setCreating] = useState(false);
  return (
    <div className="page">
      <PageTitle title="Payroll" intro="Prepare → calculate → submit → approve → lock → bank file. The person who prepares a run cannot approve it, locked runs cannot change, and CampusFlow never transfers salary by itself."
        actions={can("payroll.prepare") && <button className="btn primary" onClick={() => setCreating(true)}>＋ New payroll run</button>} />
      <div className="wf" style={{ gridTemplateColumns: "repeat(6,1fr)" }}>
        {[["1", "Prepare", "Attendance, leave and LOP for the month"], ["2", "Calculate", "Earnings, deductions, overtime"], ["3", "Submit", "Payroll officer sends for approval"], ["4", "Approve", "A different authorised approver"], ["5", "Lock", "Payslips published, no more edits"], ["6", "Bank file", "Download and upload to your bank yourself"]].map(([n, t, d]) => (
          <div key={n} className="wfstep"><small>STEP {n}</small><b>{t}</b><p>{d}</p></div>
        ))}
      </div>
      <Panel pad={false}>
        <Table rows={runs.data} onRow={(r) => router.push(`/payroll/${r.id}`)} empty="No payroll runs yet." cols={[
          { key: "month", label: "Period", render: (r) => <b>{monthName(r.year, r.month)}</b> }, { key: "employees", label: "Employees", num: true },
          { key: "totalGross", label: "Gross", num: true, render: (r) => money(r.totalGross) }, { key: "totalDeductions", label: "Deductions", num: true, render: (r) => money(r.totalDeductions) },
          { key: "totalNet", label: "Net pay", num: true, render: (r) => <b>{money(r.totalNet)}</b> },
          { key: "approvedBy", label: "Prepared / approved", render: (r) => <small>{r.createdBy ?? "—"}<br />{r.approvedBy ? `✓ ${r.approvedBy}` : ""}</small> },
          { key: "status", label: "Status", render: (r) => <Pill status={r.status} /> },
        ]} />
      </Panel>
      {creating && <NewRun onClose={(id) => { setCreating(false); if (id) router.push(`/payroll/${id}`); }} />}
    </div>
  );
}

function NewRun({ onClose }: { onClose: (id?: string) => void }) {
  const now = new Date();
  const prev = new Date(now.getFullYear(), now.getMonth() - 1, 1);
  const [f, setF] = useState({ year: prev.getFullYear(), month: prev.getMonth() + 1 });
  const go = useAction(() => api.post<{ id: string }>("/payroll/runs", f), { success: "Payroll run created", onDone: (r) => onClose(r.id) });
  return (
    <Modal open title="New payroll run" onClose={() => onClose()} footer={<button className="btn primary" disabled={go.isPending} onClick={() => go.mutate()}>Create run</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="r1">Month</label><select id="r1" value={f.month} onChange={(e) => setF({ ...f, month: Number(e.target.value) })}>{Array.from({ length: 12 }, (_, i) => <option key={i} value={i + 1}>{new Date(2000, i, 1).toLocaleDateString("en-IN", { month: "long" })}</option>)}</select></div>
        <div className="formfield"><label htmlFor="r2">Year</label><input id="r2" type="number" value={f.year} onChange={(e) => setF({ ...f, year: Number(e.target.value) })} /></div>
      </div>
      {go.error && <Banner tone="danger">{go.error.message}</Banner>}
    </Modal>
  );
}
