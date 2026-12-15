"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel } from "@/components/ui";
import { barOption, Chart, PALETTE } from "@/components/chart";

type Enq = { id: string; studentName: string; guardianName?: string; phone: string; email?: string; source: string; stage: string; program?: string; campus?: string; assignedTo?: string; createdAt: string; updatedAt: string };
const STAGES = ["NEW", "CONTACTED", "VISIT_SCHEDULED", "APPLICATION", "ADMITTED", "LOST"];
type Inst = { campuses: { id: string; name: string }[] };
type Acad = { programs: { id: string; name: string }[] };

export default function Admissions() {
  const q = useGet<Enq[]>("/admissions/enquiries");
  const [open, setOpen] = useState(false);
  const move = useAction((v: { id: string; stage: string }) => api.post(`/admissions/enquiries/${v.id}/stage`, { stage: v.stage }), { success: "Stage updated", invalidate: ["/admissions", "/dashboard"] });
  const rows = q.data ?? [];
  return (
    <div className="page">
      <PageTitle title="Admissions pipeline" intro="Enquiries from walk-ins, website, referrals and campaigns, through to admission. Moving to Admitted does not create a student: complete the admission form to enrol." actions={<button className="btn primary" onClick={() => setOpen(true)}>＋ New enquiry</button>} />
      {rows.length > 0 && <Panel title="Funnel"><Chart label="Admissions funnel" height={170} option={barOption(STAGES.map(humanize), [{ name: "Enquiries", data: STAGES.map((s) => rows.filter((r) => r.stage === s).length), color: PALETTE[3] }])} /></Panel>}
      <div className="wf" style={{ gridTemplateColumns: `repeat(${STAGES.length}, minmax(170px,1fr))`, overflowX: "auto" }}>
        {STAGES.map((s) => (
          <Panel key={s} title={humanize(s)} meta={String(rows.filter((r) => r.stage === s).length)}>
            {rows.filter((r) => r.stage === s).map((r) => (
              <div key={r.id} className="notice">
                <b>{r.studentName}</b><p>{r.guardianName} · {r.phone}</p><p>{r.program ?? "—"} · {humanize(r.source)} · {date(r.createdAt, false)}</p>
                <select aria-label={`Move ${r.studentName}`} value={r.stage} disabled={move.isPending} onChange={(e) => move.mutate({ id: r.id, stage: e.target.value })}>{STAGES.map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select>
              </div>
            ))}
          </Panel>
        ))}
      </div>
      {open && <NewEnquiry onClose={() => { setOpen(false); q.refetch(); }} />}
    </div>
  );
}

function NewEnquiry({ onClose }: { onClose: () => void }) {
  const inst = useGet<Inst>("/institution");
  const acad = useGet<Acad>("/academic/structure");
  const [f, setF] = useState({ studentName: "", guardianName: "", phone: "", email: "", programId: "", campusId: "", source: "WALK_IN", notes: "" });
  const go = useAction(() => api.post("/admissions/enquiries", { ...f, email: f.email || null, programId: f.programId || null, campusId: f.campusId || null }), { success: "Enquiry recorded", onDone: onClose });
  const t = (k: keyof typeof f, l: string) => <div className="formfield"><label htmlFor={`a-${k}`}>{l}</label><input id={`a-${k}`} value={f[k]} onChange={(e) => setF({ ...f, [k]: e.target.value })} /></div>;
  return (
    <Modal open title="New admission enquiry" onClose={onClose} footer={<button className="btn primary" disabled={!f.studentName || !/^[0-9+ -]{8,16}$/.test(f.phone) || go.isPending} onClick={() => go.mutate()}>Save enquiry</button>}>
      <div className="formgrid">
        {t("studentName", "Student name *")}{t("guardianName", "Parent / guardian")}{t("phone", "Phone *")}{t("email", "Email")}
        <div className="formfield"><label htmlFor="a-p">Programme</label><select id="a-p" value={f.programId} onChange={(e) => setF({ ...f, programId: e.target.value })}><option value="">Not decided</option>{acad.data?.programs.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="a-c">Campus</label><select id="a-c" value={f.campusId} onChange={(e) => setF({ ...f, campusId: e.target.value })}><option value="">Any</option>{inst.data?.campuses.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="a-s">Source</label><select id="a-s" value={f.source} onChange={(e) => setF({ ...f, source: e.target.value })}>{["WALK_IN", "WEBSITE", "PHONE", "REFERRAL", "CAMPAIGN", "SOCIAL"].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}</select></div>
        <div className="formfield full"><label htmlFor="a-n">Notes</label><textarea id="a-n" rows={2} value={f.notes} onChange={(e) => setF({ ...f, notes: e.target.value })} /></div>
      </div>
      {go.error && <Banner tone="danger">{go.error.message}</Banner>}
    </Modal>
  );
}
