"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize } from "@/lib/format";
import { Modal, PageTitle, Panel, Table, Tabs } from "@/components/ui";
import { Security } from "@/components/security";

type Inst = { id: string; code: string; name: string; legalName?: string; type: string; address?: string; city?: string; state?: string; phone?: string; email?: string; website?: string; brandColor?: string; timezone: string; currency: string; settings: Record<string, unknown>; planName?: string; features: string[];
  campuses: { id: string; code: string; name: string; address?: string; latitude?: number; longitude?: number }[]; academicYears: { id: string; name: string; startDate: string; endDate: string; isCurrent: boolean }[]; departments: { id: string; code: string; name: string }[] };

export default function Settings() {
  const q = useGet<Inst>("/institution");
  const [tab, setTab] = useState("profile");
  return (
    <div className="page">
      <PageTitle title="Institution settings" intro="Profile, campuses, academic years and departments, plus your own account security." />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "profile", label: "Profile" }, { key: "campuses", label: "Campuses & departments" }, { key: "years", label: "Academic years" }, { key: "security", label: "My security" }]} />
      {q.data && tab === "profile" && <Profile i={q.data} onSaved={() => q.refetch()} />}
      {q.data && tab === "campuses" && <Campuses i={q.data} onSaved={() => q.refetch()} />}
      {q.data && tab === "years" && <Panel pad={false}><Table rows={q.data.academicYears} cols={[{ key: "name", label: "Year", render: (y) => <b>{y.name}</b> }, { key: "startDate", label: "Starts", render: (y) => date(y.startDate) }, { key: "endDate", label: "Ends", render: (y) => date(y.endDate) }, { key: "isCurrent", label: "", render: (y) => (y.isCurrent ? <span className="pill green">Current</span> : null) }]} /></Panel>}
      {tab === "security" && <Security />}
    </div>
  );
}

function Profile({ i, onSaved }: { i: Inst; onSaved: () => void }) {
  const [f, setF] = useState({ name: i.name, legalName: i.legalName ?? "", address: i.address ?? "", city: i.city ?? "", state: i.state ?? "", phone: i.phone ?? "", email: i.email ?? "", website: i.website ?? "", brandColor: i.brandColor ?? "#762D45" });
  const save = useAction(() => api.put("/institution", f), { success: "Profile saved", onDone: onSaved });
  const t = (k: keyof typeof f, l: string) => <div className="formfield"><label htmlFor={`p-${k}`}>{l}</label><input id={`p-${k}`} value={f[k]} onChange={(e) => setF({ ...f, [k]: e.target.value })} /></div>;
  return (
    <div className="grid2" style={{ gridTemplateColumns: "1.4fr 1fr" }}>
      <Panel title="Institution profile" actions={<button className="btn sm primary" disabled={!f.name || save.isPending} onClick={() => save.mutate()}>Save</button>}>
        <div className="formgrid">{t("name", "Name")}{t("legalName", "Legal name")}{t("address", "Address")}{t("city", "City")}{t("state", "State")}{t("phone", "Phone")}{t("email", "Email")}{t("website", "Website")}
          <div className="formfield"><label htmlFor="p-c">Brand colour</label><input id="p-c" type="color" value={f.brandColor} onChange={(e) => setF({ ...f, brandColor: e.target.value })} /></div></div>
      </Panel>
      <Panel title="Subscription & features"><dl className="kv"><dt>Code</dt><dd className="mono">{i.code}</dd><dt>Type</dt><dd>{humanize(i.type)}</dd><dt>Plan</dt><dd>{i.planName ?? "—"}</dd><dt>Time zone</dt><dd>{i.timezone}</dd><dt>Currency</dt><dd>{i.currency}</dd></dl>
        <div className="btn-row" style={{ flexWrap: "wrap" }}>{i.features.map((x) => <span key={x} className="pill blue">{humanize(x)}</span>)}</div></Panel>
    </div>
  );
}

function Campuses({ i, onSaved }: { i: Inst; onSaved: () => void }) {
  const [modal, setModal] = useState<"" | "campus" | "dept">("");
  const [c, setC] = useState({ code: "", name: "", address: "", latitude: "", longitude: "" });
  const [d, setD] = useState({ code: "", name: "", campusId: "" });
  const addC = useAction(() => api.post("/institution/campuses", { ...c, latitude: c.latitude ? Number(c.latitude) : null, longitude: c.longitude ? Number(c.longitude) : null }), { success: "Campus added", onDone: () => { setModal(""); onSaved(); } });
  const addD = useAction(() => api.post("/institution/departments", { ...d, campusId: d.campusId || null }), { success: "Department added", onDone: () => { setModal(""); onSaved(); } });
  return (
    <div className="grid2">
      <Panel title="Campuses" actions={<button className="btn sm" onClick={() => setModal("campus")}>＋ Campus</button>} pad={false}><Table rows={i.campuses} cols={[{ key: "code", label: "Code" }, { key: "name", label: "Campus", render: (x) => <><b>{x.name}</b><br /><small className="muted">{x.address}</small></> }, { key: "lat", label: "Location", render: (x) => (x.latitude ? <span className="mono tiny">{x.latitude}, {x.longitude}</span> : "—") }]} /></Panel>
      <Panel title="Departments" actions={<button className="btn sm" onClick={() => setModal("dept")}>＋ Department</button>} pad={false}><Table rows={i.departments} cols={[{ key: "code", label: "Code" }, { key: "name", label: "Department" }]} /></Panel>
      {modal === "campus" && <Modal open title="Add a campus" onClose={() => setModal("")} footer={<button className="btn primary" disabled={!c.code || !c.name || addC.isPending} onClick={() => addC.mutate()}>Add</button>}>
        <div className="formgrid">{(["code", "name", "address", "latitude", "longitude"] as const).map((k) => <div key={k} className="formfield"><label htmlFor={`c-${k}`}>{humanize(k)}</label><input id={`c-${k}`} value={c[k]} onChange={(e) => setC({ ...c, [k]: e.target.value })} /></div>)}</div></Modal>}
      {modal === "dept" && <Modal open title="Add a department" onClose={() => setModal("")} footer={<button className="btn primary" disabled={!d.code || !d.name || addD.isPending} onClick={() => addD.mutate()}>Add</button>}>
        <div className="formgrid"><div className="formfield"><label htmlFor="d1">Code</label><input id="d1" value={d.code} onChange={(e) => setD({ ...d, code: e.target.value })} /></div><div className="formfield"><label htmlFor="d2">Name</label><input id="d2" value={d.name} onChange={(e) => setD({ ...d, name: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="d3">Campus</label><select id="d3" value={d.campusId} onChange={(e) => setD({ ...d, campusId: e.target.value })}><option value="">All campuses</option>{i.campuses.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select></div></div></Modal>}
    </div>
  );
}

