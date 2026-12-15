"use client";
import { useEffect, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date } from "@/lib/format";
import { Banner, Empty, Loading, PageTitle, Panel, Pill } from "@/components/ui";

type Mine = { paperId: string; exam: string; subject: string; sectionId: string; section: string; examDate: string; students: number; submitted: number };
type Row = { studentId: string; student: string; rollNo: number; status: string; marks?: number | null; absent?: boolean; remarks?: string };
type Sheet = { id: string; maxMarks: number; passMarks: number; subject: string; exam: string; examStatus: string; rows: Row[] };

export default function Marking() {
  const mine = useGet<Mine[]>("/exams/my-marking");
  const [sel, setSel] = useState<Mine | null>(null);
  return (
    <div className="page">
      <PageTitle title="My marks entry" intro="Enter marks for the papers and classes assigned to you. Save a draft at any time; submit when the sheet is complete. Every change after submission is audited." />
      <div className="grid2" style={{ gridTemplateColumns: "300px 1fr", alignItems: "start" }}>
        <Panel title="Papers to mark">
          {mine.isLoading && <Loading />}
          {mine.data?.length === 0 && <p className="small muted">No papers assigned to you.</p>}
          {mine.data?.map((m) => (
            <button key={m.paperId + m.sectionId} className={`list-row btnlike${sel?.paperId === m.paperId && sel.sectionId === m.sectionId ? " active" : ""}`} onClick={() => setSel(m)}>
              <span style={{ textAlign: "left" }}><b>{m.exam}</b><br /><small className="muted">{m.section} · {m.subject} · {date(m.examDate, false)}</small></span>
              <Pill status={m.submitted >= m.students ? "DONE" : "PENDING"} label={`${m.submitted}/${m.students}`} />
            </button>
          ))}
        </Panel>
        {sel ? <SheetEditor key={sel.paperId + sel.sectionId} m={sel} onSaved={() => mine.refetch()} /> : <Empty title="Choose a paper" />}
      </div>
    </div>
  );
}

function SheetEditor({ m, onSaved }: { m: Mine; onSaved: () => void }) {
  const q = useGet<Sheet>(`/exams/papers/${m.paperId}/marks`, { sectionId: m.sectionId });
  const [rows, setRows] = useState<Row[]>([]);
  useEffect(() => { if (q.data) setRows(q.data.rows); }, [q.data]);
  const save = useAction((submit: boolean) => api.put<{ saved: number }>(`/exams/papers/${m.paperId}/marks`, {
    sectionId: m.sectionId, submit,
    marks: rows.filter((r) => r.absent || (r.marks !== undefined && r.marks !== null)).map((r) => ({ studentId: r.studentId, marks: r.absent ? null : r.marks, absent: !!r.absent, remarks: r.remarks ?? null })),
  }), { success: (r) => `${r.saved} marks saved`, onDone: () => { q.refetch(); onSaved(); } });
  if (!q.data) return <Loading rows={6} />;
  const s = q.data;
  const locked = s.examStatus !== "MARKS_ENTRY" && s.examStatus !== "SCHEDULED";
  const invalid = rows.some((r) => !r.absent && r.marks != null && (r.marks < 0 || r.marks > s.maxMarks));
  const complete = rows.every((r) => r.absent || r.marks != null);
  const upd = (i: number, p: Partial<Row>) => setRows(rows.map((r, j) => (j === i ? { ...r, ...p } : r)));
  return (
    <Panel title={`${s.exam} · ${s.subject} · ${m.section}`} meta={`MAX ${s.maxMarks} · PASS ${s.passMarks}`} actions={!locked && <>
      <button className="btn sm" disabled={invalid || save.isPending} onClick={() => save.mutate(false)}>Save draft</button>
      <button className="btn sm primary" disabled={invalid || !complete || save.isPending} onClick={() => save.mutate(true)}>Submit for approval</button></>}>
      {locked && <Banner tone="info">Marks are {s.examStatus.toLowerCase()} and can no longer be edited here.</Banner>}
      {invalid && <Banner tone="danger">Some marks are outside 0–{s.maxMarks}.</Banner>}
      <table className="mini">
        <thead><tr><th>Roll</th><th>Student</th><th>Marks</th><th>Absent</th><th>Remarks</th><th>Status</th></tr></thead>
        <tbody>{rows.map((r, i) => (
          <tr key={r.studentId}>
            <td>{r.rollNo}</td><td><b>{r.student}</b></td>
            <td><input aria-label={`Marks for ${r.student}`} type="number" min={0} max={s.maxMarks} step="0.5" style={{ width: 70, borderColor: !r.absent && r.marks != null && r.marks < s.passMarks ? "var(--red)" : undefined }} disabled={locked || r.absent}
              value={r.marks ?? ""} onChange={(e) => upd(i, { marks: e.target.value === "" ? null : Number(e.target.value) })} /></td>
            <td><input aria-label={`${r.student} absent`} type="checkbox" disabled={locked} checked={!!r.absent} onChange={(e) => upd(i, { absent: e.target.checked, marks: e.target.checked ? null : r.marks })} /></td>
            <td><input aria-label={`Remarks for ${r.student}`} disabled={locked} value={r.remarks ?? ""} onChange={(e) => upd(i, { remarks: e.target.value })} /></td>
            <td><Pill status={r.status} /></td>
          </tr>
        ))}</tbody>
      </table>
    </Panel>
  );
}
