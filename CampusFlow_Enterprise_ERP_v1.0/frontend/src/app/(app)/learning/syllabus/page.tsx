"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize, today } from "@/lib/format";
import { Empty, Modal, PageTitle, Panel, Pill, Progress, Table, Tabs } from "@/components/ui";

type Prog = { section: string; subject: string; sectionId: string; subjectId: string; teacher: string; topics: number; completed: number; overdue: number; percentage: number };
type Topic = { id: string; unit: number; chapter: string; topic: string; sessionType: string; plannedDate?: string; completedDate?: string; status: string; objectives?: string };
type Material = { id: string; title: string; description?: string; type: string; url?: string; fileUrl?: string; fileName?: string; publishedAt: string; subject: string; uploadedBy: string };

export default function Syllabus() {
  const prog = useGet<Prog[]>("/learning/syllabus/progress");
  const [sel, setSel] = useState<Prog | null>(null);
  const [tab, setTab] = useState("plan");
  const cur = sel ?? prog.data?.[0] ?? null;
  return (
    <div className="page">
      <PageTitle title="Syllabus, lesson plans & materials" intro="Plan topics by unit, mark them as taught, and share study material with a class." />
      <Panel title="Coverage" meta="BY CLASS AND SUBJECT" pad={false}>
        <Table rows={prog.data} rowKey={(p) => p.sectionId + p.subjectId} onRow={setSel} empty="No syllabus planned yet." cols={[
          { key: "section", label: "Class", render: (p) => <b>{p.section}</b> }, { key: "subject", label: "Subject" }, { key: "teacher", label: "Teacher" },
          { key: "percentage", label: "Covered", render: (p) => <div style={{ minWidth: 140 }}><small>{p.completed} of {p.topics} topics</small><Progress value={p.percentage} tone={p.overdue ? "yellow" : "green"} /></div> },
          { key: "overdue", label: "Overdue", num: true, render: (p) => p.overdue ? <span className="pill red">{p.overdue}</span> : "0" },
        ]} />
      </Panel>
      {cur && (
        <div style={{ marginTop: 10 }}>
          <Tabs value={tab} onChange={setTab} tabs={[{ key: "plan", label: `Lesson plan · ${cur.section} ${cur.subject}` }, { key: "materials", label: "Study material" }]} />
          {tab === "plan" ? <Plan p={cur} /> : <Materials p={cur} />}
        </div>
      )}
    </div>
  );
}

function Plan({ p }: { p: Prog }) {
  const q = useGet<Topic[]>("/learning/syllabus", { sectionId: p.sectionId, subjectId: p.subjectId });
  const [adding, setAdding] = useState(false);
  const mark = useAction((t: Topic) => api.post(`/learning/syllabus/${t.id}/status`, { status: "COMPLETED", completedDate: today() }), { success: "Topic marked as taught", invalidate: ["/learning/syllabus"] });
  return (
    <Panel title="Topics" actions={<button className="btn sm primary" onClick={() => setAdding(true)}>＋ Topic</button>} pad={false}>
      <Table rows={q.data} cols={[
        { key: "unit", label: "Unit", num: true }, { key: "topic", label: "Topic", render: (t) => <><b>{t.topic}</b><br /><small className="muted">{t.chapter}{t.objectives ? ` · ${t.objectives}` : ""}</small></> },
        { key: "sessionType", label: "Type", render: (t) => humanize(t.sessionType) }, { key: "plannedDate", label: "Planned", render: (t) => date(t.plannedDate) },
        { key: "completedDate", label: "Taught", render: (t) => date(t.completedDate) }, { key: "status", label: "Status", render: (t) => <Pill status={t.status} /> },
        { key: "act", label: "", render: (t) => t.status !== "COMPLETED" ? <button className="btn sm" disabled={mark.isPending} onClick={() => mark.mutate(t)}>Mark taught</button> : null },
      ]} />
      {adding && <AddTopic p={p} onClose={() => { setAdding(false); q.refetch(); }} />}
    </Panel>
  );
}

function AddTopic({ p, onClose }: { p: Prog; onClose: () => void }) {
  const [f, setF] = useState({ unit: "1", chapter: "", topic: "", sessionType: "LECTURE", plannedDate: "", objectives: "" });
  const save = useAction(() => api.post("/learning/syllabus", { ...f, sectionId: p.sectionId, subjectId: p.subjectId, plannedDate: f.plannedDate || null }), { success: "Topic added", onDone: onClose });
  return (
    <Modal open title="Add a topic to the lesson plan" onClose={onClose} footer={<button className="btn primary" disabled={!f.topic || save.isPending} onClick={() => save.mutate()}>Add topic</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="t1">Unit</label><input id="t1" type="number" min={1} value={f.unit} onChange={(e) => setF({ ...f, unit: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="t2">Chapter</label><input id="t2" value={f.chapter} onChange={(e) => setF({ ...f, chapter: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="t3">Topic</label><input id="t3" value={f.topic} onChange={(e) => setF({ ...f, topic: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="t4">Session type</label><select id="t4" value={f.sessionType} onChange={(e) => setF({ ...f, sessionType: e.target.value })}>{["LECTURE", "PRACTICAL", "TUTORIAL", "REVISION", "ASSESSMENT"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="t5">Planned date</label><input id="t5" type="date" value={f.plannedDate} onChange={(e) => setF({ ...f, plannedDate: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="t6">Learning objectives</label><textarea id="t6" rows={2} value={f.objectives} onChange={(e) => setF({ ...f, objectives: e.target.value })} /></div>
      </div>
    </Modal>
  );
}

function Materials({ p }: { p: Prog }) {
  const q = useGet<Material[]>("/learning/materials", { sectionId: p.sectionId });
  const [adding, setAdding] = useState(false);
  return (
    <Panel title="Study material" actions={<button className="btn sm primary" onClick={() => setAdding(true)}>＋ Share material</button>}>
      {q.data?.length === 0 && <Empty title="Nothing shared with this class yet" />}
      {q.data?.map((m) => (
        <div key={m.id} className="list-row">
          <span><b>{m.title}</b> <span className="pill grey">{humanize(m.type)}</span><br /><small className="muted">{m.subject} · {m.uploadedBy} · {date(m.publishedAt)}{m.description ? ` · ${m.description}` : ""}</small></span>
          {(m.fileUrl || m.url) && <a className="btn sm" href={m.fileUrl ?? m.url} target="_blank" rel="noreferrer">Open</a>}
        </div>
      ))}
      {adding && <AddMaterial p={p} onClose={() => { setAdding(false); q.refetch(); }} />}
    </Panel>
  );
}

function AddMaterial({ p, onClose }: { p: Prog; onClose: () => void }) {
  const [f, setF] = useState({ title: "", description: "", type: "NOTES", url: "" });
  const [file, setFile] = useState<File | null>(null);
  const save = useAction(() => {
    const fd = new FormData();
    Object.entries({ ...f, sectionId: p.sectionId, subjectId: p.subjectId }).forEach(([k, v]) => v && fd.append(k, v));
    if (file) fd.append("file", file);
    return api.post("/learning/materials", fd);
  }, { success: "Material shared with the class", onDone: onClose });
  return (
    <Modal open title={`Share material with ${p.section}`} onClose={onClose} footer={<button className="btn primary" disabled={!f.title || (!file && !f.url) || save.isPending} onClick={() => save.mutate()}>Share</button>}>
      <div className="formgrid">
        <div className="formfield full"><label htmlFor="m1">Title</label><input id="m1" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="m2">Type</label><select id="m2" value={f.type} onChange={(e) => setF({ ...f, type: e.target.value })}>{["NOTES", "WORKSHEET", "PRESENTATION", "VIDEO", "LINK"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="m3">Link (optional)</label><input id="m3" type="url" value={f.url} onChange={(e) => setF({ ...f, url: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="m4">Description</label><input id="m4" value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="m5">File (PDF, images, Office documents)</label><input id="m5" type="file" onChange={(e) => setFile(e.target.files?.[0] ?? null)} /></div>
      </div>
    </Modal>
  );
}
