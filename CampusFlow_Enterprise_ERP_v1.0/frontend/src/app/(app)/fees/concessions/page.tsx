"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, humanize } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Table } from "@/components/ui";
import { StudentLookup } from "@/components/student-lookup";
import type { StudentRow } from "../../students/page";

type C = { id: string; student: string; type: string; percent: number; reason: string; status: string; requestedBy: string; approvedBy?: string; createdAt: string };
type Config = { categories: { id: string; name: string }[] };

export default function Concessions() {
  const { me, can } = useAuth();
  const q = useGet<C[]>("/fees/concessions");
  const [adding, setAdding] = useState(false);
  const decide = useAction((v: { id: string; approve: boolean }) => api.post(`/fees/concessions/${v.id}/decision`, { approve: v.approve }), { success: "Decision recorded", invalidate: ["/fees"] });
  return (
    <div className="page">
      <PageTitle title="Concessions & scholarships" intro="Concessions need a second person to approve them: the requester can never approve their own request. Approved concessions reduce future fee lines."
        actions={can("fees.collect") && <button className="btn primary" onClick={() => setAdding(true)}>＋ Request concession</button>} />
      <Panel pad={false}>
        <Table rows={q.data} cols={[
          { key: "student", label: "Student", render: (c) => <b>{c.student}</b> }, { key: "type", label: "Type", render: (c) => humanize(c.type) },
          { key: "percent", label: "Concession", num: true, render: (c) => `${c.percent}%` }, { key: "reason", label: "Reason" },
          { key: "requestedBy", label: "Requested by", render: (c) => <>{c.requestedBy}<br /><small className="muted">{date(c.createdAt)}</small></> },
          { key: "status", label: "Status", render: (c) => <><Pill status={c.status} />{c.approvedBy && <><br /><small className="muted">by {c.approvedBy}</small></>}</> },
          { key: "act", label: "", render: (c) => c.status === "PENDING" && can("fees.waive") ? (c.requestedBy === me?.fullName ? <small className="muted">Needs another approver</small> :
            <span className="btn-row"><button className="btn sm green" onClick={() => decide.mutate({ id: c.id, approve: true })}>Approve</button><button className="btn sm danger" onClick={() => decide.mutate({ id: c.id, approve: false })}>Reject</button></span>) : null },
        ]} />
      </Panel>
      {adding && <Request onClose={() => { setAdding(false); q.refetch(); }} />}
    </div>
  );
}

function Request({ onClose }: { onClose: () => void }) {
  const cfg = useGet<Config>("/fees/configuration");
  const [st, setSt] = useState<StudentRow | null>(null);
  const [f, setF] = useState({ type: "SCHOLARSHIP", percent: "10", feeCategoryId: "", reason: "" });
  const save = useAction(() => api.post("/fees/concessions", { studentId: st!.id, ...f, feeCategoryId: f.feeCategoryId || null }), { success: "Concession requested for approval", onDone: onClose });
  const pctN = Number(f.percent);
  return (
    <Modal open title="Request a concession" onClose={onClose} footer={<button className="btn primary" disabled={!st || !(pctN > 0 && pctN <= 100) || !f.reason.trim() || save.isPending} onClick={() => save.mutate()}>Send for approval</button>}>
      {!st ? <StudentLookup onPick={setSt} label="Student" /> : <div className="list-row"><b>{st.firstName} {st.lastName}</b><button className="btn sm" onClick={() => setSt(null)}>Change</button></div>}
      <div className="formgrid" style={{ marginTop: 8 }}>
        <div className="formfield"><label htmlFor="k1">Type</label><select id="k1" value={f.type} onChange={(e) => setF({ ...f, type: e.target.value })}>{["SCHOLARSHIP", "SIBLING", "STAFF_WARD", "FINANCIAL_AID", "CONCESSION"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="k2">Percent</label><input id="k2" type="number" min={1} max={100} value={f.percent} onChange={(e) => setF({ ...f, percent: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="k3">Applies to</label><select id="k3" value={f.feeCategoryId} onChange={(e) => setF({ ...f, feeCategoryId: e.target.value })}><option value="">All fee categories</option>{cfg.data?.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield full"><label htmlFor="k4">Reason</label><textarea id="k4" rows={3} value={f.reason} onChange={(e) => setF({ ...f, reason: e.target.value })} /></div>
      </div>
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}
