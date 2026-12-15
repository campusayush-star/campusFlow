"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { money, pct } from "@/lib/format";
import { Modal, PageTitle, Panel, Progress, Table } from "@/components/ui";
import type { Masters } from "../page";

type B = { id: string; category: string; categoryId: string; department?: string; budget: number; spent: number; pending: number };

export default function Budgets() {
  const { can } = useAuth();
  const q = useGet<B[]>("/finance/budgets");
  const [adding, setAdding] = useState(false);
  return (
    <div className="page">
      <PageTitle title="Budgets" intro="Annual budgets by expense category for the current academic year. New vouchers show a warning when they would exceed the remaining budget." actions={can("budget.manage") && <button className="btn primary" onClick={() => setAdding(true)}>＋ Set budget</button>} />
      <Panel pad={false}>
        <Table rows={q.data} cols={[
          { key: "category", label: "Category", render: (b) => <><b>{b.category}</b>{b.department && <><br /><small className="muted">{b.department}</small></>}</> },
          { key: "budget", label: "Budget", num: true, render: (b) => money(b.budget) }, { key: "spent", label: "Spent", num: true, render: (b) => money(b.spent) },
          { key: "pending", label: "Awaiting approval", num: true, render: (b) => money(b.pending) },
          { key: "use", label: "Utilisation", render: (b) => { const u = (b.spent / Math.max(1, b.budget)) * 100; return <div style={{ minWidth: 160 }}><small>{pct(Math.round(u * 10) / 10)} used · {money(b.budget - b.spent)} left</small><Progress value={u} tone={u > 100 ? "red" : u > 85 ? "yellow" : "green"} /></div>; } },
        ]} />
      </Panel>
      {adding && <SetBudget onClose={() => { setAdding(false); q.refetch(); }} />}
    </div>
  );
}

function SetBudget({ onClose }: { onClose: () => void }) {
  const m = useGet<Masters>("/finance/masters");
  const [f, setF] = useState({ categoryId: "", departmentId: "", amount: "" });
  const save = useAction(() => api.post("/finance/budgets", { categoryId: f.categoryId, departmentId: f.departmentId || null, amount: Number(f.amount) }), { success: "Budget saved", onDone: onClose });
  return (
    <Modal open title="Set a budget" onClose={onClose} footer={<button className="btn primary" disabled={!f.categoryId || !(Number(f.amount) > 0) || save.isPending} onClick={() => save.mutate()}>Save</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="b1">Category</label><select id="b1" value={f.categoryId} onChange={(e) => setF({ ...f, categoryId: e.target.value })}><option value="">Choose…</option>{m.data?.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="b2">Department</label><select id="b2" value={f.departmentId} onChange={(e) => setF({ ...f, departmentId: e.target.value })}><option value="">Whole institution</option>{m.data?.departments.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="b3">Annual amount (₹)</label><input id="b3" type="number" value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div>
      </div>
    </Modal>
  );
}
