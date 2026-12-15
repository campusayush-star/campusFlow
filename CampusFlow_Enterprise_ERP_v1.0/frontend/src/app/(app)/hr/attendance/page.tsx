"use client";
import { useEffect, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { humanize, time, today } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Table, Tabs } from "@/components/ui";
import type { Ref } from "../page";

type Row = { id: string; code: string; name: string; category: string; department?: string; status?: string; method?: string; checkIn?: string; checkOut?: string; lateMinutes?: number; overtimeMinutes?: number; approval?: string; distance?: number; remarks?: string; recordId?: string };
type Reg = { rows: Row[]; counts: Record<string, number>; date: string };
type Fence = { id: string; name: string; latitude: number; longitude: number; radius: number; active: boolean; campus: string };

export default function StaffAttendance() {
  const [day, setDay] = useState(today());
  const [tab, setTab] = useState("register");
  const reg = useGet<Reg>("/hr/attendance/register", { date: day });
  const fences = useGet<Fence[]>("/hr/geofences");
  const [qr, setQr] = useState(false);
  const decide = useAction((v: { id: string; approve: boolean }) => api.post(`/hr/attendance/${v.id}/decision`, { approve: v.approve }), { success: "Decision recorded", invalidate: ["/hr/attendance"] });
  const pending = (reg.data?.rows ?? []).filter((r) => r.approval === "PENDING");
  return (
    <div className="page">
      <PageTitle title="Staff attendance" intro="Check-ins by geofence, rotating campus QR, or manual entry. Manual and out-of-boundary check-ins wait for approval. Face verification is optional, consent-based and never decides attendance on its own." actions={<button className="btn primary" onClick={() => setQr(true)}>Show check-in QR</button>} />
      <div className="toolbar"><div className="filters"><input type="date" aria-label="Date" value={day} max={today()} onChange={(e) => setDay(e.target.value)} /></div>
        <div className="btn-row">{Object.entries(reg.data?.counts ?? {}).map(([k, v]) => <Pill key={k} status={k} label={`${humanize(k)} ${v}`} />)}</div></div>
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "register", label: "Daily register" }, { key: "approvals", label: `Needs approval (${pending.length})` }, { key: "fences", label: "Geofences" }]} />
      {tab !== "fences" && <Panel pad={false}>
        <Table rows={tab === "register" ? reg.data?.rows : pending} empty="Nothing here." cols={[
          { key: "name", label: "Employee", render: (r) => <><b>{r.name}</b><br /><small className="muted">{r.code} · {humanize(r.category)}</small></> },
          { key: "checkIn", label: "In / out", render: (r) => r.checkIn ? `${r.checkIn}${r.checkOut ? ` → ${r.checkOut}` : ""}` : "—" },
          { key: "method", label: "Method", render: (r) => r.method ? <>{humanize(r.method)}{r.distance != null && <small className="muted"> · {r.distance} m</small>}</> : "—" },
          { key: "lateMinutes", label: "Late", num: true, render: (r) => (r.lateMinutes ? `${r.lateMinutes} min` : "") },
          { key: "status", label: "Status", render: (r) => <Pill status={r.status ?? "NOT_MARKED"} /> },
          { key: "approval", label: "Approval", render: (r) => r.approval ? <><Pill status={r.approval} />{r.remarks && <><br /><small className="muted">{r.remarks}</small></>}</> : null },
          { key: "act", label: "", render: (r) => r.approval === "PENDING" && r.recordId ? <span className="btn-row"><button className="btn sm green" onClick={() => decide.mutate({ id: r.recordId!, approve: true })}>Approve</button><button className="btn sm danger" onClick={() => decide.mutate({ id: r.recordId!, approve: false })}>Reject</button></span> : null },
        ]} />
      </Panel>}
      {tab === "fences" && <Fences fences={fences.data ?? []} onSaved={() => fences.refetch()} />}
      {qr && <QrModal onClose={() => setQr(false)} />}
    </div>
  );
}

function QrModal({ onClose }: { onClose: () => void }) {
  const ref = useGet<Ref>("/hr/reference");
  const [campusId, setCampus] = useState("");
  const [tok, setTok] = useState<{ token: string; validUntil: string; qrDataUrl: string } | null>(null);
  const [left, setLeft] = useState(0);
  useEffect(() => { if (!campusId && ref.data?.campuses[0]) setCampus(ref.data.campuses[0].id); }, [ref.data, campusId]);
  useEffect(() => {
    if (!campusId) return;
    let alive = true;
    const issue = async () => { try { const t = await api.post<{ token: string; validUntil: string; qrDataUrl: string }>("/hr/attendance/qr", { campusId }); if (alive) setTok(t); } catch { /* shown by state */ } };
    issue();
    const r = setInterval(issue, 110_000);
    return () => { alive = false; clearInterval(r); };
  }, [campusId]);
  useEffect(() => { const t = setInterval(() => setLeft(tok ? Math.max(0, Math.round((new Date(tok.validUntil).getTime() - Date.now()) / 1000)) : 0), 1000); return () => clearInterval(t); }, [tok]);
  return (
    <Modal open title="Campus check-in QR" onClose={onClose}>
      <select aria-label="Campus" value={campusId} onChange={(e) => setCampus(e.target.value)}>{ref.data?.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select>
      <div className="qrbox" style={{ marginTop: 10 }}>{tok ? /* eslint-disable-next-line @next/next/no-img-element */ <img className="qr-img" src={tok.qrDataUrl} alt="Staff check-in QR code" width={220} height={220} /> : "Generating…"}</div>
      <p className="small" style={{ textAlign: "center" }}>Staff scan this from <b>My work → Check-in</b>. It refreshes automatically; this code expires in {left}s. Only its hash is stored.</p>
      <p className="tiny muted" style={{ textAlign: "center" }}>Code for manual entry: <span className="mono">{tok?.token}</span></p>
    </Modal>
  );
}

function Fences({ fences, onSaved }: { fences: Fence[]; onSaved: () => void }) {
  const ref = useGet<Ref>("/hr/reference");
  const [f, setF] = useState({ campusId: "", name: "", latitude: "", longitude: "", radius: "200" });
  const save = useAction(() => api.post("/hr/geofences", f), { success: "Geofence saved", onDone: onSaved });
  return (
    <div className="grid2">
      <Panel title="Campus boundaries" pad={false}><Table rows={fences} cols={[
        { key: "name", label: "Geofence", render: (g) => <><b>{g.name}</b><br /><small className="muted">{g.campus}</small></> },
        { key: "latitude", label: "Centre", render: (g) => <span className="mono tiny">{g.latitude}, {g.longitude}</span> }, { key: "radius", label: "Radius", num: true, render: (g) => `${g.radius} m` },
        { key: "active", label: "", render: (g) => <Pill status={g.active ? "ACTIVE" : "INACTIVE"} /> },
      ]} /></Panel>
      <Panel title="Add or update a geofence">
        <div className="formgrid">
          <div className="formfield"><label htmlFor="g1">Campus</label><select id="g1" value={f.campusId} onChange={(e) => setF({ ...f, campusId: e.target.value })}><option value="">Choose…</option>{ref.data?.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
          <div className="formfield"><label htmlFor="g2">Name</label><input id="g2" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="g3">Latitude</label><input id="g3" value={f.latitude} onChange={(e) => setF({ ...f, latitude: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="g4">Longitude</label><input id="g4" value={f.longitude} onChange={(e) => setF({ ...f, longitude: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="g5">Radius (m)</label><input id="g5" type="number" value={f.radius} onChange={(e) => setF({ ...f, radius: e.target.value })} /></div>
        </div>
        <button className="btn primary" disabled={!f.campusId || !f.name || !f.latitude || !f.longitude || save.isPending} onClick={() => save.mutate()}>Save geofence</button>
        <Banner tone="info">Location is captured only at the moment of check-in, with the employee&apos;s permission. CampusFlow does not track location in the background.</Banner>
      </Panel>
    </div>
  );
}
