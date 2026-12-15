"use client";
import { use, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, humanize, pct } from "@/lib/format";
import { Banner, Confirm, Empty, PageTitle, Panel, Pill, Q, Table } from "@/components/ui";
import { barOption, Chart, donutOption } from "@/components/chart";

type Paper = { id: string; subject: string; examDate: string; startTime: string; duration: number; maxMarks: number; passMarks: number; component: string; room?: string; entered: number; submitted: number };
type Exam = { id: string; name: string; type: string; status: string; startDate: string; endDate: string; papers: Paper[] };
type Analysis = { grades: { grade: string; count: number }[]; subjects: { subject: string; average: number; failed: number; students: number }[]; merit: { student: string; section: string; percentage: number; grade: string; rank: number; status: string }[] };

export default function ExamDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { can } = useAuth();
  const q = useGet<Exam>(`/exams/${id}`);
  const an = useGet<Analysis>(`/exams/${id}/analysis`);
  const [confirm, setConfirm] = useState<"" | "approve" | "publish">("");
  const act = useAction((k: "approve" | "publish") => api.post(`/exams/${id}/${k}`), { success: "Done", invalidate: ["/exams"], onDone: () => setConfirm("") });
  return (
    <div className="page">
      <Q q={q}>{(e) => {
        const notSubmitted = e.papers.reduce((s, p) => s + (p.entered - p.submitted), 0);
        return (
          <>
            <PageTitle title={e.name} intro={`${humanize(e.type)} · ${date(e.startDate, false)} – ${date(e.endDate)}`} actions={<>
              <Pill status={e.status} />
              {can("marks.approve") && e.status === "MARKS_ENTRY" && <button className="btn primary" onClick={() => setConfirm("approve")}>Approve marks</button>}
              {can("results.publish") && e.status === "APPROVED" && <button className="btn primary" onClick={() => setConfirm("publish")}>Publish results</button>}
            </>} />
            <Panel title="Papers" pad={false}>
              <Table rows={e.papers} cols={[
                { key: "subject", label: "Subject", render: (p) => <><b>{p.subject}</b> <small className="muted">{humanize(p.component)}</small></> },
                { key: "examDate", label: "Date", render: (p) => `${date(p.examDate)} · ${p.startTime}` }, { key: "duration", label: "Minutes", num: true },
                { key: "maxMarks", label: "Max / pass", num: true, render: (p) => `${p.maxMarks} / ${p.passMarks}` }, { key: "room", label: "Room", render: (p) => p.room ?? "—" },
                { key: "submitted", label: "Marks", render: (p) => p.entered ? `${p.submitted} submitted of ${p.entered}` : <span className="muted">Not started</span> },
              ]} />
            </Panel>
            {an.data && an.data.merit.length > 0 ? (
              <>
                <div className="grid2" style={{ marginTop: 10 }}>
                  <Panel title="Subject averages" meta="%"><Chart label="Subject averages" option={barOption(an.data.subjects.map((s) => s.subject), [{ name: "Average %", data: an.data.subjects.map((s) => s.average) }], { valueFormatter: (v) => `${v}%` })} /></Panel>
                  <Panel title="Grade distribution"><Chart label="Grade distribution" option={donutOption(an.data.grades.map((g) => ({ name: g.grade, value: g.count })))} /></Panel>
                </div>
                <Panel title="Merit list" meta="RANK WITHIN SECTION" pad={false}>
                  <Table rows={an.data.merit} rowKey={(m, i) => `${m.student}-${i}`} cols={[
                    { key: "rank", label: "Rank", num: true }, { key: "student", label: "Student", render: (m) => <b>{m.student}</b> }, { key: "section", label: "Class" },
                    { key: "percentage", label: "Score", num: true, render: (m) => pct(m.percentage) }, { key: "grade", label: "Grade" }, { key: "status", label: "Result", render: (m) => <Pill status={m.status} /> },
                  ]} />
                </Panel>
              </>
            ) : <div style={{ marginTop: 10 }}><Empty title="Analysis appears after results are computed">Approve and publish marks to see subject averages, grades and the merit list.</Empty></div>}
            <Confirm open={confirm === "approve"} title="Approve all submitted marks?" busy={act.isPending} onClose={() => setConfirm("")} onConfirm={() => act.mutate("approve")} confirmLabel="Approve"
              body={<>Approval locks marks against further edits by teachers. {notSubmitted > 0 && <Banner tone="warn">{notSubmitted} marks are entered but not submitted yet.</Banner>}</>} />
            <Confirm open={confirm === "publish"} title="Publish results to students and parents?" busy={act.isPending} onClose={() => setConfirm("")} onConfirm={() => act.mutate("publish")} confirmLabel="Publish"
              body="Grades, ranks and report cards become visible in the student and parent portals. This cannot be quietly undone." />
          </>
        );
      }}</Q>
    </div>
  );
}
