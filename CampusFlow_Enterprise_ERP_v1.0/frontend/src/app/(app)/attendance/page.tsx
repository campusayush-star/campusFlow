"use client";
import Link from "next/link";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { monthStart, pct, today } from "@/lib/format";
import { PageTitle, Panel, Table } from "@/components/ui";
import { barOption, Chart, PALETTE } from "@/components/chart";

type Row = { sectionId: string; section: string; attended: number; absent: number; excused: number; total: number; sessions: number; percentage: number };
type Low = { id: string; name: string; section: string; percentage: number };

export default function AttendanceReports() {
  const [from, setFrom] = useState(monthStart());
  const [to, setTo] = useState(today());
  const [threshold, setThreshold] = useState(75);
  const rows = useGet<Row[]>("/attendance/reports/sections", { from, to });
  const low = useGet<Low[]>("/attendance/reports/low", { threshold });
  return (
    <div className="page">
      <PageTitle title="Attendance registers & reports" intro="Section-wise attendance for any period, and students below your threshold over the academic year." actions={<Link className="btn primary" href="/attendance/mark">Mark attendance</Link>} />
      <div className="toolbar"><div className="filters">
        <label className="small muted" htmlFor="af">From</label><input id="af" type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} />
        <label className="small muted" htmlFor="at">To</label><input id="at" type="date" value={to} min={from} onChange={(e) => setTo(e.target.value)} />
      </div></div>
      {rows.data && rows.data.length > 0 && (
        <Panel title="Attendance by class" meta="% PRESENT OR LATE">
          <Chart label="Attendance by class" option={barOption(rows.data.map((r) => r.section), [{ name: "Attendance", data: rows.data.map((r) => r.percentage), color: PALETTE[0] }], { valueFormatter: (v) => `${v}%` })} />
        </Panel>
      )}
      <div className="grid2" style={{ gridTemplateColumns: "1.3fr 1fr", marginTop: 10 }}>
        <Panel title="Class registers" pad={false}>
          <Table rows={rows.data} rowKey={(r) => r.sectionId} empty="No attendance recorded in this period." cols={[
            { key: "section", label: "Class" }, { key: "sessions", label: "Sessions", num: true }, { key: "attended", label: "Present", num: true },
            { key: "absent", label: "Absent", num: true }, { key: "excused", label: "Excused", num: true },
            { key: "percentage", label: "Rate", num: true, render: (r) => <span className={`pill ${r.percentage < 75 ? "red" : r.percentage < 85 ? "warn" : "green"}`}>{pct(r.percentage)}</span> },
          ]} />
        </Panel>
        <Panel title="Below threshold" meta="ACADEMIC YEAR" actions={<select aria-label="Threshold" value={threshold} onChange={(e) => setThreshold(Number(e.target.value))}>{[65, 75, 85].map((t) => <option key={t} value={t}>Under {t}%</option>)}</select>} pad={false}>
          <Table rows={low.data} empty="No students below this threshold." cols={[
            { key: "name", label: "Student", render: (r) => <Link href={`/students/${r.id}`}><b>{r.name}</b></Link> },
            { key: "section", label: "Class" },
            { key: "percentage", label: "Rate", num: true, render: (r) => <span className="pill red">{pct(r.percentage)}</span> },
          ]} />
        </Panel>
      </div>
    </div>
  );
}
