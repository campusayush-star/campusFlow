"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, humanize } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Progress, Table } from "@/components/ui";

type Exam = { id: string; name: string; type: string; status: string; startDate: string; endDate: string; className: string; gradingScheme: string; papers: number; marksEntered: number; marksSubmitted: number };
type Structure = { classGroups: { id: string; name: string }[]; subjects: { id: string; name: string }[] };

export default function Exams() {
  const { can } = useAuth();
  const router = useRouter();
  const list = useGet<Exam[]>("/exams");
  const [creating, setCreating] = useState(false);
  return (
    <div className="page">
      <PageTitle title="Examinations" intro="Schedule examinations, follow marks entry, approve, and publish results. Results are visible to students and parents only after publication."
        actions={can("exam.manage") && <button className="btn primary" onClick={() => setCreating(true)}>＋ Schedule examination</button>} />
      <Panel pad={false}>
        <Table rows={list.data} onRow={(e) => router.push(`/exams/${e.id}`)} empty="No examinations scheduled." cols={[
          { key: "name", label: "Examination", render: (e) => <><b>{e.name}</b><br /><small className="muted">{e.className} · {humanize(e.type)}</small></> },
          { key: "startDate", label: "Dates", render: (e) => `${date(e.startDate, false)} – ${date(e.endDate)}` },
          { key: "papers", label: "Papers", num: true },
          { key: "marksSubmitted", label: "Marks submitted", render: (e) => e.marksEntered ? <div style={{ minWidth: 110 }}><small>{e.marksSubmitted} of {e.marksEntered} entered</small><Progress value={(e.marksSubmitted / Math.max(1, e.marksEntered)) * 100} /></div> : <span className="muted">—</span> },
          { key: "gradingScheme", label: "Grading" },
          { key: "status", label: "Status", render: (e) => <Pill status={e.status} /> },
        ]} />
      </Panel>
      {creating && <NewExam onClose={() => { setCreating(false); list.refetch(); }} />}
    </div>
  );
}

type PaperDraft = { subjectId: string; examDate: string; startTime: string; durationMinutes: number; maxMarks: number; passMarks: number; component: string; room: string };

function NewExam({ onClose }: { onClose: () => void }) {
  const s = useGet<Structure>("/academic/structure");
  const schemes = useGet<{ id: string; name: string }[]>("/exams/grading-schemes");
  const [f, setF] = useState({ name: "", examType: "UNIT_TEST", classGroupId: "", gradingSchemeId: "", startDate: "", endDate: "" });
  const [papers, setPapers] = useState<PaperDraft[]>([]);
  const add = () => setPapers([...papers, { subjectId: "", examDate: f.startDate, startTime: "09:00", durationMinutes: 90, maxMarks: 50, passMarks: 17, component: "THEORY", room: "" }]);
  const upd = (i: number, p: Partial<PaperDraft>) => setPapers(papers.map((x, j) => (j === i ? { ...x, ...p } : x)));
  const save = useAction(() => api.post("/exams", { ...f, papers }), { success: "Examination scheduled", onDone: onClose });
  const ok = f.name && f.classGroupId && f.gradingSchemeId && f.startDate && f.endDate && papers.length > 0 && papers.every((p) => p.subjectId && p.examDate && p.passMarks <= p.maxMarks);
  return (
    <Modal open title="Schedule an examination" width={860} onClose={onClose} footer={<button className="btn primary" disabled={!ok || save.isPending} onClick={() => save.mutate()}>Schedule</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="x1">Name</label><input id="x1" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} placeholder="Unit Test 3" /></div>
        <div className="formfield"><label htmlFor="x2">Type</label><select id="x2" value={f.examType} onChange={(e) => setF({ ...f, examType: e.target.value })}>{["UNIT_TEST", "MIDTERM", "TERM", "FINAL", "PRACTICAL", "MOCK"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="x3">Class</label><select id="x3" value={f.classGroupId} onChange={(e) => setF({ ...f, classGroupId: e.target.value })}><option value="">Choose…</option>{s.data?.classGroups.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="x4">Grading scheme</label><select id="x4" value={f.gradingSchemeId} onChange={(e) => setF({ ...f, gradingSchemeId: e.target.value })}><option value="">Choose…</option>{schemes.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="x5">Starts</label><input id="x5" type="date" value={f.startDate} onChange={(e) => setF({ ...f, startDate: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="x6">Ends</label><input id="x6" type="date" value={f.endDate} min={f.startDate} onChange={(e) => setF({ ...f, endDate: e.target.value })} /></div>
      </div>
      <div className="spread" style={{ margin: "10px 0 6px" }}><b className="small">Papers</b><button className="btn sm" onClick={add}>＋ Paper</button></div>
      {papers.length === 0 && <p className="small muted">Add at least one paper.</p>}
      {papers.length > 0 && (
        <table className="mini"><thead><tr><th>Subject</th><th>Date</th><th>Start</th><th>Minutes</th><th>Max</th><th>Pass</th><th>Room</th><th /></tr></thead>
          <tbody>{papers.map((p, i) => (
            <tr key={i}>
              <td><select aria-label="Subject" value={p.subjectId} onChange={(e) => upd(i, { subjectId: e.target.value })}><option value="">…</option>{s.data?.subjects.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></td>
              <td><input aria-label="Date" type="date" value={p.examDate} onChange={(e) => upd(i, { examDate: e.target.value })} /></td>
              <td><input aria-label="Start" type="time" value={p.startTime} onChange={(e) => upd(i, { startTime: e.target.value })} /></td>
              <td><input aria-label="Duration" type="number" style={{ width: 60 }} value={p.durationMinutes} onChange={(e) => upd(i, { durationMinutes: Number(e.target.value) })} /></td>
              <td><input aria-label="Max marks" type="number" style={{ width: 60 }} value={p.maxMarks} onChange={(e) => upd(i, { maxMarks: Number(e.target.value) })} /></td>
              <td><input aria-label="Pass marks" type="number" style={{ width: 60 }} value={p.passMarks} onChange={(e) => upd(i, { passMarks: Number(e.target.value) })} /></td>
              <td><input aria-label="Room" style={{ width: 70 }} value={p.room} onChange={(e) => upd(i, { room: e.target.value })} /></td>
              <td><button className="btn sm" aria-label="Remove paper" onClick={() => setPapers(papers.filter((_, j) => j !== i))}>×</button></td>
            </tr>
          ))}</tbody></table>
      )}
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}
