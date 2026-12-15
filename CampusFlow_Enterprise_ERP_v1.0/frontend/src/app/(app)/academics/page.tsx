"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { Banner, Modal, PageTitle, Panel, Q, Table, Tabs } from "@/components/ui";
import { Timetable, type Slot } from "@/components/timetable";

type Section = { id: string; name: string; className: string; classGroupId: string; capacity: number; room?: string; campus: string; campusId: string; academicYear: string; classTeacher?: string; enrolled: number };
type Structure = { classGroups: { id: string; name: string; program: string }[]; sections: Section[]; programs: { id: string; code: string; name: string; level: string }[]; subjects: { id: string; code: string; name: string; type: string }[] };
type Emp = { id: string; name: string; category: string; designation: string };
type Inst = { campuses: { id: string; name: string }[] };

export default function Academics() {
  const { can } = useAuth();
  const s = useGet<Structure>("/academic/structure");
  const [tab, setTab] = useState("classes");
  const [sectionId, setSectionId] = useState("");
  const [modal, setModal] = useState<"" | "slot" | "section" | "assign">("");
  const sec = sectionId || s.data?.sections[0]?.id || "";
  const tt = useGet<Slot[]>(sec ? "/academic/timetable" : null, { sectionId: sec });
  const manage = can("academic.manage");
  return (
    <div className="page">
      <PageTitle title="Classes & timetable" intro="Programmes, classes, sections, subjects and the weekly timetable. The server rejects a slot that double-books a teacher, a class or a room."
        actions={manage && <><button className="btn" onClick={() => setModal("section")}>＋ Section</button><button className="btn" onClick={() => setModal("assign")}>＋ Teaching assignment</button><button className="btn primary" onClick={() => setModal("slot")}>＋ Timetable slot</button></>} />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "classes", label: "Classes & sections" }, { key: "timetable", label: "Timetable" }, { key: "subjects", label: "Programmes & subjects" }]} />
      <Q q={s}>{(d) => (
        <>
          {tab === "classes" && (
            <Panel pad={false}>
              <Table rows={d.sections} cols={[
                { key: "className", label: "Class", render: (r) => <b>{r.className} {r.name}</b> }, { key: "campus", label: "Campus" }, { key: "room", label: "Room", render: (r) => r.room ?? "—" },
                { key: "classTeacher", label: "Class teacher", render: (r) => r.classTeacher ?? "—" }, { key: "academicYear", label: "Year" },
                { key: "enrolled", label: "Strength", num: true, render: (r) => `${r.enrolled} / ${r.capacity}` },
              ]} />
            </Panel>
          )}
          {tab === "timetable" && (
            <Panel title="Weekly timetable" actions={<select aria-label="Class" value={sec} onChange={(e) => setSectionId(e.target.value)}>{d.sections.map((x) => <option key={x.id} value={x.id}>{x.className} {x.name}</option>)}</select>}>
              {tt.data ? <Timetable slots={tt.data} /> : null}
            </Panel>
          )}
          {tab === "subjects" && (
            <div className="grid2">
              <Panel title="Programmes" pad={false}><Table rows={d.programs} cols={[{ key: "code", label: "Code" }, { key: "name", label: "Programme" }, { key: "level", label: "Level" }]} /></Panel>
              <Panel title="Subjects" pad={false}><Table rows={d.subjects} cols={[{ key: "code", label: "Code" }, { key: "name", label: "Subject" }, { key: "type", label: "Type" }]} /></Panel>
            </div>
          )}
          {modal === "slot" && <SlotForm d={d} sectionId={sec} onClose={() => { setModal(""); tt.refetch(); }} />}
          {modal === "section" && <SectionForm d={d} onClose={() => { setModal(""); s.refetch(); }} />}
          {modal === "assign" && <AssignForm d={d} onClose={() => setModal("")} />}
        </>
      )}</Q>
    </div>
  );
}

function useTeachers() { return useGet<Emp[]>("/hr/employees", { category: "TEACHING" }); }

function SlotForm({ d, sectionId, onClose }: { d: Structure; sectionId: string; onClose: () => void }) {
  const t = useTeachers();
  const [f, setF] = useState({ sectionId, subjectId: "", employeeId: "", dayOfWeek: 1, periodNo: 1, start: "08:00", end: "08:45", room: "" });
  const save = useAction(() => api.post("/academic/timetable", f), { success: "Timetable slot added", onDone: onClose });
  return (
    <Modal open title="Add a timetable slot" onClose={onClose} footer={<button className="btn primary" disabled={!f.subjectId || !f.employeeId || save.isPending} onClick={() => save.mutate()}>Add slot</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="s1">Class</label><select id="s1" value={f.sectionId} onChange={(e) => setF({ ...f, sectionId: e.target.value })}>{d.sections.map((x) => <option key={x.id} value={x.id}>{x.className} {x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="s2">Subject</label><select id="s2" value={f.subjectId} onChange={(e) => setF({ ...f, subjectId: e.target.value })}><option value="">Choose…</option>{d.subjects.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="s3">Teacher</label><select id="s3" value={f.employeeId} onChange={(e) => setF({ ...f, employeeId: e.target.value })}><option value="">Choose…</option>{t.data?.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="s4">Day</label><select id="s4" value={f.dayOfWeek} onChange={(e) => setF({ ...f, dayOfWeek: Number(e.target.value) })}>{["Mon", "Tue", "Wed", "Thu", "Fri", "Sat"].map((x, i) => <option key={x} value={i + 1}>{x}</option>)}</select></div>
        <div className="formfield"><label htmlFor="s5">Period</label><input id="s5" type="number" min={1} max={12} value={f.periodNo} onChange={(e) => setF({ ...f, periodNo: Number(e.target.value) })} /></div>
        <div className="formfield"><label htmlFor="s8">Room</label><input id="s8" value={f.room} onChange={(e) => setF({ ...f, room: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="s6">Starts</label><input id="s6" type="time" value={f.start} onChange={(e) => setF({ ...f, start: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="s7">Ends</label><input id="s7" type="time" value={f.end} onChange={(e) => setF({ ...f, end: e.target.value })} /></div>
      </div>
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}

function SectionForm({ d, onClose }: { d: Structure; onClose: () => void }) {
  const inst = useGet<Inst>("/institution");
  const t = useTeachers();
  const [f, setF] = useState({ classGroupId: "", campusId: "", name: "", capacity: 40, room: "", classTeacherEmployeeId: "" });
  const save = useAction(() => api.post("/academic/sections", { ...f, classTeacherEmployeeId: f.classTeacherEmployeeId || null }), { success: "Section created", onDone: onClose });
  return (
    <Modal open title="Add a section" onClose={onClose} footer={<button className="btn primary" disabled={!f.classGroupId || !f.campusId || !f.name || save.isPending} onClick={() => save.mutate()}>Create section</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="c1">Class</label><select id="c1" value={f.classGroupId} onChange={(e) => setF({ ...f, classGroupId: e.target.value })}><option value="">Choose…</option>{d.classGroups.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="c2">Campus</label><select id="c2" value={f.campusId} onChange={(e) => setF({ ...f, campusId: e.target.value })}><option value="">Choose…</option>{inst.data?.campuses.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="c3">Section name</label><input id="c3" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} placeholder="B" /></div>
        <div className="formfield"><label htmlFor="c4">Capacity</label><input id="c4" type="number" value={f.capacity} onChange={(e) => setF({ ...f, capacity: Number(e.target.value) })} /></div>
        <div className="formfield"><label htmlFor="c5">Room</label><input id="c5" value={f.room} onChange={(e) => setF({ ...f, room: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="c6">Class teacher</label><select id="c6" value={f.classTeacherEmployeeId} onChange={(e) => setF({ ...f, classTeacherEmployeeId: e.target.value })}><option value="">None yet</option>{t.data?.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
      </div>
    </Modal>
  );
}

function AssignForm({ d, onClose }: { d: Structure; onClose: () => void }) {
  const t = useTeachers();
  const [f, setF] = useState({ employeeId: "", sectionId: "", subjectId: "" });
  const save = useAction(() => api.post("/academic/teaching-assignments", f), { success: "Teacher assigned", onDone: onClose });
  return (
    <Modal open title="Assign a teacher to a class and subject" onClose={onClose} footer={<button className="btn primary" disabled={!f.employeeId || !f.sectionId || !f.subjectId || save.isPending} onClick={() => save.mutate()}>Assign</button>}>
      <p className="small muted">Teachers with “assigned classes” access can only see and mark the classes they are assigned to.</p>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="a1">Teacher</label><select id="a1" value={f.employeeId} onChange={(e) => setF({ ...f, employeeId: e.target.value })}><option value="">Choose…</option>{t.data?.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="a2">Class</label><select id="a2" value={f.sectionId} onChange={(e) => setF({ ...f, sectionId: e.target.value })}><option value="">Choose…</option>{d.sections.map((x) => <option key={x.id} value={x.id}>{x.className} {x.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="a3">Subject</label><select id="a3" value={f.subjectId} onChange={(e) => setF({ ...f, subjectId: e.target.value })}><option value="">Choose…</option>{d.subjects.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div>
      </div>
    </Modal>
  );
}
