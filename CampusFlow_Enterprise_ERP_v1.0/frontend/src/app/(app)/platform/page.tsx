"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { count, date, humanize } from "@/lib/format";
import { Banner, Confirm, Metric, Modal, PageTitle, Panel, Pill, Table } from "@/components/ui";

type Tenant = { id: string; code: string; name: string; type: string; status: string; city?: string; state?: string; createdAt: string; planCode: string; planName: string; maxStudents: number; maxEmployees: number; activeStudents: number; activeEmployees: number };
type Plan = { id: string; code: string; name: string; maxStudents: number; maxEmployees: number; maxCampuses: number; features: string[] };

export default function Platform() {
  const q = useGet<Tenant[]>("/platform/institutions");
  const plans = useGet<Plan[]>("/platform/plans");
  const [onboard, setOnboard] = useState(false);
  const [reset, setReset] = useState(false);
  const setStatus = useAction((v: { id: string; status: string }) => api.post(`/platform/institutions/${v.id}/status`, { status: v.status }), { success: "Tenant status changed", invalidate: ["/platform"] });
  const setPlan = useAction((v: { id: string; planCode: string }) => api.post(`/platform/institutions/${v.id}/plan`, { planCode: v.planCode }), { success: "Plan changed", invalidate: ["/platform"] });
  const doReset = useAction(() => api.post("/demo/reset"), { success: "Demo data reset. Sign in again.", onDone: () => { setReset(false); window.location.href = "/login"; } });
  const t = q.data ?? [];
  return (
    <div className="page">
      <PageTitle title="Platform console" intro="Tenants, plans and lifecycle. The platform operator manages institutions but cannot read their student, fee or payroll records." actions={<><button className="btn" onClick={() => setReset(true)}>Reset demo data</button><button className="btn primary" onClick={() => setOnboard(true)}>＋ Onboard institution</button></>} />
      <div className="metrics">
        <Metric label="Institutions" value={t.length} icon="▦" tone="blue" note={`${t.filter((x) => x.status === "ACTIVE").length} active`} />
        <Metric label="Students" value={count(t.reduce((s, x) => s + x.activeStudents, 0))} icon="♙" tone="purple" />
        <Metric label="Employees" value={count(t.reduce((s, x) => s + x.activeEmployees, 0))} icon="♧" tone="yellow" />
        <Metric label="Plans" value={plans.data?.length ?? 0} icon="★" tone="maroon" />
      </div>
      <Panel pad={false}><Table rows={q.data} cols={[
        { key: "name", label: "Institution", render: (x) => <><b>{x.name}</b><br /><small className="muted">{x.code} · {humanize(x.type)} · {x.city}, {x.state}</small></> },
        { key: "planCode", label: "Plan", render: (x) => <select aria-label="Plan" value={x.planCode} onChange={(e) => setPlan.mutate({ id: x.id, planCode: e.target.value })}>{plans.data?.map((p) => <option key={p.code} value={p.code}>{p.name}</option>)}</select> },
        { key: "activeStudents", label: "Students", num: true, render: (x) => `${count(x.activeStudents)} / ${count(x.maxStudents)}` },
        { key: "activeEmployees", label: "Staff", num: true, render: (x) => `${count(x.activeEmployees)} / ${count(x.maxEmployees)}` },
        { key: "createdAt", label: "Since", render: (x) => date(x.createdAt) },
        { key: "status", label: "Status", render: (x) => <Pill status={x.status} /> },
        { key: "act", label: "", render: (x) => x.status === "ACTIVE" ? <button className="btn sm" onClick={() => setStatus.mutate({ id: x.id, status: "SUSPENDED" })}>Suspend</button> : <button className="btn sm" onClick={() => setStatus.mutate({ id: x.id, status: "ACTIVE" })}>Activate</button> },
      ]} /></Panel>
      {onboard && <Onboard plans={plans.data ?? []} onClose={() => { setOnboard(false); q.refetch(); }} />}
      <Confirm open={reset} danger title="Reset all demo data?" busy={doReset.isPending} onClose={() => setReset(false)} onConfirm={() => doReset.mutate()} confirmLabel="Reset" body={<>Deletes every tenant&apos;s data in this environment and re-creates the three demo institutions. Only available while demo mode is on. <Banner tone="warn">Everyone signed in will be signed out.</Banner></>} />
    </div>
  );
}

function Onboard({ plans, onClose }: { plans: Plan[]; onClose: () => void }) {
  const y = new Date().getFullYear();
  const [f, setF] = useState({ code: "", name: "", institutionType: "SCHOOL", planCode: plans[0]?.code ?? "", city: "", state: "", adminName: "", adminEmail: "", adminPassword: "", campusName: "Main Campus", yearStart: `${y}-04-01`, yearEnd: `${y + 1}-03-31` });
  const go = useAction(() => api.post("/platform/institutions", f), { success: "Institution onboarded. The administrator must change the password at first sign-in.", onDone: onClose });
  const t = (k: keyof typeof f, l: string, type = "text") => <div className="formfield"><label htmlFor={`o-${k}`}>{l}</label><input id={`o-${k}`} type={type} value={f[k]} onChange={(e) => setF({ ...f, [k]: e.target.value })} /></div>;
  return (
    <Modal open title="Onboard an institution" width={680} onClose={onClose} footer={<button className="btn primary" disabled={!f.code || !f.name || !f.adminEmail || f.adminPassword.length < 12 || go.isPending} onClick={() => go.mutate()}>Create tenant</button>}>
      <div className="formgrid">
        {t("code", "Short code")}{t("name", "Name")}
        <div className="formfield"><label htmlFor="o-t">Type</label><select id="o-t" value={f.institutionType} onChange={(e) => setF({ ...f, institutionType: e.target.value })}>{["SCHOOL", "COLLEGE", "UNIVERSITY", "COACHING", "TRAINING"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="o-p">Plan</label><select id="o-p" value={f.planCode} onChange={(e) => setF({ ...f, planCode: e.target.value })}>{plans.map((p) => <option key={p.code} value={p.code}>{p.name}</option>)}</select></div>
        {t("city", "City")}{t("state", "State")}{t("campusName", "First campus")}{t("yearStart", "Academic year starts", "date")}{t("yearEnd", "Academic year ends", "date")}
        {t("adminName", "Administrator name")}{t("adminEmail", "Administrator email", "email")}{t("adminPassword", "Temporary password (12+ characters)", "password")}
      </div>
    </Modal>
  );
}
