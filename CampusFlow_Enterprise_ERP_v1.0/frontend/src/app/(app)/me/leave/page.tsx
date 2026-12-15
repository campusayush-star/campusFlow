"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, today } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Q, Table } from "@/components/ui";

type Bal = { leaveTypeId: string; code: string; name: string; paid: boolean; allocated: number; used: number; available: number };
type Req = { id: string; leaveType: string; fromDate: string; toDate: string; days: number; halfDay: boolean; reason: string; status: string; createdAt: string; decisionNote?: string };

export default function MyLeave() {
  const q = useGet<{ balances: Bal[]; requests: Req[] }>("/hr/leave/me");
  const [open, setOpen] = useState(false);
  const cancel = useAction((id: string) => api.post(`/hr/leave/${id}/cancel`), { success: "Request cancelled", invalidate: ["/hr/leave"] });
  return (
    <div className="page">
      <PageTitle title="My leave" intro="Apply for leave and follow your requests. Requests go to your reporting manager, then HR." actions={<button className="btn primary" onClick={() => setOpen(true)}>＋ Apply for leave</button>} />
      <Q q={q}>{(d) => (
        <>
          <div className="pagegrid" style={{ marginBottom: 10 }}>{d.balances.map((b) => <div key={b.leaveTypeId} className="info-card"><small>{b.name}{b.paid ? "" : " (unpaid)"}</small><b>{b.available}</b><p>{b.used} used of {b.allocated}</p></div>)}</div>
          <Panel title="My requests" pad={false}><Table rows={d.requests} empty="No leave requests yet." cols={[
            { key: "leaveType", label: "Leave" }, { key: "fromDate", label: "Dates", render: (r) => `${date(r.fromDate, false)} – ${date(r.toDate)}` }, { key: "days", label: "Days", num: true },
            { key: "reason", label: "Reason" }, { key: "status", label: "Status", render: (r) => <><Pill status={r.status} />{r.decisionNote && <><br /><small className="muted">{r.decisionNote}</small></>}</> },
            { key: "act", label: "", render: (r) => (r.status === "PENDING" ? <button className="btn sm" onClick={() => cancel.mutate(r.id)}>Cancel</button> : null) },
          ]} /></Panel>
          {open && <Apply balances={d.balances} onClose={() => { setOpen(false); q.refetch(); }} />}
        </>
      )}</Q>
    </div>
  );
}

function Apply({ balances, onClose }: { balances: Bal[]; onClose: () => void }) {
  const [f, setF] = useState({ leaveTypeId: balances[0]?.leaveTypeId ?? "", fromDate: today(), toDate: today(), halfDay: false, reason: "" });
  const go = useAction(() => api.post("/hr/leave", f), { success: "Leave request sent", onDone: onClose });
  const bal = balances.find((b) => b.leaveTypeId === f.leaveTypeId);
  return (
    <Modal open title="Apply for leave" onClose={onClose} footer={<button className="btn primary" disabled={!f.reason.trim() || f.toDate < f.fromDate || go.isPending} onClick={() => go.mutate()}>Send request</button>}>
      <div className="formgrid">
        <div className="formfield full"><label htmlFor="l1">Leave type</label><select id="l1" value={f.leaveTypeId} onChange={(e) => setF({ ...f, leaveTypeId: e.target.value })}>{balances.map((b) => <option key={b.leaveTypeId} value={b.leaveTypeId}>{b.name} ({b.available} available)</option>)}</select></div>
        <div className="formfield"><label htmlFor="l2">From</label><input id="l2" type="date" value={f.fromDate} onChange={(e) => setF({ ...f, fromDate: e.target.value, toDate: e.target.value > f.toDate ? e.target.value : f.toDate })} /></div>
        <div className="formfield"><label htmlFor="l3">To</label><input id="l3" type="date" min={f.fromDate} value={f.toDate} onChange={(e) => setF({ ...f, toDate: e.target.value })} /></div>
        <label className="check"><input type="checkbox" checked={f.halfDay} disabled={f.fromDate !== f.toDate} onChange={(e) => setF({ ...f, halfDay: e.target.checked })} /> Half day</label>
        <div className="formfield full"><label htmlFor="l4">Reason</label><textarea id="l4" rows={3} value={f.reason} onChange={(e) => setF({ ...f, reason: e.target.value })} /></div>
      </div>
      {bal && bal.available <= 0 && <Banner tone="warn">You have no {bal.name.toLowerCase()} left. The request may be rejected or treated as loss of pay.</Banner>}
      {go.error && <Banner tone="danger">{go.error.message}</Banner>}
    </Modal>
  );
}
