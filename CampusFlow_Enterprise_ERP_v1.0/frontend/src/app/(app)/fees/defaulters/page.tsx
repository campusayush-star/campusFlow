"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { useAuth } from "@/lib/auth";
import { api } from "@/lib/api";
import { useToast } from "@/components/toast";
import { date, money } from "@/lib/format";
import { PageTitle, Panel, Table } from "@/components/ui";

type D = { id: string; name: string; admissionNo: string; className: string; outstanding: number; oldestDue: string; daysOverdue: number; guardianPhone?: string };

export default function Defaulters() {
  const router = useRouter();
  const { can } = useAuth();
  const toast = useToast();
  const [min, setMin] = useState(1);
  const q = useGet<D[]>("/fees/defaulters", { minDaysOverdue: min });
  const total = (q.data ?? []).reduce((s, d) => s + d.outstanding, 0);
  const exportCsv = async () => { try { await api.download("/reports/fee-defaulters/export?format=csv", "fee-defaulters.csv"); } catch (e) { toast((e as Error).message, "error"); } };
  return (
    <div className="page">
      <PageTitle title="Fee defaulters" intro="Students with dues past their due date. Reminders go out only through the fee-overdue workflow, and only if your institution has enabled it."
        actions={can("reports.export") && <button className="btn" onClick={exportCsv}>Export CSV</button>} />
      <div className="toolbar"><div className="filters">
        <label className="small muted" htmlFor="md">Overdue by at least</label>
        <select id="md" value={min} onChange={(e) => setMin(Number(e.target.value))}>{[1, 7, 15, 30, 60].map((d) => <option key={d} value={d}>{d} days</option>)}</select>
      </div><small className="muted">{q.data?.length ?? 0} students · {money(total)}</small></div>
      <Panel pad={false}>
        <Table rows={q.data} onRow={(d) => router.push(`/students/${d.id}`)} empty="No defaulters for this filter." cols={[
          { key: "name", label: "Student", render: (d) => <><b>{d.name}</b><br /><small className="muted mono">{d.admissionNo}</small></> }, { key: "className", label: "Class" },
          { key: "oldestDue", label: "Oldest due", render: (d) => date(d.oldestDue) },
          { key: "daysOverdue", label: "Days overdue", num: true, render: (d) => <span className={`pill ${d.daysOverdue > 30 ? "red" : "warn"}`}>{d.daysOverdue}</span> },
          { key: "guardianPhone", label: "Guardian", render: (d) => d.guardianPhone ?? "—" },
          { key: "outstanding", label: "Outstanding", num: true, render: (d) => <b>{money(d.outstanding)}</b> },
        ]} />
      </Panel>
    </div>
  );
}
