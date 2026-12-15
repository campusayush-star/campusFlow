"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, money, today } from "@/lib/format";
import { Metric, Modal, PageTitle, Panel, Q } from "@/components/ui";

type IE = { income: { head: string; amount: number }[]; expenditure: { head: string; amount: number }[]; totalIncome: number; totalExpenditure: number; surplus: number; from: string; to: string };

export default function Statement() {
  const { can } = useAuth();
  const [from, setFrom] = useState(today().slice(0, 4) + "-04-01");
  const [to, setTo] = useState(today());
  const q = useGet<IE>("/finance/income-expenditure", { from, to });
  const [adding, setAdding] = useState(false);
  return (
    <div className="page">
      <PageTitle title="Income & expenditure" intro="Fee collections and other income against approved and paid expenditure for a period." actions={<>{can("expense.create") && <button className="btn" onClick={() => setAdding(true)}>＋ Other income</button>}<button className="btn" onClick={() => window.print()}>Print</button></>} />
      <div className="toolbar"><div className="filters">
        <input type="date" aria-label="From" value={from} max={to} onChange={(e) => setFrom(e.target.value)} />
        <input type="date" aria-label="To" value={to} min={from} onChange={(e) => setTo(e.target.value)} />
      </div></div>
      <Q q={q}>{(d) => (
        <>
          <div className="metrics" style={{ gridTemplateColumns: "repeat(3,1fr)" }}>
            <Metric label="Income" value={money(d.totalIncome)} icon="↑" tone="green" note={`${date(d.from)} – ${date(d.to)}`} />
            <Metric label="Expenditure" value={money(d.totalExpenditure)} icon="↓" tone="maroon" />
            <Metric label={d.surplus >= 0 ? "Surplus" : "Deficit"} value={money(Math.abs(d.surplus))} icon="=" tone={d.surplus >= 0 ? "blue" : "maroon"} />
          </div>
          <div className="grid2">
            <Panel title="Income">{d.income.map((r) => <div key={r.head} className="list-row"><span>{r.head}</span><b>{money(r.amount)}</b></div>)}<div className="list-row"><b>Total</b><b>{money(d.totalIncome)}</b></div></Panel>
            <Panel title="Expenditure">{d.expenditure.map((r) => <div key={r.head} className="list-row"><span>{r.head}</span><b>{money(r.amount)}</b></div>)}<div className="list-row"><b>Total</b><b>{money(d.totalExpenditure)}</b></div></Panel>
          </div>
        </>
      )}</Q>
      {adding && <Income onClose={() => { setAdding(false); q.refetch(); }} />}
    </div>
  );
}

function Income({ onClose }: { onClose: () => void }) {
  const [f, setF] = useState({ head: "RENT", description: "", amount: "", date: today() });
  const save = useAction(() => api.post("/finance/income", { ...f, amount: Number(f.amount) }), { success: "Income recorded", onDone: onClose });
  return (
    <Modal open title="Record other income" onClose={onClose} footer={<button className="btn primary" disabled={!(Number(f.amount) > 0) || save.isPending} onClick={() => save.mutate()}>Save</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="i1">Head</label><select id="i1" value={f.head} onChange={(e) => setF({ ...f, head: e.target.value })}>{["RENT", "DONATION", "GRANT", "INTEREST", "SCRAP_SALE", "OTHER"].map((x) => <option key={x}>{x}</option>)}</select></div>
        <div className="formfield"><label htmlFor="i2">Amount (₹)</label><input id="i2" type="number" value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="i3">Date</label><input id="i3" type="date" value={f.date} onChange={(e) => setF({ ...f, date: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="i4">Description</label><input id="i4" value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
      </div>
    </Modal>
  );
}
