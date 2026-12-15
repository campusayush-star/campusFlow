"use client";
import Link from "next/link";
import { useGet } from "@/lib/query";
import { useAuth } from "@/lib/auth";
import { date, money, monthName } from "@/lib/format";
import { Metric, Panel, Pill, Q } from "@/components/ui";
import { Timetable, type Slot } from "@/components/timetable";

type Home = { today: string; employee?: { todayAttendance?: { status: string; checkIn?: string }; classesToday: { period: number; startTime: string; endTime: string; subject: string; class: string; sectionId: string; subjectId: string; attendanceTaken: boolean }[]; toEvaluate: number; leaveBalances: { code: string; name: string; available: number }[]; pendingApprovals: number; lastPayslip?: { id: string; year: number; month: number; netPay: number } } };

export default function TeacherHome() {
  const { me } = useAuth();
  const q = useGet<Home>("/dashboard/me");
  const tt = useGet<Slot[]>("/academic/timetable");
  return (
    <>
      <div className="hero">
        <div className="eyebrow">FACULTY WORKSPACE · {date(new Date().toISOString())}</div>
        <h1>Your day, {me?.fullName.split(" ")[0]}.</h1>
        <p>Classes to take, attendance to mark, work to evaluate and your own leave and pay.</p>
      </div>
      <Q q={q}>{(h) => {
        const e = h.employee;
        if (!e) return null;
        const pending = e.classesToday.filter((c) => !c.attendanceTaken).length;
        return (
          <>
            <div className="metrics">
              <Link className="kpi-link" href="/attendance/mark"><Metric label="Classes today" value={e.classesToday.length} note={pending ? `${pending} still to mark` : "All attendance taken"} icon="◷" tone={pending ? "maroon" : "green"} /></Link>
              <Link className="kpi-link" href="/learning"><Metric label="To evaluate" value={e.toEvaluate} note="Submitted assignments" icon="✎" tone="blue" /></Link>
              <Link className="kpi-link" href="/me/leave"><Metric label="Casual leave" value={e.leaveBalances.find((l) => l.code === "CL")?.available ?? "—"} note="Days available" icon="☼" tone="purple" /></Link>
              <Link className="kpi-link" href="/me/payslips"><Metric label="Last net pay" value={e.lastPayslip ? money(e.lastPayslip.netPay) : "—"} note={e.lastPayslip ? monthName(e.lastPayslip.year, e.lastPayslip.month) : "No payslips yet"} icon="₹" tone="yellow" /></Link>
            </div>
            <div className="two">
              <Panel title="Today's classes" meta="TAP TO MARK">
                {e.classesToday.length === 0 && <p className="small muted">No timetabled classes today.</p>}
                {e.classesToday.map((c) => (
                  <Link key={c.period + c.sectionId} href={`/attendance/mark?sectionId=${c.sectionId}&period=${c.period}`} className="list-row">
                    <span><b>P{c.period} · {c.class}</b><br /><small className="muted">{c.subject} · {c.startTime}–{c.endTime}</small></span>
                    <Pill status={c.attendanceTaken ? "DONE" : "PENDING"} label={c.attendanceTaken ? "Marked" : "Mark now"} />
                  </Link>
                ))}
              </Panel>
              <Panel title="Quick actions">
                <Link className="list-row" href="/me"><span>Check in / check out</span><span className="count">›</span></Link>
                <Link className="list-row" href="/exams/marking"><span>Enter examination marks</span><span className="count">›</span></Link>
                <Link className="list-row" href="/learning/syllabus"><span>Update lesson plan</span><span className="count">›</span></Link>
                <Link className="list-row" href="/me/leave"><span>Apply for leave</span><span className="count">›</span></Link>
                {e.pendingApprovals > 0 && <Link className="list-row" href="/hr/leave"><span>Leave requests to approve</span><span className="pill warn">{e.pendingApprovals}</span></Link>}
              </Panel>
            </div>
          </>
        );
      }}</Q>
      <Panel title="My weekly timetable">{tt.data ? <Timetable slots={tt.data} show="section" /> : null}</Panel>
    </>
  );
}
