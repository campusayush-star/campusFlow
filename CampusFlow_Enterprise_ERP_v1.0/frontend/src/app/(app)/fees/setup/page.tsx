"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize, money } from "@/lib/format";
import { Banner, Confirm, Modal, PageTitle, Panel, Pill, Table, Tabs } from "@/components/ui";

type Structure = { id: string; name: string; amount: number; applicability: string; active: boolean; category: string; className?: string; program?: string; academicYear: string; installments: { label: string; dueDate: string; percent: number }[]; students: number };
type Policy = { id: string; name: string; type: string; amount: number; percent: number; graceDays: number; maxAmount: number };
type Config = { structures: Structure[]; categories: { id: string; code: string; name: string }[]; finePolicies: Policy[] };
type Acad = { classGroups: { id: string; name: string }[]; programs: { id: string; name: string }[] };

export default function FeeSetup() {
  const q = useGet<Config>("/fees/configuration");
  const [tab, setTab] = useState("structures");
  const [modal, setModal] = useState<"" | "structure" | "policy" | "allocate" | "fines">("");
  const allocate = useAction(() => api.post<{ linesCreated: number }>("/fees/allocate"), { success: (r) => `${r.linesCreated} new fee lines created`, invalidate: ["/fees"], onDone: () => setModal("") });
  const fines = useAction(() => api.post<{ posted: number }>("/fees/late-fines/run"), { success: (r) => `${r.posted} late fines posted`, invalidate: ["/fees"], onDone: () => setModal("") });
  return (
    <div className="page">
      <PageTitle title="Fee setup" intro="Fee structures with instalments, applicability rules and late-fine policies. Allocation is idempotent: running it again only adds lines that are missing."
        actions={<><button className="btn" onClick={() => setModal("fines")}>Run late fines now</button><button className="btn" onClick={() => setModal("allocate")}>Allocate fees</button><button className="btn" onClick={() => setModal("policy")}>＋ Fine policy</button><button className="btn primary" onClick={() => setModal("structure")}>＋ Fee structure</button></>} />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "structures", label: "Fee structures" }, { key: "policies", label: "Late-fine policies" }, { key: "categories", label: "Categories" }]} />
      {tab === "structures" && <Panel pad={false}><Table rows={q.data?.structures} cols={[
        { key: "name", label: "Structure", render: (s) => <><b>{s.name}</b><br /><small className="muted">{s.category} · {s.academicYear}</small></> },
        { key: "className", label: "Applies to", render: (s) => <>{s.className ?? s.program ?? "All classes"}<br /><small className="muted">{humanize(s.applicability)}</small></> },
        { key: "installments", label: "Instalments", render: (s) => s.installments.map((i) => <div key={i.label} className="tiny">{i.label} · {date(i.dueDate, false)} · {i.percent}%</div>) },
        { key: "students", label: "Students", num: true }, { key: "amount", label: "Amount", num: true, render: (s) => money(s.amount) },
        { key: "active", label: "", render: (s) => <Pill status={s.active ? "ACTIVE" : "INACTIVE"} /> },
      ]} /></Panel>}
      {tab === "policies" && <Panel pad={false}><Table rows={q.data?.finePolicies} cols={[
        { key: "name", label: "Policy", render: (p) => <b>{p.name}</b> }, { key: "type", label: "Type", render: (p) => humanize(p.type) },
        { key: "amount", label: "Rate", render: (p) => p.type === "DAILY" ? `${money(p.amount)} per day` : p.type === "FLAT" ? money(p.amount) : `${p.percent}% per month` },
        { key: "graceDays", label: "Grace days", num: true }, { key: "maxAmount", label: "Cap", num: true, render: (p) => money(p.maxAmount) },
      ]} /></Panel>}
      {tab === "categories" && <Panel pad={false}><Table rows={q.data?.categories} cols={[{ key: "code", label: "Code" }, { key: "name", label: "Category" }]} /></Panel>}
      {modal === "structure" && q.data && <NewStructure cfg={q.data} onClose={() => { setModal(""); q.refetch(); }} />}
      {modal === "policy" && <NewPolicy onClose={() => { setModal(""); q.refetch(); }} />}
      <Confirm open={modal === "allocate"} title="Allocate fees to all enrolled students?" busy={allocate.isPending} onClose={() => setModal("")} onConfirm={() => allocate.mutate()} confirmLabel="Allocate" body="Creates any missing fee lines from active structures. Existing lines and payments are never changed." />
      <Confirm open={modal === "fines"} title="Post late fines for today?" busy={fines.isPending} onClose={() => setModal("")} onConfirm={() => fines.mutate()} confirmLabel="Post fines" body="The scheduler does this automatically every day. Running it now posts today's fines once; repeated runs do not double-charge." />
    </div>
  );
}

function NewStructure({ cfg, onClose }: { cfg: Config; onClose: () => void }) {
  const a = useGet<Acad>("/academic/structure");
  const [f, setF] = useState({ name: "", feeCategoryId: "", classGroupId: "", programId: "", applicability: "ALL", amount: "", finePolicyId: "" });
  const [inst, setInst] = useState([{ label: "Quarter 1", dueDate: "", percent: 100 }]);
  const sum = inst.reduce((s, i) => s + Number(i.percent), 0);
  const save = useAction(() => api.post("/fees/structures", { ...f, amount: Number(f.amount), classGroupId: f.classGroupId || null, programId: f.programId || null, finePolicyId: f.finePolicyId || null, installments: inst }), { success: "Fee structure saved", onDone: onClose });
  return (
    <Modal open title="New fee structure" width={680} onClose={onClose} footer={<button className="btn primary" disabled={!f.name || !f.feeCategoryId || !(Number(f.amount) > 0) || sum !== 100 || inst.some((i) => !i.dueDate) || save.isPending} onClick={() => save.mutate()}>Save structure</button>}>
      <div className="formgrid">
        <div className="formfield full"><label htmlFor="f1">Name</label><input id="f1" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="f2">Category</label><select id="f2" value={f.feeCategoryId} onChange={(e) => setF({ ...f, feeCategoryId: e.target.value })}><option value="">Choose…</option>{cfg.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="f3">Amount (₹, for the year)</label><input id="f3" type="number" value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="f4">Class</label><select id="f4" value={f.classGroupId} onChange={(e) => setF({ ...f, classGroupId: e.target.value })}><option value="">All classes</option>{a.data?.classGroups.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="f5">Programme</label><select id="f5" value={f.programId} onChange={(e) => setF({ ...f, programId: e.target.value })}><option value="">All programmes</option>{a.data?.programs.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="f6">Applies to</label><select id="f6" value={f.applicability} onChange={(e) => setF({ ...f, applicability: e.target.value })}>{["ALL", "HOSTELLER", "DAY_SCHOLAR", "TRANSPORT", "NEW_ADMISSION", "OPTIONAL"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="f7">Late-fine policy</label><select id="f7" value={f.finePolicyId} onChange={(e) => setF({ ...f, finePolicyId: e.target.value })}><option value="">No late fine</option>{cfg.finePolicies.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></div>
      </div>
      <div className="spread" style={{ margin: "10px 0 4px" }}><b className="small">Instalments <span className="muted">({sum}% of 100%)</span></b><button className="btn sm" onClick={() => setInst([...inst, { label: `Instalment ${inst.length + 1}`, dueDate: "", percent: 0 }])}>＋ Instalment</button></div>
      {inst.map((i, n) => (
        <div key={n} className="btn-row" style={{ marginBottom: 4 }}>
          <input aria-label="Label" value={i.label} onChange={(e) => setInst(inst.map((x, j) => (j === n ? { ...x, label: e.target.value } : x)))} />
          <input aria-label="Due date" type="date" value={i.dueDate} onChange={(e) => setInst(inst.map((x, j) => (j === n ? { ...x, dueDate: e.target.value } : x)))} />
          <input aria-label="Percent" type="number" style={{ width: 70 }} value={i.percent} onChange={(e) => setInst(inst.map((x, j) => (j === n ? { ...x, percent: Number(e.target.value) } : x)))} />
          <button className="btn sm" aria-label="Remove" onClick={() => setInst(inst.filter((_, j) => j !== n))}>×</button>
        </div>
      ))}
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}

function NewPolicy({ onClose }: { onClose: () => void }) {
  const [f, setF] = useState({ name: "", type: "DAILY", amount: "10", percent: "0", graceDays: 7, maxAmount: "500" });
  const save = useAction(() => api.post("/fees/fine-policies", { ...f, amount: Number(f.amount), percent: Number(f.percent), maxAmount: Number(f.maxAmount) }), { success: "Fine policy saved", onDone: onClose });
  return (
    <Modal open title="New late-fine policy" onClose={onClose} footer={<button className="btn primary" disabled={!f.name || save.isPending} onClick={() => save.mutate()}>Save policy</button>}>
      <div className="formgrid">
        <div className="formfield full"><label htmlFor="p1">Name</label><input id="p1" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="p2">Type</label><select id="p2" value={f.type} onChange={(e) => setF({ ...f, type: e.target.value })}><option value="DAILY">Per day</option><option value="FLAT">One-time flat</option><option value="PERCENT_MONTHLY">Percent per month</option></select></div>
        {f.type === "PERCENT_MONTHLY" ? <div className="formfield"><label htmlFor="p3">Percent per month</label><input id="p3" type="number" step="0.1" value={f.percent} onChange={(e) => setF({ ...f, percent: e.target.value })} /></div>
          : <div className="formfield"><label htmlFor="p4">Amount (₹)</label><input id="p4" type="number" value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div>}
        <div className="formfield"><label htmlFor="p5">Grace days</label><input id="p5" type="number" value={f.graceDays} onChange={(e) => setF({ ...f, graceDays: Number(e.target.value) })} /></div>
        <div className="formfield"><label htmlFor="p6">Maximum fine (₹)</label><input id="p6" type="number" value={f.maxAmount} onChange={(e) => setF({ ...f, maxAmount: e.target.value })} /></div>
      </div>
    </Modal>
  );
}
