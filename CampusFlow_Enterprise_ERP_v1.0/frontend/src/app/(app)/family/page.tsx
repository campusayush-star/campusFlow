"use client";
import Link from "next/link";
import { useGet } from "@/lib/query";
import { useAuth } from "@/lib/auth";
import { date, dateTime, money, pct } from "@/lib/format";
import { Empty, Metric, Panel, Photo, Pill, Q } from "@/components/ui";
import { photoUrl } from "@/components/ui";

type Block = { class?: { class: string; roll: number }; attendance?: { sessions: number; attended: number; percent: number }; fees?: { outstanding: number; overdue: number; nextDue?: string }; assignments?: { id: string; title: string; subject: string; dueAt: string; status: string }[]; latestResult?: { exam: string; percentage: number; grade: string; status: string; rank?: number } };
type Home = { notices: { id: string; title: string; publishedAt: string }[]; student?: Block; children?: (Block & { id: string; name: string; photoKey?: string; sample: boolean })[] };

export default function FamilyHome() {
  const { me } = useAuth();
  const q = useGet<Home>("/dashboard/me");
  return (
    <>
      <div className="hero">
        <div className="eyebrow">{me?.portal === "PARENT" ? "FAMILY OVERVIEW" : "MY OVERVIEW"}</div>
        <h1>{me?.portal === "PARENT" ? "Everything about your child's school life, in one place." : `Welcome back, ${me?.fullName.split(" ")[0]}.`}</h1>
        <p>Attendance, assignments, results and fees, updated as teachers and the office record them.</p>
      </div>
      <Q q={q}>{(h) => {
        const blocks = h.children ?? (h.student ? [{ ...h.student, id: me!.studentId!, name: me!.fullName, sample: false }] : []);
        if (blocks.length === 0) return <Empty title="No student is linked to this account" />;
        return <>{blocks.map((b) => (
          <div key={b.id} style={{ marginBottom: 14 }}>
            {h.children && <div className="person" style={{ marginBottom: 8 }}><Photo src={photoUrl("photoKey" in b ? b.photoKey : null)} name={b.name} sample={b.sample} size={44} /><span><b>{b.name}</b><br /><small className="muted">{b.class?.class} · Roll {b.class?.roll}</small></span></div>}
            <div className="metrics">
              <Link href="/family/attendance" className="kpi-link"><Metric label="Attendance" value={b.attendance ? pct(b.attendance.percent) : "—"} note={b.attendance ? `${b.attendance.attended} of ${b.attendance.sessions} sessions` : ""} icon="◷" tone={(b.attendance?.percent ?? 100) < 75 ? "maroon" : "green"} /></Link>
              <Link href="/family/fees" className="kpi-link"><Metric label="Fees due" value={money(b.fees?.outstanding ?? 0)} note={b.fees?.overdue ? `${money(b.fees.overdue)} overdue` : b.fees?.nextDue ? `Next due ${date(b.fees.nextDue)}` : "All clear"} icon="₹" tone={b.fees?.overdue ? "maroon" : "yellow"} /></Link>
              <Link href="/family/academics" className="kpi-link"><Metric label="Latest result" value={b.latestResult ? pct(b.latestResult.percentage) : "—"} note={b.latestResult ? `${b.latestResult.exam} · grade ${b.latestResult.grade}` : "No results published"} icon="★" tone="purple" /></Link>
              <Link href="/family/academics" className="kpi-link"><Metric label="Assignments" value={(b.assignments ?? []).filter((a) => a.status === "NOT_STARTED").length} note="Not yet submitted" icon="▤" tone="blue" /></Link>
            </div>
            {b.fees?.overdue ? <div className="banner warn">There is an overdue balance of {money(b.fees.overdue)}. <Link href="/family/fees"><b>Pay securely online →</b></Link></div> : null}
            <div className="two">
              <Panel title="Assignments" meta="UPCOMING & RECENT">
                {(b.assignments ?? []).length === 0 && <p className="small muted">Nothing set right now.</p>}
                {(b.assignments ?? []).map((a) => <div key={a.id} className="list-row"><span><b>{a.title}</b><br /><small className="muted">{a.subject} · due {dateTime(a.dueAt)}</small></span><Pill status={a.status} /></div>)}
              </Panel>
              <Panel title="Notices" meta="FROM SCHOOL">{h.notices.slice(0, 5).map((n) => <div key={n.id} className="notice"><b>{n.title}</b><small className="muted">{date(n.publishedAt)}</small></div>)}</Panel>
            </div>
          </div>
        ))}</>;
      }}</Q>
    </>
  );
}
