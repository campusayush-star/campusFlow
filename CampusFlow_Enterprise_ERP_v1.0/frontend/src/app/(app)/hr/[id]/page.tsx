"use client";
import { use, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, humanize, money } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Photo, Pill, Q } from "@/components/ui";
import type { Ref } from "../page";

type E = { id: string; employeeCode: string; firstName: string; lastName: string; email?: string; phone?: string; dateOfBirth?: string; gender?: string; category: string; department?: string; designation?: string; manager?: string; employmentType?: string; joiningDate: string; status: string; workLocation?: string; isSample: boolean; bankIfsc?: string; bankAccount?: string; pan?: string; emergencyContactName?: string; emergencyContactPhone?: string; campus?: string; photoUrl?: string; shift?: { name: string; start: string; end: string; grace: number; weeklyOffs: string }; salary?: { monthlyBasic: number; effectiveFrom: string } };

export default function Employee({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { can } = useAuth();
  const q = useGet<E>(`/hr/employees/${id}`);
  const [modal, setModal] = useState<"" | "salary" | "shift">("");
  return (
    <div className="page">
      <Q q={q}>{(e) => (
        <>
          <div className="spread" style={{ alignItems: "center", marginBottom: 12 }}>
            <div className="person" style={{ gap: 14 }}>
              <Photo src={e.photoUrl} name={`${e.firstName} ${e.lastName}`} sample={e.isSample} size={72} />
              <div><h1 style={{ fontSize: 19, margin: 0 }}>{e.firstName} {e.lastName}</h1><div className="small muted"><span className="mono">{e.employeeCode}</span> · {e.designation} · {e.department} · {e.campus}</div><div style={{ marginTop: 4 }}><Pill status={e.status} /></div></div>
            </div>
            {can("employee.manage") && <div className="btn-row"><button className="btn" onClick={() => setModal("shift")}>Change shift</button>{can("payroll.prepare") && <button className="btn" onClick={() => setModal("salary")}>Revise salary</button>}</div>}
          </div>
          <div className="grid2">
            <Panel title="Employment"><dl className="kv">
              <dt>Category</dt><dd>{humanize(e.category)}</dd><dt>Type</dt><dd>{humanize(e.employmentType)}</dd><dt>Joined</dt><dd>{date(e.joiningDate)}</dd>
              <dt>Reports to</dt><dd>{e.manager ?? "—"}</dd><dt>Work location</dt><dd>{e.workLocation ?? "—"}</dd>
              <dt>Shift</dt><dd>{e.shift ? `${e.shift.name} · ${e.shift.start}–${e.shift.end} · ${e.shift.grace} min grace · off ${e.shift.weeklyOffs}` : "—"}</dd></dl></Panel>
            <Panel title="Personal & contact"><dl className="kv">
              <dt>Email</dt><dd>{e.email ?? "—"}</dd><dt>Phone</dt><dd>{e.phone ?? "—"}</dd><dt>Date of birth</dt><dd>{date(e.dateOfBirth)}</dd><dt>Gender</dt><dd>{humanize(e.gender)}</dd>
              <dt>Emergency contact</dt><dd>{e.emergencyContactName ?? "—"} {e.emergencyContactPhone}</dd></dl></Panel>
            <Panel title="Pay & bank" meta={e.bankAccount ? "SENSITIVE · VIEW AUDITED" : "MASKED"}>
              {e.salary ? <dl className="kv"><dt>Monthly basic</dt><dd>{money(e.salary.monthlyBasic)}</dd><dt>Effective from</dt><dd>{date(e.salary.effectiveFrom)}</dd></dl> : <p className="small muted">Salary is visible to payroll roles only.</p>}
              <dl className="kv"><dt>Bank account</dt><dd className="mono">{e.bankAccount ?? "Hidden"}</dd><dt>IFSC</dt><dd className="mono">{e.bankIfsc ?? "—"}</dd><dt>PAN</dt><dd className="mono">{e.pan ?? "—"}</dd></dl>
            </Panel>
          </div>
          {modal === "salary" && <Salary id={id} onClose={() => { setModal(""); q.refetch(); }} />}
          {modal === "shift" && <Shift id={id} onClose={() => { setModal(""); q.refetch(); }} />}
        </>
      )}</Q>
    </div>
  );
}

function Salary({ id, onClose }: { id: string; onClose: () => void }) {
  const [f, setF] = useState({ monthlyBasic: "", overtimeHourlyRate: "0", effectiveFrom: new Date().toISOString().slice(0, 8) + "01" });
  const go = useAction(() => api.post(`/hr/employees/${id}/salary`, f), { success: "Salary revision saved", onDone: onClose });
  return (
    <Modal open title="Revise salary" onClose={onClose} footer={<button className="btn primary" disabled={!(Number(f.monthlyBasic) > 0) || go.isPending} onClick={() => go.mutate()}>Save revision</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="s1">Monthly basic (₹)</label><input id="s1" type="number" value={f.monthlyBasic} onChange={(e) => setF({ ...f, monthlyBasic: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="s2">Overtime per hour (₹)</label><input id="s2" type="number" value={f.overtimeHourlyRate} onChange={(e) => setF({ ...f, overtimeHourlyRate: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="s3">Effective from</label><input id="s3" type="date" value={f.effectiveFrom} onChange={(e) => setF({ ...f, effectiveFrom: e.target.value })} /></div>
      </div>
      <Banner tone="info">Allowances and deductions follow the institution&apos;s salary components. Locked payroll runs are never recalculated.</Banner>
    </Modal>
  );
}

function Shift({ id, onClose }: { id: string; onClose: () => void }) {
  const ref = useGet<Ref>("/hr/reference");
  const [shiftId, setShift] = useState("");
  const go = useAction(() => api.post(`/hr/employees/${id}/shift`, { shiftId }), { success: "Shift updated", onDone: onClose });
  return (
    <Modal open title="Change shift" onClose={onClose} footer={<button className="btn primary" disabled={!shiftId || go.isPending} onClick={() => go.mutate()}>Save</button>}>
      <div className="formfield full"><label htmlFor="sh">Shift</label><select id="sh" value={shiftId} onChange={(e) => setShift(e.target.value)}><option value="">Choose…</option>{ref.data?.shifts.map((s) => <option key={s.id} value={s.id}>{s.name} · {s.start}–{s.end}</option>)}</select></div>
    </Modal>
  );
}
