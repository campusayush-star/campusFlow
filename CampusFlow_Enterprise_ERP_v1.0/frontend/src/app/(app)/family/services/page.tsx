"use client";
import { useGet } from "@/lib/query";
import { date, humanize } from "@/lib/format";
import { Empty, Panel } from "@/components/ui";
import { ChildBar, WithChild } from "@/components/family";

type H = { id: string; studentId: string; hostel: string; roomNo: string; bed: string; mealPlan: string; checkIn: string; status: string };
type T = { id: string; studentId: string; route: string; routeName: string; stop: string; pickupTime: string; dropTime: string; vehicle?: string };

export default function Services() {
  const h = useGet<H[]>("/operations/hostel-allocations");
  const t = useGet<T[]>("/operations/transport-allocations");
  return (
    <div className="page">
      <ChildBar title="Campus services" intro="Hostel accommodation and school transport." />
      <WithChild>{(c) => {
        const hh = h.data?.find((x) => x.studentId === c.id && x.status === "ACTIVE");
        const tt = t.data?.find((x) => x.studentId === c.id);
        return (
          <div className="grid2">
            <Panel title="Hostel & accommodation">{hh ? <div className="pagegrid">
              <div className="info-card"><small>Hostel</small><b>{hh.hostel}</b><p>Since {date(hh.checkIn)}</p></div>
              <div className="info-card"><small>Room & bed</small><b>{hh.roomNo} · {hh.bed}</b><p>Shared room</p></div>
              <div className="info-card"><small>Meal plan</small><b>{humanize(hh.mealPlan)}</b><p>Change through the warden</p></div></div> : <Empty title="Not a hostel resident" />}</Panel>
            <Panel title="Transport">{tt ? <div className="pagegrid">
              <div className="info-card"><small>Route</small><b>{tt.route}</b><p>{tt.routeName}</p></div>
              <div className="info-card"><small>Stop</small><b>{tt.stop}</b><p>Pick-up {tt.pickupTime} · drop {tt.dropTime}</p></div>
              <div className="info-card"><small>Vehicle</small><b className="mono" style={{ fontSize: 14 }}>{tt.vehicle ?? "—"}</b><p>Live tracking is not part of this release</p></div></div> : <Empty title="Not using school transport" />}</Panel>
          </div>
        );
      }}</WithChild>
    </div>
  );
}
