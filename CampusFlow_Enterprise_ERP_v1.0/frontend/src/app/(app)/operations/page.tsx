"use client";
import { useRouter, useSearchParams } from "next/navigation";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, dateTime, humanize, money } from "@/lib/format";
import { Banner, Metric, Modal, PageTitle, Panel, Pill, Progress, Table, Tabs } from "@/components/ui";
import { StudentLookup } from "@/components/student-lookup";
import type { StudentRow } from "../students/page";

type Hostels = { hostels: { id: string; name: string; genderPolicy: string; campus: string; warden?: string; capacity: number; occupied: number }[]; rooms: { id: string; hostelId: string; roomNo: string; floor: number; capacity: number; roomType: string; occupied: number }[] };
type HAlloc = { id: string; studentId: string; student: string; admissionNo: string; hostel: string; roomNo: string; bed: string; mealPlan: string; checkIn: string; status: string };
type Transport = { routes: { id: string; code: string; name: string; vehicle?: string; capacity: number; driver?: string; riders: number }[]; stops: { id: string; routeId: string; name: string; sequence: number; pickupTime: string; dropTime: string }[] };
type TAlloc = { id: string; studentId: string; student: string; route: string; routeName: string; stop: string; pickupTime: string; dropTime: string; vehicle?: string };
type Book = { id: string; isbn: string; title: string; author: string; category: string; copiesTotal: number; copiesAvailable: number; digital: boolean };
type Issue = { id: string; title: string; author: string; issuedOn: string; dueOn: string; returnedOn?: string; renewals: number; fine: number; borrower: string; borrowerType: string; daysOverdue: number };
type Activity = { id: string; name: string; category: string; fee: number; coordinator?: string; participants: number };
type Facilities = { assets: { id: string; tag: string; name: string; category: string; location: string; status: string }[]; requests: { id: string; title: string; location: string; priority: string; status: string; createdAt: string; asset?: string; reportedBy: string }[] };
type Case = { id: string; category: string; subject: string; status: string; restricted: boolean; createdAt: string; student?: string; raisedBy: string; details?: string };

export default function Operations() {
  const { can } = useAuth();
  const sp = useSearchParams();
  const router = useRouter();
  const tabs = [
    { key: "hostel", label: "Hostel", hidden: !can("hostel.manage") && !can("hostel.read") },
    { key: "transport", label: "Transport", hidden: !can("transport.manage") && !can("transport.read") },
    { key: "library", label: "Library", hidden: !can("library.manage") },
    { key: "activities", label: "Activities", hidden: !can("operations.manage") },
    { key: "facilities", label: "Facilities", hidden: !can("operations.manage") },
    { key: "cases", label: "Student support", hidden: !can("operations.manage") && !can("wellbeing.manage") },
  ];
  const first = tabs.find((t) => !t.hidden)?.key ?? "hostel";
  const tab = sp.get("tab") ?? first;
  return (
    <div className="page">
      <PageTitle title="Campus operations" intro="Hostel, transport, library, activities, facilities and student support. Each area is limited to the staff responsible for it." />
      <Tabs value={tab} onChange={(k) => router.replace(`/operations?tab=${k}`)} tabs={tabs} />
      {tab === "hostel" && <Hostel />}
      {tab === "transport" && <TransportTab />}
      {tab === "library" && <Library />}
      {tab === "activities" && <Activities />}
      {tab === "facilities" && <FacilitiesTab />}
      {tab === "cases" && <Cases />}
    </div>
  );
}

function Hostel() {
  const h = useGet<Hostels>("/operations/hostels");
  const a = useGet<HAlloc[]>("/operations/hostel-allocations");
  const [adding, setAdding] = useState(false);
  const vacate = useAction((id: string) => api.post(`/operations/hostel-allocations/${id}/vacate`), { success: "Bed vacated", invalidate: ["/operations/hostel"] });
  return (
    <>
      <div className="metrics">{h.data?.hostels.map((x) => <Metric key={x.id} label={x.name} value={`${x.occupied} / ${x.capacity}`} note={`${humanize(x.genderPolicy)} · warden ${x.warden ?? "—"}`} icon="⌂" tone="purple" />)}</div>
      <Panel title="Residents" actions={<button className="btn sm primary" onClick={() => setAdding(true)}>＋ Allocate bed</button>} pad={false}>
        <Table rows={a.data} cols={[
          { key: "student", label: "Student", render: (r) => <><b>{r.student}</b><br /><small className="muted mono">{r.admissionNo}</small></> },
          { key: "hostel", label: "Room", render: (r) => `${r.hostel} · ${r.roomNo}${r.bed}` }, { key: "mealPlan", label: "Meals", render: (r) => humanize(r.mealPlan) },
          { key: "checkIn", label: "Since", render: (r) => date(r.checkIn) }, { key: "status", label: "", render: (r) => <Pill status={r.status} /> },
          { key: "act", label: "", render: (r) => r.status === "ACTIVE" ? <button className="btn sm" onClick={() => vacate.mutate(r.id)}>Vacate</button> : null },
        ]} />
      </Panel>
      {adding && h.data && <AllocateBed h={h.data} onClose={() => { setAdding(false); a.refetch(); h.refetch(); }} />}
    </>
  );
}

function AllocateBed({ h, onClose }: { h: Hostels; onClose: () => void }) {
  const [st, setSt] = useState<StudentRow | null>(null);
  const [f, setF] = useState({ roomId: "", bed: "A", mealPlan: "VEG" });
  const go = useAction(() => api.post("/operations/hostel-allocations", { ...f, studentId: st!.id }), { success: "Bed allocated", onDone: onClose });
  return (
    <Modal open title="Allocate a hostel bed" onClose={onClose} footer={<button className="btn primary" disabled={!st || !f.roomId || go.isPending} onClick={() => go.mutate()}>Allocate</button>}>
      {!st ? <StudentLookup onPick={setSt} label="Student" /> : <div className="list-row"><b>{st.firstName} {st.lastName}</b><button className="btn sm" onClick={() => setSt(null)}>Change</button></div>}
      <div className="formgrid" style={{ marginTop: 8 }}>
        <div className="formfield full"><label htmlFor="h1">Room</label><select id="h1" value={f.roomId} onChange={(e) => setF({ ...f, roomId: e.target.value })}><option value="">Choose…</option>
          {h.rooms.filter((r) => r.occupied < r.capacity).map((r) => <option key={r.id} value={r.id}>{h.hostels.find((x) => x.id === r.hostelId)?.name} · Room {r.roomNo} ({r.capacity - r.occupied} free)</option>)}</select></div>
        <div className="formfield"><label htmlFor="h2">Bed</label><input id="h2" value={f.bed} onChange={(e) => setF({ ...f, bed: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="h3">Meal plan</label><select id="h3" value={f.mealPlan} onChange={(e) => setF({ ...f, mealPlan: e.target.value })}>{["VEG", "NON_VEG", "JAIN"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
      </div>
      {go.error && <Banner tone="danger">{go.error.message}</Banner>}
      <p className="tiny muted">The server checks the hostel&apos;s gender policy and room capacity. Hostel fees are allocated from the fee structure.</p>
    </Modal>
  );
}

function TransportTab() {
  const t = useGet<Transport>("/operations/transport");
  const a = useGet<TAlloc[]>("/operations/transport-allocations");
  const [adding, setAdding] = useState(false);
  return (
    <>
      <div className="grid3" style={{ marginBottom: 10 }}>
        {t.data?.routes.map((r) => (
          <Panel key={r.id} title={`${r.code} · ${r.name}`} meta={r.vehicle}>
            <div className="small">Driver: <b>{r.driver ?? "Not assigned"}</b></div>
            <div className="small" style={{ margin: "4px 0" }}>{r.riders} of {r.capacity} seats</div><Progress value={(r.riders / Math.max(1, r.capacity)) * 100} />
            {t.data!.stops.filter((s) => s.routeId === r.id).map((s) => <div key={s.id} className="list-row"><span>{s.sequence}. {s.name}</span><small>{s.pickupTime} / {s.dropTime}</small></div>)}
          </Panel>
        ))}
      </div>
      <Panel title="Riders" actions={<button className="btn sm primary" onClick={() => setAdding(true)}>＋ Assign route</button>} pad={false}>
        <Table rows={a.data} cols={[{ key: "student", label: "Student", render: (r) => <b>{r.student}</b> }, { key: "route", label: "Route", render: (r) => `${r.route} · ${r.routeName}` }, { key: "stop", label: "Stop" }, { key: "pickupTime", label: "Pick-up / drop", render: (r) => `${r.pickupTime} / ${r.dropTime}` }, { key: "vehicle", label: "Vehicle", render: (r) => r.vehicle ?? "—" }]} />
      </Panel>
      {adding && t.data && <AssignRoute t={t.data} onClose={() => { setAdding(false); a.refetch(); t.refetch(); }} />}
    </>
  );
}

function AssignRoute({ t, onClose }: { t: Transport; onClose: () => void }) {
  const [st, setSt] = useState<StudentRow | null>(null);
  const [routeId, setRoute] = useState("");
  const [stopId, setStop] = useState("");
  const go = useAction(() => api.post("/operations/transport-allocations", { studentId: st!.id, routeId, stopId }), { success: "Route assigned", onDone: onClose });
  return (
    <Modal open title="Assign a transport route" onClose={onClose} footer={<button className="btn primary" disabled={!st || !routeId || !stopId || go.isPending} onClick={() => go.mutate()}>Assign</button>}>
      {!st ? <StudentLookup onPick={setSt} label="Student" /> : <div className="list-row"><b>{st.firstName} {st.lastName}</b><button className="btn sm" onClick={() => setSt(null)}>Change</button></div>}
      <div className="formgrid" style={{ marginTop: 8 }}>
        <div className="formfield"><label htmlFor="t1">Route</label><select id="t1" value={routeId} onChange={(e) => { setRoute(e.target.value); setStop(""); }}><option value="">Choose…</option>{t.routes.map((r) => <option key={r.id} value={r.id} disabled={r.riders >= r.capacity}>{r.code} · {r.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="t2">Stop</label><select id="t2" value={stopId} onChange={(e) => setStop(e.target.value)}><option value="">Choose…</option>{t.stops.filter((s) => s.routeId === routeId).map((s) => <option key={s.id} value={s.id}>{s.name} ({s.pickupTime})</option>)}</select></div>
      </div>
      {go.error && <Banner tone="danger">{go.error.message}</Banner>}
    </Modal>
  );
}

function Library() {
  const [q, setQ] = useState("");
  const books = useGet<Book[]>("/operations/library/books");
  const issues = useGet<Issue[]>("/operations/library/issues", { openOnly: true });
  const [issuing, setIssuing] = useState<Book | null>(null);
  const ret = useAction((id: string) => api.post<{ fine?: number }>(`/operations/library/issues/${id}/return`), { success: (r) => r?.fine ? `Returned. Fine ${money(r.fine)} recorded.` : "Book returned", invalidate: ["/operations/library"] });
  const renew = useAction((id: string) => api.post(`/operations/library/issues/${id}/renew`), { success: "Renewed for 14 days", invalidate: ["/operations/library"] });
  const shown = (books.data ?? []).filter((b) => !q || `${b.title} ${b.author} ${b.isbn}`.toLowerCase().includes(q.toLowerCase()));
  return (
    <div className="grid2">
      <Panel title="Catalogue" actions={<input placeholder="Search title, author, ISBN" aria-label="Search catalogue" value={q} onChange={(e) => setQ(e.target.value)} />} pad={false}>
        <Table rows={shown} cols={[
          { key: "title", label: "Title", render: (b) => <><b>{b.title}</b><br /><small className="muted">{b.author} · {b.category}</small></> },
          { key: "copiesAvailable", label: "Available", num: true, render: (b) => `${b.copiesAvailable} / ${b.copiesTotal}` },
          { key: "act", label: "", render: (b) => <button className="btn sm" disabled={b.copiesAvailable === 0} onClick={() => setIssuing(b)}>Issue</button> },
        ]} />
      </Panel>
      <Panel title="On loan" meta="₹2 PER DAY AFTER DUE DATE" pad={false}>
        <Table rows={issues.data} empty="No books on loan." cols={[
          { key: "title", label: "Book", render: (i) => <><b>{i.title}</b><br /><small className="muted">{i.borrower} · {humanize(i.borrowerType)}</small></> },
          { key: "dueOn", label: "Due", render: (i) => <>{date(i.dueOn)}{i.daysOverdue > 0 && <><br /><span className="pill red">{i.daysOverdue} days late</span></>}</> },
          { key: "act", label: "", render: (i) => <span className="btn-row"><button className="btn sm" onClick={() => ret.mutate(i.id)}>Return</button><button className="btn sm" disabled={i.renewals >= 2 || i.daysOverdue > 0} onClick={() => renew.mutate(i.id)}>Renew</button></span> },
        ]} />
      </Panel>
      {issuing && <IssueBook b={issuing} onClose={() => { setIssuing(null); books.refetch(); issues.refetch(); }} />}
    </div>
  );
}

function IssueBook({ b, onClose }: { b: Book; onClose: () => void }) {
  const [st, setSt] = useState<StudentRow | null>(null);
  const [days, setDays] = useState(14);
  const go = useAction(() => api.post("/operations/library/issues", { bookId: b.id, studentId: st!.id, days }), { success: "Book issued", onDone: onClose });
  return (
    <Modal open title={`Issue “${b.title}”`} onClose={onClose} footer={<button className="btn primary" disabled={!st || go.isPending} onClick={() => go.mutate()}>Issue</button>}>
      {!st ? <StudentLookup onPick={setSt} label="Borrower" /> : <div className="list-row"><b>{st.firstName} {st.lastName}</b><button className="btn sm" onClick={() => setSt(null)}>Change</button></div>}
      <div className="formfield"><label htmlFor="d1">Loan period (days)</label><input id="d1" type="number" min={1} max={30} value={days} onChange={(e) => setDays(Number(e.target.value))} /></div>
      {go.error && <Banner tone="danger">{go.error.message}</Banner>}
      <p className="tiny muted">A borrower can hold at most three books at a time.</p>
    </Modal>
  );
}

function Activities() {
  const q = useGet<Activity[]>("/operations/activities");
  const [add, setAdd] = useState<Activity | null>(null);
  return (
    <>
      <Panel pad={false}><Table rows={q.data} cols={[
        { key: "name", label: "Activity", render: (a) => <b>{a.name}</b> }, { key: "category", label: "Type", render: (a) => humanize(a.category) },
        { key: "coordinator", label: "Coordinator", render: (a) => a.coordinator ?? "—" }, { key: "fee", label: "Fee", num: true, render: (a) => (a.fee ? money(a.fee) : "Free") },
        { key: "participants", label: "Participants", num: true }, { key: "act", label: "", render: (a) => <button className="btn sm" onClick={() => setAdd(a)}>＋ Participant</button> },
      ]} /></Panel>
      {add && <AddParticipant a={add} onClose={() => { setAdd(null); q.refetch(); }} />}
    </>
  );
}

function AddParticipant({ a, onClose }: { a: Activity; onClose: () => void }) {
  const [st, setSt] = useState<StudentRow | null>(null);
  const [achievement, setAch] = useState("");
  const go = useAction(() => api.post(`/operations/activities/${a.id}/participants`, { studentId: st!.id, achievement: achievement || null }), { success: "Participant added", onDone: onClose });
  return (
    <Modal open title={`Add to ${a.name}`} onClose={onClose} footer={<button className="btn primary" disabled={!st || go.isPending} onClick={() => go.mutate()}>Add</button>}>
      {!st ? <StudentLookup onPick={setSt} label="Student" /> : <div className="list-row"><b>{st.firstName} {st.lastName}</b><button className="btn sm" onClick={() => setSt(null)}>Change</button></div>}
      <div className="formfield full"><label htmlFor="ac">Achievement (optional)</label><input id="ac" value={achievement} onChange={(e) => setAch(e.target.value)} placeholder="e.g. First place, inter-school debate" /></div>
    </Modal>
  );
}

function FacilitiesTab() {
  const q = useGet<Facilities>("/operations/facilities");
  const [adding, setAdding] = useState(false);
  const status = useAction((v: { id: string; status: string }) => api.post(`/operations/maintenance/${v.id}/status`, { status: v.status }), { success: "Status updated", invalidate: ["/operations/facilities"] });
  return (
    <div className="grid2">
      <Panel title="Maintenance requests" actions={<button className="btn sm primary" onClick={() => setAdding(true)}>＋ Report an issue</button>} pad={false}>
        <Table rows={q.data?.requests} cols={[
          { key: "title", label: "Issue", render: (r) => <><b>{r.title}</b><br /><small className="muted">{r.location}{r.asset ? ` · ${r.asset}` : ""} · {r.reportedBy} · {dateTime(r.createdAt)}</small></> },
          { key: "priority", label: "Priority", render: (r) => <span className={`pill ${r.priority === "HIGH" || r.priority === "URGENT" ? "red" : "grey"}`}>{humanize(r.priority)}</span> },
          { key: "status", label: "Status", render: (r) => <select aria-label="Status" value={r.status} onChange={(e) => status.mutate({ id: r.id, status: e.target.value })}>{["OPEN", "ASSIGNED", "RESOLVED", "CLOSED"].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}</select> },
        ]} />
      </Panel>
      <Panel title="Assets" pad={false}><Table rows={q.data?.assets} cols={[{ key: "tag", label: "Tag", render: (a) => <span className="mono">{a.tag}</span> }, { key: "name", label: "Asset", render: (a) => <>{a.name}<br /><small className="muted">{a.category} · {a.location}</small></> }, { key: "status", label: "", render: (a) => <Pill status={a.status} /> }]} /></Panel>
      {adding && <Report assets={q.data?.assets ?? []} onClose={() => { setAdding(false); q.refetch(); }} />}
    </div>
  );
}

function Report({ assets, onClose }: { assets: Facilities["assets"]; onClose: () => void }) {
  const [f, setF] = useState({ title: "", location: "", priority: "MEDIUM", assetId: "" });
  const go = useAction(() => api.post("/operations/maintenance", { ...f, assetId: f.assetId || null }), { success: "Issue reported", onDone: onClose });
  return (
    <Modal open title="Report a maintenance issue" onClose={onClose} footer={<button className="btn primary" disabled={!f.title || !f.location || go.isPending} onClick={() => go.mutate()}>Report</button>}>
      <div className="formgrid">
        <div className="formfield full"><label htmlFor="r1">What is wrong?</label><input id="r1" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="r2">Location</label><input id="r2" value={f.location} onChange={(e) => setF({ ...f, location: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="r3">Priority</label><select id="r3" value={f.priority} onChange={(e) => setF({ ...f, priority: e.target.value })}>{["LOW", "MEDIUM", "HIGH", "URGENT"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
        <div className="formfield full"><label htmlFor="r4">Asset (optional)</label><select id="r4" value={f.assetId} onChange={(e) => setF({ ...f, assetId: e.target.value })}><option value="">None</option>{assets.map((a) => <option key={a.id} value={a.id}>{a.tag} · {a.name}</option>)}</select></div>
      </div>
    </Modal>
  );
}

function Cases() {
  const { can } = useAuth();
  const q = useGet<Case[]>("/operations/cases");
  const upd = useAction((v: { id: string; status: string }) => api.post(`/operations/cases/${v.id}`, { status: v.status }), { success: "Case updated", invalidate: ["/operations/cases"] });
  return (
    <>
      <Banner tone="info">Counselling, anti-ragging and grievance cases are restricted: only wellbeing staff can see them, details are encrypted, and every view is audited.{can("wellbeing.manage") ? "" : " Restricted cases are hidden from your role."}</Banner>
      <Panel pad={false}><Table rows={q.data} empty="No open cases." cols={[
        { key: "subject", label: "Case", render: (c) => <><b>{c.subject}</b>{c.restricted && <span className="pill maroon" style={{ marginLeft: 4 }}>Restricted</span>}<br /><small className="muted">{c.details}</small></> },
        { key: "category", label: "Category", render: (c) => humanize(c.category) }, { key: "student", label: "Student", render: (c) => c.student ?? "—" },
        { key: "raisedBy", label: "Raised by", render: (c) => <>{c.raisedBy}<br /><small className="muted">{date(c.createdAt)}</small></> },
        { key: "status", label: "Status", render: (c) => <select aria-label="Status" value={c.status} onChange={(e) => upd.mutate({ id: c.id, status: e.target.value })}>{["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"].map((s) => <option key={s} value={s}>{humanize(s)}</option>)}</select> },
      ]} /></Panel>
    </>
  );
}
