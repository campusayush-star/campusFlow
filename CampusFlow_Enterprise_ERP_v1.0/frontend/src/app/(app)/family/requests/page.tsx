"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize } from "@/lib/format";
import { Banner, Modal, Panel, Pill, Table } from "@/components/ui";
import { ChildBar, useChild } from "@/components/family";

type Case = { id: string; category: string; subject: string; status: string; restricted: boolean; createdAt: string; student?: string; details?: string };
const CATS = ["SERVICE_REQUEST", "ACADEMIC", "FEES", "TRANSPORT", "HOSTEL", "GRIEVANCE", "COUNSELLING", "ANTI_RAGGING"];

export default function Requests() {
  const q = useGet<Case[]>("/operations/cases");
  const { child } = useChild();
  const [open, setOpen] = useState(false);
  return (
    <div className="page">
      <ChildBar title="Requests & support" intro="Ask the office for a certificate, raise a concern, or request counselling. Sensitive requests are seen only by the wellbeing team." />
      <div className="toolbar"><span /><button className="btn primary" onClick={() => setOpen(true)}>＋ Submit a request</button></div>
      <Panel pad={false}><Table rows={q.data} empty="You have not raised any requests." cols={[
        { key: "subject", label: "Request", render: (c) => <><b>{c.subject}</b>{c.restricted && <span className="pill maroon" style={{ marginLeft: 4 }}>Confidential</span>}<br /><small className="muted">{c.details}</small></> },
        { key: "category", label: "Type", render: (c) => humanize(c.category) }, { key: "createdAt", label: "Raised", render: (c) => date(c.createdAt) },
        { key: "status", label: "Status", render: (c) => <Pill status={c.status} /> },
      ]} /></Panel>
      {open && <NewRequest studentId={child?.id} onClose={() => { setOpen(false); q.refetch(); }} />}
    </div>
  );
}

function NewRequest({ studentId, onClose }: { studentId?: string; onClose: () => void }) {
  const [f, setF] = useState({ category: "SERVICE_REQUEST", subject: "", details: "" });
  const go = useAction(() => api.post("/operations/cases", { ...f, studentId: studentId ?? null }), { success: "Request submitted", onDone: onClose });
  const sensitive = ["GRIEVANCE", "COUNSELLING", "ANTI_RAGGING"].includes(f.category);
  return (
    <Modal open title="Submit a request" onClose={onClose} footer={<button className="btn primary" disabled={!f.subject.trim() || !f.details.trim() || go.isPending} onClick={() => go.mutate()}>Submit</button>}>
      <div className="formfield"><label htmlFor="q1">Type</label><select id="q1" value={f.category} onChange={(e) => setF({ ...f, category: e.target.value })}>{CATS.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}</select></div>
      <div className="formfield full"><label htmlFor="q2">Subject</label><input id="q2" value={f.subject} onChange={(e) => setF({ ...f, subject: e.target.value })} /></div>
      <div className="formfield full"><label htmlFor="q3">Details</label><textarea id="q3" rows={4} value={f.details} onChange={(e) => setF({ ...f, details: e.target.value })} /></div>
      {sensitive && <Banner tone="info">This request is confidential. Only the wellbeing team can read it, and every view is logged.</Banner>}
    </Modal>
  );
}
