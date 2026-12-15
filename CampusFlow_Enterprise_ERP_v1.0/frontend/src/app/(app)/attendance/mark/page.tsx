"use client";
import { useEffect, useMemo, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { humanize, today } from "@/lib/format";
import { Banner, Empty, Loading, Modal, PageTitle, Panel, Photo, Pill } from "@/components/ui";

type Pending = { slotId: string; sectionId: string; section: string; subject: string; subjectId: string; period: number; start: string; end: string; students: number; marked: boolean };
type Section = { id: string; name: string; className: string };
type RosterStudent = { studentId: string; name: string; admissionNo: string; rollNo: number; isSample: boolean; photoUrl?: string; recordId?: string; status?: string; remark?: string };
type Roster = { section: string; room?: string; date: string; periodNo: number; students: RosterStudent[]; strength: Record<string, number> };
const CYCLE = ["PRESENT", "ABSENT", "LATE", "EXCUSED"] as const;

export default function MarkAttendance() {
  const { can } = useAuth();
  const sp = useSearchParams();
  const [day, setDay] = useState(today());
  const pending = useGet<Pending[]>("/attendance/my-pending", { date: day });
  const sections = useGet<Section[]>("/academic/sections");
  const [sectionId, setSectionId] = useState(sp.get("sectionId") ?? "");
  const [period, setPeriod] = useState(Number(sp.get("period") ?? 0));
  const [slot, setSlot] = useState<Pending | null>(null);

  const pick = (p: Pending) => { setSlot(p); setSectionId(p.sectionId); setPeriod(p.period); };
  return (
    <div className="page">
      <PageTitle title="Mark attendance" intro="Tap a student to cycle Present → Absent → Late → Excused. Photos help you recognise students; they never mark anyone automatically. Absence alerts go to guardians only if your institution has switched that workflow on." />
      <div className="grid2" style={{ gridTemplateColumns: "300px 1fr", alignItems: "start" }}>
        <Panel title="My classes" meta={day === today() ? "TODAY" : day}>
          <input type="date" aria-label="Date" value={day} max={today()} onChange={(e) => setDay(e.target.value)} style={{ marginBottom: 8, width: "100%" }} />
          {pending.isLoading && <Loading />}
          {(pending.data ?? []).map((p) => (
            <button key={p.slotId} className={`list-row btnlike${slot?.slotId === p.slotId ? " active" : ""}`} onClick={() => pick(p)}>
              <span style={{ textAlign: "left" }}><b>P{p.period} · {p.section}</b><br /><small className="muted">{p.subject} · {p.start}–{p.end}</small></span>
              <Pill status={p.marked ? "DONE" : "PENDING"} label={p.marked ? "Marked" : "To mark"} />
            </button>
          ))}
          {pending.data?.length === 0 && <p className="small muted">No timetabled classes for you on this day.</p>}
          {can("attendance.read") && (
            <div style={{ marginTop: 10 }}>
              <div className="small strong" style={{ marginBottom: 4 }}>Any class you can access</div>
              <select aria-label="Class" value={sectionId} onChange={(e) => { setSectionId(e.target.value); setSlot(null); setPeriod(0); }} style={{ width: "100%" }}>
                <option value="">Choose a class…</option>
                {sections.data?.map((s) => <option key={s.id} value={s.id}>{s.className} {s.name}</option>)}
              </select>
              <small className="tiny muted">Without a timetable slot this records the daily register (period 0).</small>
            </div>
          )}
        </Panel>
        {sectionId ? <RosterBoard key={`${sectionId}-${day}-${period}`} sectionId={sectionId} day={day} period={period} slot={slot} onSaved={() => pending.refetch()} /> : <Empty title="Choose a class to start">Your timetabled classes are listed on the left.</Empty>}
      </div>
    </div>
  );
}

function RosterBoard({ sectionId, day, period, slot, onSaved }: { sectionId: string; day: string; period: number; slot: Pending | null; onSaved: () => void }) {
  const { can } = useAuth();
  const roster = useGet<Roster>("/attendance/roster", { sectionId, date: day, periodNo: period });
  const [marks, setMarks] = useState<Record<string, string>>({});
  const [correct, setCorrect] = useState<RosterStudent | null>(null);
  const submitted = !!roster.data?.students.some((s) => s.recordId);

  useEffect(() => { setMarks({}); }, [roster.data]);
  const status = (s: RosterStudent) => s.status ?? marks[s.studentId];
  const live = useMemo(() => {
    const st = roster.data?.students ?? [];
    const c = { PRESENT: 0, ABSENT: 0, LATE: 0, EXCUSED: 0, UNMARKED: 0 };
    st.forEach((s) => { c[(status(s) ?? "UNMARKED") as keyof typeof c]++; });
    return { ...c, total: st.length, pct: st.length ? Math.round(((c.PRESENT + c.LATE) / st.length) * 1000) / 10 : 0 };
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [roster.data, marks]);

  const save = useAction(() => api.post<{ recorded: number; absent: number }>("/attendance/sessions", {
    sectionId, subjectId: slot?.subjectId ?? null, timetableSlotId: slot?.slotId ?? null, date: day, periodNo: period,
    records: Object.entries(marks).map(([studentId, s]) => ({ studentId, status: s })),
  }), { success: (r) => `Attendance saved: ${r.recorded} students, ${r.absent} absent`, invalidate: ["/attendance", "/dashboard"], onDone: () => { roster.refetch(); onSaved(); } });

  if (roster.isLoading || !roster.data) return <Loading rows={6} />;
  const r = roster.data;
  const tap = (s: RosterStudent) => {
    if (submitted) { if (s.recordId && can("attendance.correct")) setCorrect(s); return; }
    const cur = marks[s.studentId];
    const next = cur ? CYCLE[(CYCLE.indexOf(cur as (typeof CYCLE)[number]) + 1) % CYCLE.length] : "PRESENT";
    setMarks({ ...marks, [s.studentId]: next });
  };
  return (
    <Panel title={`${r.section}${period ? ` · Period ${period}` : " · Daily register"}${slot ? ` · ${slot.subject}` : ""}`} meta={`${r.room ?? ""} · ${r.date}`}
      actions={!submitted && <><button className="btn sm" onClick={() => setMarks(Object.fromEntries(r.students.map((s) => [s.studentId, "PRESENT"])))}>Mark all present</button>
        <button className="btn sm primary" disabled={save.isPending || live.UNMARKED > 0} onClick={() => save.mutate()}>{save.isPending ? "Saving…" : `Submit (${live.total - live.UNMARKED}/${live.total})`}</button></>}>
      <div className="strength" aria-live="polite">
        <span><b>{live.pct}%</b> live strength</span><span className="pill green">{live.PRESENT} present</span><span className="pill red">{live.ABSENT} absent</span>
        <span className="pill warn">{live.LATE} late</span><span className="pill purple">{live.EXCUSED} excused</span>{live.UNMARKED > 0 && <span className="pill grey">{live.UNMARKED} not marked</span>}
      </div>
      {submitted && <Banner tone="ok">Attendance for this session is submitted. {can("attendance.correct") ? "Tap a student to correct a record; every correction needs a reason and is audited." : ""}</Banner>}
      <div className="roster" role="list">
        {r.students.map((s) => {
          const st = status(s);
          return (
            <button key={s.studentId} role="listitem" className={`rcard ${st ?? ""}`} onClick={() => tap(s)} aria-label={`${s.name}, roll ${s.rollNo}, ${st ? humanize(st) : "not marked"}`}>
              <Photo src={s.photoUrl} name={s.name} sample={s.isSample} size={58} />
              <span><b>{s.name}</b><small>Roll {s.rollNo}</small><br />
              <small className="strong">{st ? humanize(st) : "Tap to mark"}</small></span>
            </button>
          );
        })}
      </div>
      {r.students.length === 0 && <Empty title="No students enrolled in this class" />}
      {correct && <Correction s={correct} onClose={() => { setCorrect(null); roster.refetch(); }} />}
    </Panel>
  );
}

function Correction({ s, onClose }: { s: RosterStudent; onClose: () => void }) {
  const [status, setStatus] = useState(s.status ?? "PRESENT");
  const [reason, setReason] = useState("");
  const go = useAction(() => api.post(`/attendance/records/${s.recordId}/correct`, { status, reason }), { success: "Correction recorded", onDone: onClose });
  return (
    <Modal open title={`Correct attendance: ${s.name}`} onClose={onClose} footer={<button className="btn primary" disabled={!reason.trim() || status === s.status || go.isPending} onClick={() => go.mutate()}>Save correction</button>}>
      <p className="small">Currently recorded as <Pill status={s.status} />.</p>
      <div className="formfield full"><label htmlFor="cs">New status</label><select id="cs" value={status} onChange={(e) => setStatus(e.target.value)}>{CYCLE.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}</select></div>
      <div className="formfield full"><label htmlFor="cr">Reason (required)</label><textarea id="cr" rows={3} value={reason} onChange={(e) => setReason(e.target.value)} placeholder="e.g. Student arrived after roll call with a gate pass" /></div>
      <p className="tiny muted">Corrections are allowed within the institution&apos;s correction window and are recorded with your name.</p>
    </Modal>
  );
}
