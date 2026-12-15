"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { dateTime, humanize } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Table, Tabs } from "@/components/ui";

type Notice = { id: string; title: string; body: string; audience: string; publishedAt: string; author?: string };
type Delivery = { id: string; channel: string; recipient: string; address?: string; subject?: string; category: string; status: string; attempts: number; lastError?: string; createdAt: string; sentAt?: string; workflow?: string };
type Channel = { id: string; channel: string; provider: string; enabled: boolean; sandbox: boolean; quietStart?: string; quietEnd?: string; senderId?: string };

export default function Communication() {
  const { can } = useAuth();
  const [tab, setTab] = useState(can("automation.manage") ? "deliveries" : "notices");
  return (
    <div className="page">
      <PageTitle title="Messages" intro="Notices to your community, the delivery log for every message, and channel settings. SMS, WhatsApp and push run through sandbox adapters until real provider credentials are configured." />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "notices", label: "Notices" }, { key: "deliveries", label: "Delivery log", hidden: !can("automation.manage") }, { key: "channels", label: "Channels", hidden: !can("automation.manage") }]} />
      {tab === "notices" && <Notices />}
      {tab === "deliveries" && <Deliveries />}
      {tab === "channels" && <Channels />}
    </div>
  );
}

function Notices() {
  const { can } = useAuth();
  const q = useGet<Notice[]>("/communication/notices");
  const [open, setOpen] = useState(false);
  return (
    <>
      <Panel title="Published notices" actions={can("communication.send") && <button className="btn sm primary" onClick={() => setOpen(true)}>＋ New notice</button>}>
        {q.data?.map((n) => <div key={n.id} className="notice"><time>{dateTime(n.publishedAt)}</time><b>{n.title}</b><p>{n.body}</p><small className="muted">To {humanize(n.audience).toLowerCase()} · {n.author}</small></div>)}
        {q.data?.length === 0 && <p className="small muted">No notices yet.</p>}
      </Panel>
      {open && <NewNotice onClose={() => { setOpen(false); q.refetch(); }} />}
    </>
  );
}

function NewNotice({ onClose }: { onClose: () => void }) {
  const [f, setF] = useState({ title: "", body: "", audience: "ALL" });
  const go = useAction(() => api.post("/communication/notices", f), { success: "Notice published", onDone: onClose });
  return (
    <Modal open title="Publish a notice" onClose={onClose} footer={<button className="btn primary" disabled={!f.title.trim() || !f.body.trim() || go.isPending} onClick={() => go.mutate()}>Publish</button>}>
      <div className="formfield full"><label htmlFor="n1">Title</label><input id="n1" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
      <div className="formfield full"><label htmlFor="n2">Message</label><textarea id="n2" rows={5} value={f.body} onChange={(e) => setF({ ...f, body: e.target.value })} /></div>
      <div className="formfield"><label htmlFor="n3">Audience</label><select id="n3" value={f.audience} onChange={(e) => setF({ ...f, audience: e.target.value })}>{["ALL", "STAFF", "STUDENTS", "PARENTS"].map((a) => <option key={a} value={a}>{humanize(a)}</option>)}</select></div>
      <p className="tiny muted">Notices appear in the portal. If the “Notice published” workflow is on, recipients are also notified on their consented channels.</p>
    </Modal>
  );
}

function Deliveries() {
  const [status, setStatus] = useState("");
  const [channel, setChannel] = useState("");
  const q = useGet<Delivery[]>("/communication/deliveries", { status, channel });
  const retry = useAction((id: string) => api.post(`/communication/deliveries/${id}/retry`), { success: "Queued for another attempt", invalidate: ["/communication/deliveries"] });
  const dispatch = useAction(() => api.post<{ dispatched?: number }>("/communication/dispatch-now"), { success: "Dispatcher ran", invalidate: ["/communication"] });
  return (
    <>
      <div className="toolbar"><div className="filters">
        <select aria-label="Status" value={status} onChange={(e) => setStatus(e.target.value)}>{["", "QUEUED", "SENT", "DEFERRED", "FAILED", "SUPPRESSED"].map((s) => <option key={s} value={s}>{s ? humanize(s) : "All statuses"}</option>)}</select>
        <select aria-label="Channel" value={channel} onChange={(e) => setChannel(e.target.value)}>{["", "IN_APP", "EMAIL", "SMS", "WHATSAPP", "PUSH"].map((s) => <option key={s} value={s}>{s ? humanize(s) : "All channels"}</option>)}</select>
      </div><button className="btn" disabled={dispatch.isPending} onClick={() => dispatch.mutate()}>Send queued now</button></div>
      <Panel pad={false}><Table rows={q.data} empty="No messages match." cols={[
        { key: "createdAt", label: "Queued", render: (d) => dateTime(d.createdAt) },
        { key: "recipient", label: "Recipient", render: (d) => <><b>{d.recipient}</b><br /><small className="muted">{d.address ?? "no address"}</small></> },
        { key: "subject", label: "Message", render: (d) => <>{d.subject ?? humanize(d.category)}<br /><small className="muted">{d.workflow ?? "Direct"}</small></> },
        { key: "channel", label: "Channel", render: (d) => humanize(d.channel) },
        { key: "status", label: "Status", render: (d) => <><Pill status={d.status} />{d.attempts > 1 && <small className="muted"> · {d.attempts} tries</small>}{d.lastError && <><br /><small className="muted">{d.lastError}</small></>}</> },
        { key: "act", label: "", render: (d) => ["FAILED", "DEFERRED"].includes(d.status) ? <button className="btn sm" onClick={() => retry.mutate(d.id)}>Retry</button> : null },
      ]} /></Panel>
    </>
  );
}

function Channels() {
  const q = useGet<Channel[]>("/communication/channels");
  const save = useAction((c: Channel) => api.put(`/communication/channels/${c.id}`, c), { success: "Channel saved", invalidate: ["/communication/channels"] });
  const [draft, setDraft] = useState<Record<string, Channel>>({});
  const val = (c: Channel) => draft[c.id] ?? c;
  return (
    <>
      <Banner tone="info">Sandbox channels record the message and simulate delivery without contacting a provider. Connect real providers in Integrations; credentials are read from server environment variables, never stored here.</Banner>
      <Panel pad={false}><Table rows={q.data} cols={[
        { key: "channel", label: "Channel", render: (c) => <><b>{humanize(c.channel)}</b><br /><small className="muted">{c.provider}{c.sandbox ? " · sandbox" : " · live"}</small></> },
        { key: "enabled", label: "Enabled", render: (c) => <input type="checkbox" aria-label={`Enable ${c.channel}`} checked={val(c).enabled} onChange={(e) => setDraft({ ...draft, [c.id]: { ...val(c), enabled: e.target.checked } })} /> },
        { key: "quiet", label: "Quiet hours", render: (c) => <span className="btn-row"><input type="time" aria-label="Quiet hours start" value={val(c).quietStart ?? ""} onChange={(e) => setDraft({ ...draft, [c.id]: { ...val(c), quietStart: e.target.value } })} />–<input type="time" aria-label="Quiet hours end" value={val(c).quietEnd ?? ""} onChange={(e) => setDraft({ ...draft, [c.id]: { ...val(c), quietEnd: e.target.value } })} /></span> },
        { key: "act", label: "", render: (c) => <button className="btn sm" disabled={!draft[c.id] || save.isPending} onClick={() => save.mutate(val(c))}>Save</button> },
      ]} /></Panel>
    </>
  );
}
