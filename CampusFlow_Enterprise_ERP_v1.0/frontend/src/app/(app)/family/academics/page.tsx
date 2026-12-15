"use client";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { Panel, Tabs } from "@/components/ui";
import { ChildBar, WithChild } from "@/components/family";
import { AssignmentsView, ResultsView } from "@/components/student-views";
import { Timetable, type Slot } from "@/components/timetable";

export default function FamilyAcademics() {
  const [tab, setTab] = useState("timetable");
  return (
    <div className="page">
      <ChildBar title="Academics & results" intro="Timetable, assignments and published examination results." />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "timetable", label: "Timetable" }, { key: "assignments", label: "Assignments" }, { key: "results", label: "Results & report cards" }]} />
      <WithChild>{(c) => tab === "timetable" ? <TT id={c.id} /> : tab === "assignments" ? <AssignmentsView studentId={c.id} /> : <ResultsView studentId={c.id} />}</WithChild>
    </div>
  );
}

function TT({ id }: { id: string }) {
  const s = useGet<{ enrolment: { status: string; sectionId: string }[] }>(`/students/${id}`);
  const sec = s.data?.enrolment.find((e) => e.status === "ACTIVE")?.sectionId;
  const tt = useGet<Slot[]>(sec ? "/academic/timetable" : null, { sectionId: sec });
  return <Panel title="Weekly timetable">{tt.data ? <Timetable slots={tt.data} /> : null}</Panel>;
}
