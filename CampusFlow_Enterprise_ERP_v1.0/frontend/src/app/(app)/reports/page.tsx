"use client";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { useToast } from "@/components/toast";
import { date, money } from "@/lib/format";
import { Empty, PageTitle, Panel, Q } from "@/components/ui";

type Col = { key: string; label: string };
type Def = { id: string; title: string; module: string; exportable: boolean; columns: Col[] };
type Run = { id: string; title: string; columns: Col[]; rows: Record<string, unknown>[] };
type Inst = { campuses: { id: string; name: string }[] };

const fmt = (k: string, v: unknown) => {
  if (v == null || v === "") return "—";
  if (typeof v === "number" && /amount|outstanding|overdue$|paid|billed|gross|net|deduction|fine|collected|spent/i.test(k)) return money(v);
  if (typeof v === "string" && /^\d{4}-\d{2}-\d{2}(T|$)/.test(v)) return date(v);
  return String(v);
};

export default function Reports() {
  const { can } = useAuth();
  const toast = useToast();
  const defs = useGet<Def[]>("/reports");
  const inst = useGet<Inst>("/institution");
  const [sel, setSel] = useState<string>("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [campusId, setCampus] = useState("");
  const params = { from, to, campusId };
  const run = useGet<Run>(sel ? `/reports/${sel}` : null, params);
  const exp = async (format: "csv" | "xlsx") => {
    const q = new URLSearchParams(Object.entries({ format, ...params }).filter(([, v]) => v) as [string, string][]).toString();
    try { await api.download(`/reports/${sel}/export?${q}`, `${sel}.${format}`); toast("Export downloaded. The export has been recorded in the audit log."); } catch (e) { toast((e as Error).message, "error"); }
  };
  const groups = (defs.data ?? []).reduce<Record<string, Def[]>>((m, d) => ((m[d.module] ??= []).push(d), m), {});
  return (
    <div className="page">
      <PageTitle title="Reports" intro="Operational reports over live data, limited to the records your role can see. Exports are logged with your name. For PDF, use Print and choose “Save as PDF”." />
      <div className="grid2" style={{ gridTemplateColumns: "250px 1fr", alignItems: "start" }}>
        <Panel title="Report library">
          <Q q={defs}>{() => <>{Object.entries(groups).map(([m, ds]) => (
            <div key={m} style={{ marginBottom: 8 }}><div className="tiny muted strong">{m.toUpperCase()}</div>
              {ds.map((d) => <button key={d.id} className={`list-row btnlike${sel === d.id ? " active" : ""}`} onClick={() => setSel(d.id)}><span>{d.title}</span><span className="count">›</span></button>)}</div>
          ))}</>}</Q>
        </Panel>
        <div>
          {!sel ? <Empty title="Choose a report">Pick a report from the library to run it.</Empty> : (
            <>
              <div className="toolbar no-print"><div className="filters">
                <label className="small muted" htmlFor="rf">From</label><input id="rf" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
                <label className="small muted" htmlFor="rt">To</label><input id="rt" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
                <select aria-label="Campus" value={campusId} onChange={(e) => setCampus(e.target.value)}><option value="">All campuses</option>{inst.data?.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select>
              </div>
                <div className="btn-row">{can("reports.export") && <><button className="btn" onClick={() => exp("csv")}>CSV</button><button className="btn" onClick={() => exp("xlsx")}>Excel</button></>}<button className="btn" onClick={() => window.print()}>Print / PDF</button></div></div>
              <Q q={run}>{(r) => (
                <Panel title={r.title} meta={`${r.rows.length} ROWS`} pad={false}>
                  <div className="tablebox"><table>
                    <thead><tr>{r.columns.map((c) => <th key={c.key}>{c.label}</th>)}</tr></thead>
                    <tbody>{r.rows.length === 0 ? <tr><td colSpan={r.columns.length}><div className="state">No rows for these filters.</div></td></tr> : r.rows.map((row, i) => <tr key={i}>{r.columns.map((c) => <td key={c.key}>{fmt(c.key, row[c.key])}</td>)}</tr>)}</tbody>
                  </table></div>
                </Panel>
              )}</Q>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
