"use client";
import { use, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, dateTime, humanize } from "@/lib/format";
import { Banner, Confirm, Modal, PageTitle, Panel, Photo, Pill, Q, Tabs } from "@/components/ui";
import { AssignmentsView, AttendanceView, FeesView, ResultsView } from "@/components/student-views";
import { PhotoUpload } from "@/components/photo-upload";

type Guardian = { id: string; fullName: string; relation: string; email?: string; phone?: string; occupation?: string; isPrimary: boolean; emergencyContact: boolean; consentSms: boolean; consentWhatsapp: boolean; hasPortalAccount: boolean };
type Student = {
  id: string; admissionNo: string; studentCode: string; firstName: string; lastName: string; dateOfBirth: string; gender: string; address?: string; city?: string; bloodGroup?: string; house?: string;
  status: string; admissionDate: string; hosteller: boolean; usesTransport: boolean; isSample: boolean; campus: string; photoUrl?: string; email?: string; phone?: string; medicalInfo?: string;
  enrolment: { id: string; rollNo: number; status: string; academicYear: string; className: string; sectionName: string; program: string; classTeacher?: string }[];
  guardians: Guardian[]; documents: { id: string; docType: string; fileName: string; uploadedAt: string; url?: string }[]; lifecycle: { fromStatus: string; toStatus: string; reason: string; changedAt: string; changedBy?: string }[];
};

export default function StudentProfile({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { can } = useAuth();
  const q = useGet<Student>(`/students/${id}`);
  const [tab, setTab] = useState("overview");
  const [photo, setPhoto] = useState(false);
  const [edit, setEdit] = useState(false);
  const [life, setLife] = useState<string | null>(null);
  return (
    <div className="page">
      <Q q={q}>{(s) => {
        const e = s.enrolment.find((x) => x.status === "ACTIVE") ?? s.enrolment[0];
        return (
          <>
            <div className="spread" style={{ alignItems: "center", marginBottom: 12, gap: 14 }}>
              <div className="person" style={{ gap: 14 }}>
                <Photo src={s.photoUrl} name={`${s.firstName} ${s.lastName}`} sample={s.isSample} size={72} />
                <div>
                  <h1 style={{ fontSize: 19, margin: 0 }}>{s.firstName} {s.lastName}</h1>
                  <div className="small muted"><span className="mono">{s.admissionNo}</span> · {e ? `${e.className} ${e.sectionName} · Roll ${e.rollNo}` : "Not enrolled"} · {s.campus}</div>
                  <div className="btn-row" style={{ marginTop: 5 }}><Pill status={s.status} />{s.hosteller && <span className="pill purple">Hostel</span>}{s.usesTransport && <span className="pill sky">Transport</span>}{s.isSample && <span className="pill grey">Sample record</span>}</div>
                </div>
              </div>
              <div className="btn-row no-print">
                {can("student.update") && <button className="btn" onClick={() => setPhoto(true)}>Change photo</button>}
                {can("student.update") && <button className="btn" onClick={() => setEdit(true)}>Edit details</button>}
                {can("student.update") && s.status === "ENROLLED" && <select aria-label="Change status" className="btn" value="" onChange={(ev) => setLife(ev.target.value)}><option value="">Change status…</option>{["WITHDRAWN", "TRANSFERRED", "GRADUATED"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select>}
              </div>
            </div>
            <Tabs value={tab} onChange={setTab} tabs={[
              { key: "overview", label: "Overview" }, { key: "attendance", label: "Attendance", hidden: !can("attendance.read") }, { key: "fees", label: "Fees", hidden: !can("fees.read") && !can("fees.collect") },
              { key: "results", label: "Results", hidden: !can("results.read") && !can("exam.manage") }, { key: "assignments", label: "Assignments" }, { key: "history", label: "History & documents" },
            ]} />
            {tab === "overview" && (
              <div className="grid2">
                <Panel title="Personal details">
                  <dl className="kv">
                    <dt>Date of birth</dt><dd>{date(s.dateOfBirth)}</dd><dt>Gender</dt><dd>{humanize(s.gender)}</dd><dt>Blood group</dt><dd>{s.bloodGroup ?? "—"}</dd>
                    <dt>House</dt><dd>{s.house ?? "—"}</dd><dt>Address</dt><dd>{[s.address, s.city].filter(Boolean).join(", ") || "—"}</dd><dt>Admitted</dt><dd>{date(s.admissionDate)}</dd>
                    <dt>Student code</dt><dd className="mono">{s.studentCode}</dd>
                  </dl>
                </Panel>
                <Panel title="Enrolment" meta="ACADEMIC HISTORY">
                  {s.enrolment.map((x) => <div key={x.id} className="list-row"><span><b>{x.className} {x.sectionName}</b> <small className="muted">· {x.academicYear} · {x.program}</small><br /><small className="muted">Class teacher: {x.classTeacher ?? "—"}</small></span><Pill status={x.status} /></div>)}
                </Panel>
                <Panel title="Parents & guardians" meta="CONTACT & CONSENT">
                  {s.guardians.map((g) => (
                    <div key={g.id} className="list-row" style={{ alignItems: "flex-start" }}>
                      <span><b>{g.fullName}</b> <small className="muted">· {humanize(g.relation)}{g.isPrimary ? " · primary" : ""}</small><br /><small className="muted">{g.phone ?? "—"} · {g.email ?? "no email"}</small></span>
                      <span className="btn-row">{g.consentSms && <span className="pill green">SMS</span>}{g.consentWhatsapp && <span className="pill green">WhatsApp</span>}{g.hasPortalAccount && <span className="pill blue">Portal</span>}</span>
                    </div>
                  ))}
                  <p className="tiny muted">Messages are sent only on channels a guardian has consented to.</p>
                </Panel>
                <Panel title="Medical & support notes" meta="RESTRICTED">
                  <p className="small">{s.medicalInfo || "No medical notes recorded."}</p>
                </Panel>
              </div>
            )}
            {tab === "attendance" && <AttendanceView studentId={id} />}
            {tab === "fees" && <FeesView studentId={id} />}
            {tab === "results" && <ResultsView studentId={id} />}
            {tab === "assignments" && <AssignmentsView studentId={id} />}
            {tab === "history" && <History s={s} />}
            {photo && <PhotoUpload studentId={id} onClose={() => { setPhoto(false); q.refetch(); }} />}
            {edit && <EditStudent s={s} onClose={() => { setEdit(false); q.refetch(); }} />}
            {life && <Lifecycle id={id} to={life} onClose={() => { setLife(null); q.refetch(); }} />}
          </>
        );
      }}</Q>
    </div>
  );
}

function History({ s }: { s: Student }) {
  const photos = useGet<{ replacedAt: string; url?: string }[]>(`/students/${s.id}/photo-history`);
  return (
    <div className="grid2">
      <Panel title="Status changes" meta="AUDITED">
        {s.lifecycle.length === 0 && <p className="small muted">No status changes since admission.</p>}
        {s.lifecycle.map((l, i) => <div key={i} className="list-row"><span><Pill status={l.fromStatus} /> → <Pill status={l.toStatus} /><br /><small className="muted">{l.reason}</small></span><small>{dateTime(l.changedAt)}</small></div>)}
      </Panel>
      <Panel title="Photo history" meta="PREVIOUS PHOTOS ARE KEPT">
        <div className="btn-row">{photos.data?.map((p, i) => <span key={i} className="stack" style={{ alignItems: "center" }}><Photo src={p.url} name="Previous photo" size={48} /><small className="tiny muted">{date(p.replacedAt)}</small></span>)}</div>
        {photos.data?.length === 0 && <p className="small muted">No earlier photos.</p>}
      </Panel>
      <Panel title="Documents">
        {s.documents.length === 0 && <p className="small muted">No documents uploaded.</p>}
        {s.documents.map((d) => <div key={d.id} className="list-row"><span><b>{humanize(d.docType)}</b> <small className="muted">{d.fileName}</small></span>{d.url ? <a className="btn sm" href={d.url} target="_blank" rel="noreferrer">Open</a> : <small>{date(d.uploadedAt)}</small>}</div>)}
      </Panel>
    </div>
  );
}

function EditStudent({ s, onClose }: { s: Student; onClose: () => void }) {
  const [f, setF] = useState({ firstName: s.firstName, lastName: s.lastName, email: s.email ?? "", phone: s.phone ?? "", address: s.address ?? "", city: s.city ?? "", bloodGroup: s.bloodGroup ?? "", house: s.house ?? "", hosteller: s.hosteller, usesTransport: s.usesTransport, medicalInfo: s.medicalInfo ?? "" });
  const save = useAction(() => api.put(`/students/${s.id}`, f), { success: "Student details updated", onDone: onClose });
  const text = (k: keyof typeof f, label: string) => <div className="formfield"><label htmlFor={`e-${k}`}>{label}</label><input id={`e-${k}`} value={String(f[k])} onChange={(e) => setF({ ...f, [k]: e.target.value })} /></div>;
  return (
    <Modal open title="Edit student details" onClose={onClose} width={640} footer={<button className="btn primary" disabled={save.isPending || !f.firstName.trim() || !f.lastName.trim()} onClick={() => save.mutate()}>Save changes</button>}>
      <div className="formgrid">
        {text("firstName", "First name")}{text("lastName", "Last name")}{text("email", "Email")}{text("phone", "Phone")}{text("address", "Address")}{text("city", "City")}{text("bloodGroup", "Blood group")}{text("house", "House")}
        <label className="check"><input type="checkbox" checked={f.hosteller} onChange={(e) => setF({ ...f, hosteller: e.target.checked })} /> Hostel resident</label>
        <label className="check"><input type="checkbox" checked={f.usesTransport} onChange={(e) => setF({ ...f, usesTransport: e.target.checked })} /> Uses school transport</label>
        <div className="formfield full"><label htmlFor="e-med">Medical notes</label><textarea id="e-med" rows={3} value={f.medicalInfo} onChange={(e) => setF({ ...f, medicalInfo: e.target.value })} /></div>
      </div>
      <p className="tiny muted">Every change is written to the audit trail with before and after values.</p>
    </Modal>
  );
}

function Lifecycle({ id, to, onClose }: { id: string; to: string; onClose: () => void }) {
  const [reason, setReason] = useState("");
  const go = useAction(() => api.post(`/students/${id}/lifecycle`, { status: to, reason }), { success: "Status changed", onDone: onClose });
  return (
    <Confirm open title={`Mark student as ${humanize(to).toLowerCase()}?`} confirmLabel="Change status" danger busy={go.isPending} onClose={onClose} onConfirm={() => reason.trim() && go.mutate()}
      body={<>
        <Banner tone="warn">This ends the active enrolment. Fee history and records are kept.</Banner>
        <div className="formfield full"><label htmlFor="lc-reason">Reason (required)</label><textarea id="lc-reason" rows={3} value={reason} onChange={(e) => setReason(e.target.value)} /></div>
      </>} />
  );
}
