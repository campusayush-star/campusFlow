"use client";
import { useRouter } from "next/navigation";
import { useGet } from "@/lib/query";
import { pct } from "@/lib/format";
import { Banner, PageTitle, Panel, Pill, Table } from "@/components/ui";

type Warn = { id: string; name: string; admissionNo: string; attendance?: number; lastResult?: string; percentage?: number; reasons: string[]; advisory: boolean };

export default function EarlyWarnings() {
  const router = useRouter();
  const q = useGet<Warn[]>("/ai/early-warnings");
  return (
    <div className="page">
      <PageTitle title="Early warnings" intro="Students who may need support, flagged by transparent rules over attendance, results and dues. This list is advisory: it never changes a record or triggers action by itself." />
      <Banner tone="info">Indicators are rule-based and computed inside CampusFlow. No student data is sent to an external AI provider. Use them to start a conversation, not to reach a conclusion.</Banner>
      <Panel pad={false}>
        <Table rows={q.data} onRow={(w) => router.push(`/students/${w.id}`)} empty="No students currently meet the warning rules." cols={[
          { key: "name", label: "Student", render: (w) => <><b>{w.name}</b><br /><small className="muted mono">{w.admissionNo}</small></> },
          { key: "attendance", label: "Attendance (60 days)", num: true, render: (w) => w.attendance != null ? <span className={`pill ${w.attendance < 75 ? "red" : "green"}`}>{pct(w.attendance)}</span> : "—" },
          { key: "percentage", label: "Last result", num: true, render: (w) => w.percentage != null ? pct(w.percentage) : "—" },
          { key: "lastResult", label: "Outcome", render: (w) => w.lastResult ? <Pill status={w.lastResult} /> : "—" },
          { key: "reasons", label: "Why flagged", render: (w) => <ul style={{ margin: 0, paddingLeft: 14 }}>{w.reasons.map((r) => <li key={r} className="small">{r}</li>)}</ul> },
        ]} />
      </Panel>
    </div>
  );
}
