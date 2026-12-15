"use client";
import { Empty } from "./ui";

export type Slot = { id: string; day: number; period: number; start: string; end: string; room?: string; subject: string; teacher: string; section: string; sectionId: string };
const DAYS = ["", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

/** Week grid: rows are periods, columns are days. `show` chooses whether a cell names the teacher or the class. */
export function Timetable({ slots, show = "teacher", highlightToday = true }: { slots: Slot[]; show?: "teacher" | "section"; highlightToday?: boolean }) {
  if (slots.length === 0) return <Empty title="No timetable published yet" />;
  const days = [...new Set(slots.map((s) => s.day))].sort();
  const periods = [...new Set(slots.map((s) => s.period))].sort((a, b) => a - b);
  const today = ((new Date().getDay() + 6) % 7) + 1;
  return (
    <div className="tablebox">
      <table className="tt">
        <thead><tr><th>Period</th>{days.map((d) => <th key={d} style={highlightToday && d === today ? { background: "var(--blue2)", color: "var(--blue)" } : undefined}>{DAYS[d]}</th>)}</tr></thead>
        <tbody>
          {periods.map((p) => {
            const any = slots.find((s) => s.period === p);
            return (
              <tr key={p}>
                <th>P{p}<br /><small className="muted">{any?.start}–{any?.end}</small></th>
                {days.map((d) => {
                  const s = slots.find((x) => x.day === d && x.period === p);
                  return <td key={d}>{s ? <><b>{s.subject}</b><small className="muted">{show === "teacher" ? s.teacher : s.section}{s.room ? ` · ${s.room}` : ""}</small></> : <span className="muted">—</span>}</td>;
                })}
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
