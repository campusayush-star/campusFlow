"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { dateTime } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Progress, Table } from "@/components/ui";

type A = { id: string; title: string; maxMarks: number; dueAt: string; status: string; resultsPublished: boolean; section: string; subject: string; students: number; submitted: number; evaluated: number; late: number };
export type Teaching = { id: string; sectionId: string; section: string; subjectId: string; subject: string; students: number; isClassTeacher: boolean };

export default function Assignments() {
  const router = useRouter();
  const list = useGet<A[]>("/learning/assignments");
  const [creating, setCreating] = useState(false);
  return (
    <div className="page">
      <PageTitle title="Assignments" intro="Create, collect and evaluate assignments for your classes. Students see marks only after you publish results." actions={<button className="btn primary" onClick={() => setCreating(true)}>＋ New assignment</button>} />
      <Panel pad={false}>
        <Table rows={list.data} onRow={(a) => router.push(`/learning/${a.id}`)} empty="No assignments yet." cols={[
          { key: "title", label: "Assignment", render: (a) => <><b>{a.title}</b><br /><small className="muted">{a.section} · {a.subject}</small></> },
          { key: "dueAt", label: "Due", render: (a) => dateTime(a.dueAt) },
          { key: "submitted", label: "Submitted", render: (a) => <div style={{ minWidth: 120 }}><small>{a.submitted} of {a.students}{a.late ? ` · ${a.late} late` : ""}</small><Progress value={(a.submitted / Math.max(1, a.students)) * 100} /></div> },
          { key: "evaluated", label: "Evaluated", num: true, render: (a) => `${a.evaluated} / ${a.submitted}` },
          { key: "status", label: "Status", render: (a) => <><Pill status={a.status} />{a.resultsPublished && <span className="pill green">Results out</span>}</> },
        ]} />
      </Panel>
      {creating && <NewAssignment onClose={() => { setCreating(false); list.refetch(); }} />}
    </div>
  );
}

function NewAssignment({ onClose }: { onClose: () => void }) {
  const mine = useGet<Teaching[]>("/academic/my-teaching");
  const [ta, setTa] = useState("");
  const [f, setF] = useState({ title: "", instructions: "", maxMarks: 20, dueAt: "", allowLate: true });
  const [rubric, setRubric] = useState([{ criterion: "Accuracy", weight: 60 }, { criterion: "Presentation", weight: 40 }]);
  const t = mine.data?.find((x) => x.id === ta);
  const total = rubric.reduce((s, r) => s + Number(r.weight || 0), 0);
  const save = useAction(() => api.post("/learning/assignments", { ...f, sectionId: t!.sectionId, subjectId: t!.subjectId, dueAt: new Date(f.dueAt).toISOString(), rubric }), { success: "Assignment published to the class", onDone: onClose });
  return (
    <Modal open title="New assignment" width={640} onClose={onClose} footer={<button className="btn primary" disabled={!t || !f.title || !f.dueAt || total !== 100 || save.isPending} onClick={() => save.mutate()}>Publish assignment</button>}>
      <div className="formgrid">
        <div className="formfield full"><label htmlFor="n1">Class & subject</label><select id="n1" value={ta} onChange={(e) => setTa(e.target.value)}><option value="">Choose…</option>{mine.data?.map((x) => <option key={x.id} value={x.id}>{x.section} · {x.subject}</option>)}</select></div>
        <div className="formfield full"><label htmlFor="n2">Title</label><input id="n2" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="n3">Instructions</label><textarea id="n3" rows={3} value={f.instructions} onChange={(e) => setF({ ...f, instructions: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="n4">Maximum marks</label><input id="n4" type="number" min={1} value={f.maxMarks} onChange={(e) => setF({ ...f, maxMarks: Number(e.target.value) })} /></div>
        <div className="formfield"><label htmlFor="n5">Due</label><input id="n5" type="datetime-local" value={f.dueAt} onChange={(e) => setF({ ...f, dueAt: e.target.value })} /></div>
        <label className="check"><input type="checkbox" checked={f.allowLate} onChange={(e) => setF({ ...f, allowLate: e.target.checked })} /> Accept late submissions (marked late)</label>
      </div>
      <h2 className="small strong" style={{ marginTop: 10 }}>Rubric <small className={total === 100 ? "muted" : ""} style={{ color: total === 100 ? undefined : "var(--red)" }}>(weights total {total}%, must be 100)</small></h2>
      {rubric.map((r, i) => (
        <div key={i} className="btn-row" style={{ marginBottom: 4 }}>
          <input aria-label="Criterion" value={r.criterion} onChange={(e) => setRubric(rubric.map((x, j) => (j === i ? { ...x, criterion: e.target.value } : x)))} />
          <input aria-label="Weight" type="number" style={{ width: 70 }} value={r.weight} onChange={(e) => setRubric(rubric.map((x, j) => (j === i ? { ...x, weight: Number(e.target.value) } : x)))} />
          <button className="btn sm" onClick={() => setRubric(rubric.filter((_, j) => j !== i))} aria-label="Remove criterion">×</button>
        </div>
      ))}
      <button className="btn sm" onClick={() => setRubric([...rubric, { criterion: "", weight: 0 }])}>＋ Criterion</button>
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}
