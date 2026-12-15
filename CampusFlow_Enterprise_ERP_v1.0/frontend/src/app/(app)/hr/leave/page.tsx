"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize, today } from "@/lib/format";
import { Modal, PageTitle, Panel, Pill, Table, Tabs } from "@/components/ui";

type L = { id: string; employee: string; code: string; department?: string; leaveType: string; fromDate: string; toDate: string; days: number; halfDay: boolean; reason: string; status: string; createdAt: string; decidedBy?: string; decisionNote?: string };
type Cal = { employee: string; leaveType: string; fromDate: string; toDate: string; status: string };

export default function LeaveApprovals() {
  const [tab, setTab] = useState("approvals");
  const [status, setStatus] = useState("");
  const approvals = useGet<L[]>("/hr/leave/approvals");
  const all = useGet<L[]>(tab === "all" ? "/hr/leave/all" : null, { status });
  const from = today();
  const to = new Date(Date.now() + 30 * 864e5).toISOString().slice(0, 10);
  const cal = useGet<Cal[]>(tab === "calendar" ? "/hr/leave/calendar" : null, { from, to });
  const [dec, setDec] = useState<L | null>(null);
  const cols = [
    { key: "employee", label: "Employee", render: (l: L) => <><b>{l.employee}</b><br /><small className="muted">{l.code} · {l.department}</small></> },
    { key: "leaveType", label: "Leave", render: (l: L) => <>{l.leaveType}<br /><small className="muted">{l.days} day{l.days === 1 ? "" : "s"}{l.halfDay ? " · half day" : ""}</small></> },
    { key: "fromDate", label: "Dates", render: (l: L) => l.fromDate === l.toDate ? date(l.fromDate) : `${date(l.fromDate, false)} – ${date(l.toDate)}` },
    { key: "reason", label: "Reason" }, { key: "status", label: "Status", render: (l: L) => <Pill status={l.status} /> },
  ];
  return (
    <div className="page">
      <PageTitle title="Leave" intro="Requests route to the reporting manager, then HR. Balances are checked when a request is made and again when it is approved." />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "approvals", label: `Waiting for me (${approvals.data?.length ?? 0})` }, { key: "all", label: "All requests" }, { key: "calendar", label: "Next 30 days" }]} />
      {tab === "approvals" && <Panel pad={false}><Table rows={approvals.data} empty="No leave requests are waiting for you." cols={[...cols, { key: "act", label: "", render: (l: L) => <button className="btn sm primary" onClick={() => setDec(l)}>Review</button> }]} /></Panel>}
      {tab === "all" && <>
        <div className="toolbar"><select aria-label="Status" value={status} onChange={(e) => setStatus(e.target.value)}>{["", "PENDING", "APPROVED", "REJECTED", "CANCELLED"].map((s) => <option key={s} value={s}>{s ? humanize(s) : "All"}</option>)}</select></div>
        <Panel pad={false}><Table rows={all.data} cols={cols} /></Panel></>}
      {tab === "calendar" && <Panel pad={false}><Table rows={cal.data as unknown as Record<string, unknown>[] | undefined} rowKey={(_, i) => String(i)} empty="Nobody is on leave in the next 30 days." cols={[
        { key: "employee", label: "Employee" }, { key: "leaveType", label: "Leave" }, { key: "fromDate", label: "From", render: (c) => date(c.fromDate) }, { key: "toDate", label: "To", render: (c) => date(c.toDate) },
        { key: "status", label: "", render: (c) => <Pill status={String(c.status)} /> }]} /></Panel>}
      {dec && <Decide l={dec} onClose={() => { setDec(null); approvals.refetch(); }} />}
    </div>
  );
}

function Decide({ l, onClose }: { l: L; onClose: () => void }) {
  const [note, setNote] = useState("");
  const go = useAction((approve: boolean) => api.post(`/hr/leave/${l.id}/decision`, { approve, note }), { success: "Decision recorded and the employee notified", invalidate: ["/hr/leave", "/dashboard"], onDone: onClose });
  return (
    <Modal open title={`Leave request: ${l.employee}`} onClose={onClose} footer={<><button className="btn danger" disabled={!note.trim() || go.isPending} onClick={() => go.mutate(false)}>Reject</button><button className="btn primary" disabled={go.isPending} onClick={() => go.mutate(true)}>Approve</button></>}>
      <dl className="kv"><dt>Type</dt><dd>{l.leaveType}</dd><dt>Dates</dt><dd>{date(l.fromDate)} – {date(l.toDate)} ({l.days} days)</dd><dt>Reason</dt><dd>{l.reason}</dd><dt>Applied</dt><dd>{date(l.createdAt)}</dd></dl>
      <div className="formfield full"><label htmlFor="ln">Note (required to reject)</label><textarea id="ln" rows={2} value={note} onChange={(e) => setNote(e.target.value)} /></div>
    </Modal>
  );
}
