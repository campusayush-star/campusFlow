"use client";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { dateTime, humanize } from "@/lib/format";
import { Modal, PageTitle, Panel, Table } from "@/components/ui";

type Entry = { id: number; actorEmail?: string; action: string; entityType?: string; entityId?: string; before?: unknown; after?: unknown; ip?: string; createdAt: string };

export default function Audit() {
  const [entityType, setType] = useState("");
  const [limit, setLimit] = useState(200);
  const q = useGet<Entry[]>("/audit", { entityType, limit });
  const [sel, setSel] = useState<Entry | null>(null);
  const types = [...new Set((q.data ?? []).map((e) => e.entityType).filter(Boolean))] as string[];
  return (
    <div className="page">
      <PageTitle title="Audit trail" intro="Append-only record of sign-ins, data changes, approvals, exports and sensitive reads. Entries cannot be edited or deleted from the application." />
      <div className="toolbar"><div className="filters">
        <select aria-label="Record type" value={entityType} onChange={(e) => setType(e.target.value)}><option value="">All record types</option>{types.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}</select>
        <select aria-label="Rows" value={limit} onChange={(e) => setLimit(Number(e.target.value))}>{[100, 200, 500].map((n) => <option key={n} value={n}>Last {n}</option>)}</select>
      </div></div>
      <Panel pad={false}><Table rows={q.data} onRow={setSel} rowKey={(e) => String(e.id)} cols={[
        { key: "createdAt", label: "When", render: (e) => dateTime(e.createdAt) }, { key: "actorEmail", label: "Who", render: (e) => e.actorEmail ?? "System" },
        { key: "action", label: "Action", render: (e) => <span className="mono small">{e.action}</span> },
        { key: "entityType", label: "Record", render: (e) => <>{humanize(e.entityType)}<br /><small className="muted mono">{e.entityId?.slice(0, 18)}</small></> },
        { key: "ip", label: "IP", render: (e) => <span className="mono tiny">{e.ip ?? "—"}</span> },
      ]} /></Panel>
      {sel && (
        <Modal open title={sel.action} width={640} onClose={() => setSel(null)}>
          <dl className="kv"><dt>When</dt><dd>{dateTime(sel.createdAt)}</dd><dt>Who</dt><dd>{sel.actorEmail ?? "System"}</dd><dt>Record</dt><dd>{humanize(sel.entityType)} <span className="mono tiny">{sel.entityId}</span></dd></dl>
          <div className="grid2"><div><b className="small">Before</b><pre className="mono tiny" style={{ whiteSpace: "pre-wrap" }}>{sel.before ? JSON.stringify(sel.before, null, 2) : "—"}</pre></div><div><b className="small">After</b><pre className="mono tiny" style={{ whiteSpace: "pre-wrap" }}>{sel.after ? JSON.stringify(sel.after, null, 2) : "—"}</pre></div></div>
        </Modal>
      )}
    </div>
  );
}
