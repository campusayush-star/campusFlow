"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { dateTime, humanize } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Table } from "@/components/ui";

type Integ = { id: string; provider: string; category: string; status: string; mode: string; settings: Record<string, unknown>; recordOwner: string; syncDirection: string; updatedAt: string; name: string; liveAdapter: boolean; notes?: string; secretsPresent: Record<string, boolean>; secretRef?: string; lastSyncAt?: string };
type Log = { id: number; operation: string; status: string; detail?: string; createdAt: string };

export default function Integrations() {
  const q = useGet<Integ[]>("/integrations");
  const [sel, setSel] = useState<Integ | null>(null);
  const groups = (q.data ?? []).reduce<Record<string, Integ[]>>((m, i) => ((m[i.category] ??= []).push(i), m), {});
  return (
    <div className="page">
      <PageTitle title="Integrations centre" intro="Connections to Zoho, Razorpay, messaging providers and single sign-on. Credentials are never typed in here: they live in server environment variables, and this page only shows whether they are present." />
      <Banner tone="warn">In this release only Razorpay (payments) and SMTP (email) have live adapters. Zoho, SMS, WhatsApp and push use mock adapters that make no external calls; Google and Microsoft sign-in are not implemented yet. Nothing here reports a successful connection that did not happen.</Banner>
      {Object.entries(groups).map(([cat, list]) => (
        <Panel key={cat} title={humanize(cat)} pad={false}>
          <Table rows={list} onRow={setSel} cols={[
            { key: "name", label: "Integration", render: (i) => <><b>{i.name}</b><br /><small className="muted">{i.notes}</small></> },
            { key: "mode", label: "Adapter", render: (i) => <span className={`pill ${i.liveAdapter ? "blue" : "grey"}`}>{i.liveAdapter ? `Live-capable · ${humanize(i.mode)}` : "Mock"}</span> },
            { key: "secretsPresent", label: "Credentials", render: (i) => Object.keys(i.secretsPresent).length === 0 ? "—" : Object.entries(i.secretsPresent).map(([k, v]) => <div key={k} className="tiny"><span className={`pill ${v ? "green" : "grey"}`}>{v ? "set" : "missing"}</span> <span className="mono">{k}</span></div>) },
            { key: "syncDirection", label: "Direction", render: (i) => `${humanize(i.syncDirection)} · owner ${humanize(i.recordOwner)}` },
            { key: "status", label: "Status", render: (i) => <Pill status={i.status} /> },
          ]} />
        </Panel>
      ))}
      {sel && <Detail i={sel} onClose={() => { setSel(null); q.refetch(); }} />}
    </div>
  );
}

function Detail({ i, onClose }: { i: Integ; onClose: () => void }) {
  const logs = useGet<Log[]>(`/integrations/${i.id}/logs`);
  const maps = useGet<{ entity: string; field: string; externalField: string }[]>(i.provider.startsWith("ZOHO") ? `/integrations/mappings/${i.provider}` : null);
  const [f, setF] = useState({ mode: i.mode, syncDirection: i.syncDirection, recordOwner: i.recordOwner, secretRef: i.secretRef ?? "", settings: JSON.stringify(i.settings ?? {}, null, 1) });
  let ok = true; try { JSON.parse(f.settings || "{}"); } catch { ok = false; }
  const save = useAction(() => api.put(`/integrations/${i.id}`, { ...f, secretRef: f.secretRef || null, settings: JSON.parse(f.settings || "{}") }), { success: "Configuration saved", onDone: () => logs.refetch() });
  const test = useAction(() => api.post<{ ok: boolean; message: string }>(`/integrations/${i.id}/test`), { success: (r) => r.message, onDone: () => logs.refetch() });
  const sync = useAction(() => api.post<{ message?: string; synced?: number }>(`/integrations/${i.id}/sync`), { success: (r) => r.message ?? `${r.synced ?? 0} records processed (mock)`, onDone: () => logs.refetch() });
  const disc = useAction(() => api.post(`/integrations/${i.id}/disconnect`), { success: "Disconnected", onDone: onClose });
  return (
    <Modal open title={i.name} width={720} onClose={onClose} footer={<>
      <button className="btn danger" onClick={() => disc.mutate()}>Disconnect</button>
      <button className="btn" disabled={test.isPending} onClick={() => test.mutate()}>Test connection</button>
      {i.provider.startsWith("ZOHO") && <button className="btn" disabled={sync.isPending} onClick={() => sync.mutate()}>Run sync</button>}
      <button className="btn primary" disabled={!ok || save.isPending} onClick={() => save.mutate()}>Save</button></>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="i1">Mode</label><select id="i1" value={f.mode} onChange={(e) => setF({ ...f, mode: e.target.value })}>{(i.liveAdapter ? ["SANDBOX", "LIVE", "MOCK"] : ["MOCK"]).map((m) => <option key={m} value={m}>{humanize(m)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="i2">Sync direction</label><select id="i2" value={f.syncDirection} onChange={(e) => setF({ ...f, syncDirection: e.target.value })}>{["OUTBOUND", "INBOUND", "BIDIRECTIONAL"].map((m) => <option key={m} value={m}>{humanize(m)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="i3">System of record</label><select id="i3" value={f.recordOwner} onChange={(e) => setF({ ...f, recordOwner: e.target.value })}>{["CAMPUSFLOW", "EXTERNAL"].map((m) => <option key={m} value={m}>{humanize(m)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="i4">Secret reference</label><input id="i4" className="mono" placeholder="ENV_VAR_NAME" value={f.secretRef} onChange={(e) => setF({ ...f, secretRef: e.target.value.toUpperCase() })} /><span className="hint">Name of a server environment variable, not the secret itself</span></div>
        <div className="formfield full"><label htmlFor="i5">Non-secret settings (JSON)</label><textarea id="i5" className="mono" rows={4} value={f.settings} onChange={(e) => setF({ ...f, settings: e.target.value })} />{!ok && <span className="err">Not valid JSON</span>}</div>
      </div>
      {maps.data && maps.data.length > 0 && <><b className="small">Field mapping</b><table className="mini"><tbody>{maps.data.map((m, n) => <tr key={n}><td>{m.entity}.{m.field}</td><td>→</td><td className="mono">{m.externalField}</td></tr>)}</tbody></table></>}
      <b className="small" style={{ display: "block", marginTop: 10 }}>Activity log</b>
      {logs.data?.length === 0 && <p className="small muted">No activity yet.</p>}
      {logs.data?.slice(0, 10).map((l) => <div key={l.id} className="list-row"><span><b>{humanize(l.operation)}</b> <small className="muted">{l.detail}</small></span><span><Pill status={l.status} /> <small className="muted">{dateTime(l.createdAt)}</small></span></div>)}
    </Modal>
  );
}
