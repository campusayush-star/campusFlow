"use client";
import { use, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { Banner, Confirm, Modal, PageTitle, Panel, Pill, Q, Table } from "@/components/ui";

type Sub = { studentId: string; student: string; rollNo: number; id?: string; submittedAt?: string; textAnswer?: string; late?: boolean; status: string; marks?: number; feedback?: string; fileUrl?: string; fileName?: string };
type Detail = { id: string; title: string; instructions: string; maxMarks: number; dueAt: string; allowLate: boolean; rubric: { criterion: string; weight: number }[]; status: string; resultsPublished: boolean; subject: string; section: string; submissions: Sub[] };

export default function AssignmentDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const q = useGet<Detail>(`/learning/assignments/${id}`);
  const [ev, setEv] = useState<Sub | null>(null);
  const [pub, setPub] = useState(false);
  const publish = useAction(() => api.post(`/learning/assignments/${id}/publish`), { success: "Results published to students and parents", onDone: () => { setPub(false); q.refetch(); } });
  return (
    <div className="page">
      <Q q={q}>{(a) => {
        const pending = a.submissions.filter((s) => s.status === "SUBMITTED" || s.status === "UNDER_REVIEW").length;
        return (
          <>
            <PageTitle title={a.title} intro={`${a.section} · ${a.subject} · due ${dateTime(a.dueAt)} · out of ${a.maxMarks}`}
              actions={!a.resultsPublished && <button className="btn primary" onClick={() => setPub(true)}>Publish results</button>} />
            <div className="grid2" style={{ gridTemplateColumns: "1fr 260px", alignItems: "start" }}>
              <Panel title="Submissions" meta={`${pending} WAITING FOR EVALUATION`} pad={false}>
                <Table rows={a.submissions} rowKey={(s) => s.studentId} cols={[
                  { key: "rollNo", label: "Roll", num: true }, { key: "student", label: "Student", render: (s) => <b>{s.student}</b> },
                  { key: "submittedAt", label: "Submitted", render: (s) => s.submittedAt ? <>{dateTime(s.submittedAt)}{s.late && <span className="pill warn">Late</span>}</> : "—" },
                  { key: "status", label: "Status", render: (s) => <Pill status={s.status} /> },
                  { key: "marks", label: "Marks", num: true, render: (s) => (s.marks != null ? `${s.marks} / ${a.maxMarks}` : "—") },
                  { key: "act", label: "", render: (s) => s.id ? <button className="btn sm" onClick={() => setEv(s)}>{s.status === "EVALUATED" ? "Review" : "Evaluate"}</button> : null },
                ]} />
              </Panel>
              <Panel title="Brief">
                <p className="small">{a.instructions}</p>
                <div className="small strong">Rubric</div>
                {a.rubric?.map((r) => <div key={r.criterion} className="list-row"><span>{r.criterion}</span><b>{r.weight}%</b></div>)}
                <p className="tiny muted">{a.allowLate ? "Late submissions accepted and flagged." : "Late submissions not accepted."}</p>
              </Panel>
            </div>
            {ev && <Evaluate s={ev} max={a.maxMarks} onClose={() => { setEv(null); q.refetch(); }} />}
            <Confirm open={pub} title="Publish results?" busy={publish.isPending} onClose={() => setPub(false)} onConfirm={() => publish.mutate()} confirmLabel="Publish"
              body={<>Students and parents will see marks and feedback for evaluated submissions. {pending > 0 && <Banner tone="warn">{pending} submissions are not evaluated yet.</Banner>}</>} />
          </>
        );
      }}</Q>
    </div>
  );
}

function Evaluate({ s, max, onClose }: { s: Sub; max: number; onClose: () => void }) {
  const [marks, setMarks] = useState<string>(s.marks != null ? String(s.marks) : "");
  const [feedback, setFeedback] = useState(s.feedback ?? "");
  const go = useAction((resub: boolean) => api.post(`/learning/submissions/${s.id}/evaluate`, { marks: resub ? null : Number(marks), feedback, requestResubmission: resub }), { success: "Evaluation saved", onDone: onClose });
  const bad = marks === "" || Number(marks) < 0 || Number(marks) > max;
  return (
    <Modal open title={`Evaluate: ${s.student}`} onClose={onClose} footer={<>
      <button className="btn" disabled={!feedback.trim() || go.isPending} onClick={() => go.mutate(true)}>Request resubmission</button>
      <button className="btn primary" disabled={bad || go.isPending} onClick={() => go.mutate(false)}>Save marks</button></>}>
      <div className="notice"><b>Answer</b><p>{s.textAnswer || "No text answer."}</p>{s.fileUrl && <a className="btn sm" href={s.fileUrl} target="_blank" rel="noreferrer">Open {s.fileName ?? "attachment"}</a>}</div>
      <div className="formgrid" style={{ marginTop: 8 }}>
        <div className="formfield"><label htmlFor="mk">Marks (out of {max})</label><input id="mk" type="number" min={0} max={max} step="0.5" value={marks} onChange={(e) => setMarks(e.target.value)} /></div>
        <div className="formfield full"><label htmlFor="fb">Feedback</label><textarea id="fb" rows={3} value={feedback} onChange={(e) => setFeedback(e.target.value)} /></div>
      </div>
    </Modal>
  );
}
