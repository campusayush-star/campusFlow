"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize } from "@/lib/format";
import { Banner, Metric, PageTitle, Panel, Pill, Q, Table } from "@/components/ui";

type Mine = { shift?: { start: string; end: string; grace: number; weeklyOffs: string }; counts: Record<string, number>; today: { checkedIn: boolean; checkedOut: boolean; status: string; checkIn?: string; checkOut?: string; approval?: string }; records: { date: string; checkIn?: string; checkOut?: string; method?: string; status: string; lateMinutes?: number; approval?: string; distance?: number }[] };

export default function MyAttendance() {
  const q = useGet<Mine>("/hr/attendance/me");
  const [locating, setLocating] = useState(false);
  const [geoErr, setGeoErr] = useState<string | null>(null);
  const [qr, setQr] = useState("");
  const [remarks, setRemarks] = useState("");
  const checkIn = useAction((body: Record<string, unknown>) => api.post<{ status: string; approval?: string; message?: string }>("/hr/attendance/check-in", body),
    { success: (r) => r.message ?? (r.approval === "PENDING" ? "Check-in recorded and sent for approval" : "Checked in"), invalidate: ["/hr/attendance", "/dashboard"] });
  const checkOut = useAction(() => api.post("/hr/attendance/check-out", {}), { success: "Checked out", invalidate: ["/hr/attendance"] });
  const geo = () => {
    setGeoErr(null);
    if (!navigator.geolocation) { setGeoErr("This browser cannot share location. Use the campus QR or a manual check-in."); return; }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (p) => { setLocating(false); checkIn.mutate({ method: "GEOFENCE", latitude: p.coords.latitude, longitude: p.coords.longitude, accuracyMetres: p.coords.accuracy }); },
      (e) => { setLocating(false); setGeoErr(e.code === 1 ? "Location permission was declined. You can use the campus QR or a manual check-in instead." : "Could not get your location. Try again or use the campus QR."); },
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 });
  };
  return (
    <div className="page">
      <PageTitle title="Attendance & check-in" intro="Check in when you arrive on campus. Your location is read once, only when you press the button, and only to confirm you are within the campus boundary." />
      <Q q={q}>{(m) => (
        <>
          <div className="metrics">
            <Metric label="Today" value={humanize(m.today.status)} note={m.today.checkIn ? `In ${m.today.checkIn}${m.today.checkOut ? ` · out ${m.today.checkOut}` : ""}` : m.shift ? `Shift ${m.shift.start}–${m.shift.end}` : ""} icon="◷" tone={m.today.checkedIn ? "green" : "maroon"} />
            <Metric label="Present this month" value={(m.counts.PRESENT ?? 0) + (m.counts.LATE ?? 0)} note={`${m.counts.LATE ?? 0} late`} icon="✓" tone="blue" />
            <Metric label="Leave this month" value={m.counts.ON_LEAVE ?? 0} icon="☼" tone="purple" />
            <Metric label="Grace period" value={m.shift ? `${m.shift.grace} min` : "—"} note={m.shift ? `Weekly off: ${m.shift.weeklyOffs}` : ""} icon="⏱" tone="yellow" />
          </div>
          {!m.today.checkedIn ? (
            <div className="grid3">
              <Panel title="Location check-in" meta="RECOMMENDED"><p className="small">Confirms you are inside the campus boundary.</p><button className="btn primary full" disabled={locating || checkIn.isPending} onClick={geo}>{locating ? "Getting location…" : "Check in with location"}</button>{geoErr && <Banner tone="warn">{geoErr}</Banner>}</Panel>
              <Panel title="Campus QR"><p className="small">Enter the code shown on the campus check-in screen.</p><input aria-label="QR code" value={qr} onChange={(e) => setQr(e.target.value.trim())} style={{ width: "100%", marginBottom: 6 }} /><button className="btn full" disabled={!qr || checkIn.isPending} onClick={() => checkIn.mutate({ method: "QR", qrToken: qr })}>Check in with QR</button></Panel>
              <Panel title="Manual request"><p className="small">If neither works, request a manual check-in. HR must approve it.</p><input aria-label="Reason" placeholder="Reason" value={remarks} onChange={(e) => setRemarks(e.target.value)} style={{ width: "100%", marginBottom: 6 }} /><button className="btn full" disabled={!remarks.trim() || checkIn.isPending} onClick={() => checkIn.mutate({ method: "MANUAL", remarks })}>Request manual check-in</button></Panel>
            </div>
          ) : !m.today.checkedOut ? (
            <Panel title="You are checked in"><p className="small">Checked in at {m.today.checkIn}{m.today.approval === "PENDING" ? " (waiting for approval)" : ""}.</p><button className="btn primary" disabled={checkOut.isPending} onClick={() => checkOut.mutate()}>Check out</button></Panel>
          ) : <Banner tone="ok">You checked in at {m.today.checkIn} and out at {m.today.checkOut}. Have a good evening.</Banner>}
          {checkIn.error && <Banner tone="danger">{checkIn.error.message}</Banner>}
          <Banner tone="info">Facial verification is optional and not enabled for your institution. It would never be required, and a failed match would never mark you absent on its own.</Banner>
          <Panel title="This month" pad={false}><Table rows={m.records} rowKey={(r) => r.date} cols={[
            { key: "date", label: "Date", render: (r) => date(r.date) }, { key: "checkIn", label: "In / out", render: (r) => `${r.checkIn ?? "—"}${r.checkOut ? ` → ${r.checkOut}` : ""}` },
            { key: "method", label: "Method", render: (r) => (r.method ? humanize(r.method) : "—") }, { key: "status", label: "Status", render: (r) => <Pill status={r.status} /> },
            { key: "approval", label: "Approval", render: (r) => (r.approval && r.approval !== "AUTO" ? <Pill status={r.approval} /> : null) },
          ]} /></Panel>
        </>
      )}</Q>
    </div>
  );
}
