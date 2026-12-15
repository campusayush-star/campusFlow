"use client";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { date, humanize, money, monthStart, today } from "@/lib/format";
import { Banner, PageTitle, Panel, Q, Table } from "@/components/ui";

type Row = { date: string; kind: string; reference: string; particulars: string; mode: string; inflow: number; outflow: number; balance: number };
type CB = { rows: Row[]; closingBalance: number; note?: string };

export default function Cashbook() {
  const [from, setFrom] = useState(monthStart());
  const [to, setTo] = useState(today());
  const [mode, setMode] = useState("");
  const q = useGet<CB>("/finance/cashbook", { from, to, mode });
  return (
    <div className="page">
      <PageTitle title="Cash book" intro="Verified fee receipts, other income and paid vouchers in date order with a running balance." actions={<button className="btn" onClick={() => window.print()}>Print</button>} />
      <div className="toolbar"><div className="filters">
        <input type="date" aria-label="From" value={from} max={to} onChange={(e) => setFrom(e.target.value)} />
        <input type="date" aria-label="To" value={to} min={from} onChange={(e) => setTo(e.target.value)} />
        <select aria-label="Mode" value={mode} onChange={(e) => setMode(e.target.value)}>{["", "CASH", "BANK_TRANSFER", "UPI", "CHEQUE", "CARD_POS"].map((m) => <option key={m} value={m}>{m ? humanize(m) : "All modes"}</option>)}</select>
      </div></div>
      <Q q={q}>{(d) => (
        <>
          {d.note && <Banner tone="info">{d.note}</Banner>}
          <Panel pad={false} title="Entries" meta={`CLOSING ${money(d.closingBalance)}`}>
            <Table rows={d.rows} rowKey={(r, i) => `${r.reference}-${i}`} empty="No entries in this period." cols={[
              { key: "date", label: "Date", render: (r) => date(r.date) }, { key: "reference", label: "Reference", render: (r) => <span className="mono">{r.reference}</span> },
              { key: "particulars", label: "Particulars", render: (r) => <>{r.particulars}<br /><small className="muted">{humanize(r.kind)} · {humanize(r.mode)}</small></> },
              { key: "inflow", label: "Receipts", num: true, render: (r) => (r.inflow ? money(r.inflow) : "") }, { key: "outflow", label: "Payments", num: true, render: (r) => (r.outflow ? money(r.outflow) : "") },
              { key: "balance", label: "Balance", num: true, render: (r) => <b>{money(r.balance)}</b> },
            ]} />
          </Panel>
        </>
      )}</Q>
    </div>
  );
}
