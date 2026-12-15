"use client";
import { ChildBar, WithChild } from "@/components/family";
import { AttendanceView } from "@/components/student-views";

export default function FamilyAttendance() {
  return <div className="page"><ChildBar title="Attendance" intro="Daily and period attendance as recorded by teachers. Speak to the class teacher about any record you think is wrong." /><WithChild>{(c) => <AttendanceView studentId={c.id} />}</WithChild></div>;
}
