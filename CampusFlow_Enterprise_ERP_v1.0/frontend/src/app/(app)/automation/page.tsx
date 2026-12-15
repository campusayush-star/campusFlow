"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { dateTime, humanize } from "@/lib/format";
import { Banner, Confirm, Modal, PageTitle, Panel, Pill, Table, Tabs } from "@/components/ui";

type Trigger = { type: string; label: string; subject: string; variables: string[]; audiences: string[] };
type Cond = { field: string; op: string; value: unknown };
type Action = { type: string; audience: string; channels: string[]; template: string };
type Workflow = { id: string; code: string; name: string; description?: string; triggerType: string; triggerConfig: Record<string, unknown>; conditions: Cond[]; actions: Action[]; enabled: boolean; pausedUntil?: string; version: number; updatedAt: string; executions: number; delivered: number; failed: number; suppressed: number };
type Template = { id: string; code: string; name: string; channel: string; subject: string; body: string; version: number };
type Exec = { id: number; workflow: string; version: number; eventKey: string; status: string; detail: string; notifications: number; createdAt: string };
const CHANNELS = ["IN_APP", "EMAIL", "SMS", "WHATSAPP", "PUSH"];
const OPS = [["eq", "equals"], ["neq", "does not equal"], ["gt", ">"], ["gte", "≥"], ["lt", "<"], ["lte", "≤"], ["in", "is one of"], ["isEmpty", "is empty"]];

export default function Automation() {
  const [tab, setTab] = useState("workflows");
  const wf = useGet<Workflow[]>("/automation/workflows");
  const [edit, setEdit] = useState<Workflow | "new" | null>(null);
  const [toggle, setToggle] = useState<Workflow | null>(null);
  const flip = useAction((w: Workflow) => api.post(`/automation/workflows/${w.id}/${w.enabled ? "disable" : "enable"}`), { success: "Workflow updated", invalidate: ["/automation"], onDone: () => setToggle(null) });
  const pause = useAction((w: Workflow) => api.post(`/automation/workflows/${w.id}/pause?hours=24`), { success: "Paused for 24 hours", invalidate: ["/automation"] });
  const run = useAction(() => api.post<Record<string, unknown>>("/automation/run-scheduled"), { success: "Scheduled checks ran for your institution", invalidate: ["/automation"] });
  return (
    <div className="page">
      <PageTitle title="Automation studio" intro="Every workflow is Trigger → Conditions → Actions → Delivery → Logs. Nothing is sent until your institution switches a workflow on, consent and quiet hours are respected, and each event is processed once."
        actions={<><button className="btn" disabled={run.isPending} onClick={() => run.mutate()}>Run scheduled checks now</button><button className="btn primary" onClick={() => setEdit("new")}>＋ New workflow</button></>} />
      <div className="wf">
        {[["Trigger", "An event or a schedule: absence, due date, leave request…"], ["Conditions", "Only continue when every rule matches"], ["Actions", "Who to notify, with which template"], ["Delivery", "Channels in priority order, consent and quiet hours checked"], ["Logs", "Each run, message and failure is recorded"]].map(([t, d], i) => (
          <div key={t} className="wfstep"><small>STEP {i + 1}</small><b>{t}</b><p>{d}</p></div>
        ))}
      </div>
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "workflows", label: "Workflows" }, { key: "runs", label: "Execution log" }, { key: "templates", label: "Message templates" }]} />
      {tab === "workflows" && (
        <Panel pad={false}>
          <Table rows={wf.data} cols={[
            { key: "name", label: "Workflow", render: (w) => <><b>{w.name}</b><br /><small className="muted">{w.description}</small></> },
            { key: "triggerType", label: "Trigger", render: (w) => <span className="pill sky">{humanize(w.triggerType)}</span> },
            { key: "actions", label: "Sends", render: (w) => w.actions.map((a, i) => <div key={i} className="tiny">{humanize(a.audience)} · {a.channels.map(humanize).join(", ")}</div>) },
            { key: "executions", label: "Runs", num: true, render: (w) => <>{w.executions}<br /><small className="muted">{w.delivered} sent · {w.failed} failed · {w.suppressed} suppressed</small></> },
            { key: "version", label: "Version", num: true, render: (w) => `v${w.version}` },
            { key: "enabled", label: "Status", render: (w) => w.pausedUntil && new Date(w.pausedUntil) > new Date() ? <span className="pill warn">Paused until {dateTime(w.pausedUntil)}</span> : <Pill status={w.enabled ? "ACTIVE" : "DISABLED"} label={w.enabled ? "On" : "Off"} /> },
            { key: "act", label: "", render: (w) => <span className="btn-row"><button className="btn sm" onClick={() => setEdit(w)}>Edit</button><button className={`btn sm ${w.enabled ? "" : "primary"}`} onClick={() => setToggle(w)}>{w.enabled ? "Turn off" : "Turn on"}</button>{w.enabled && <button className="btn sm" onClick={() => pause.mutate(w)}>Pause 24h</button>}</span> },
          ]} />
        </Panel>
      )}
      {tab === "runs" && <Runs />}
      {tab === "templates" && <Templates />}
      {edit && <Builder w={edit === "new" ? null : edit} onClose={() => { setEdit(null); wf.refetch(); }} />}
      {toggle && <Confirm open title={toggle.enabled ? `Turn off “${toggle.name}”?` : `Turn on “${toggle.name}”?`} busy={flip.isPending} onClose={() => setToggle(null)} onConfirm={() => flip.mutate(toggle)} confirmLabel={toggle.enabled ? "Turn off" : "Turn on"}
        body={toggle.enabled ? "No new messages will be sent by this workflow." : "From now on, matching events will send real messages on the channels you have enabled. Messages respect each recipient's consent and your quiet hours."} />}
    </div>
  );
}

function Runs() {
  const q = useGet<Exec[]>("/automation/executions", { limit: 100 });
  return <Panel pad={false}><Table rows={q.data} rowKey={(e) => String(e.id)} cols={[
    { key: "createdAt", label: "When", render: (e) => dateTime(e.createdAt) }, { key: "workflow", label: "Workflow", render: (e) => <>{e.workflow} <small className="muted">v{e.version}</small></> },
    { key: "eventKey", label: "Event (dedupe key)", render: (e) => <span className="mono tiny">{e.eventKey}</span> }, { key: "detail", label: "Outcome" },
    { key: "status", label: "", render: (e) => <Pill status={e.status} /> },
  ]} /></Panel>;
}

function Templates() {
  const q = useGet<Template[]>("/automation/templates");
  const [edit, setEdit] = useState<Template | null>(null);
  return (
    <>
      <Panel pad={false}><Table rows={q.data} cols={[
        { key: "name", label: "Template", render: (t) => <><b>{t.name}</b> <small className="muted mono">{t.code}</small></> },
        { key: "body", label: "Message", render: (t) => <><b className="small">{t.subject}</b><br /><small className="muted">{t.body}</small></> },
        { key: "version", label: "v", num: true }, { key: "act", label: "", render: (t) => <button className="btn sm" onClick={() => setEdit(t)}>Edit</button> },
      ]} /></Panel>
      {edit && <EditTemplate t={edit} onClose={() => { setEdit(null); q.refetch(); }} />}
    </>
  );
}

function EditTemplate({ t, onClose }: { t: Template; onClose: () => void }) {
  const [f, setF] = useState({ subject: t.subject, body: t.body });
  const save = useAction(() => api.put(`/automation/templates/${t.id}`, f), { success: "Template saved as a new version", onDone: onClose });
  return (
    <Modal open title={`Edit template: ${t.name}`} width={620} onClose={onClose} footer={<button className="btn primary" disabled={!f.body.trim() || save.isPending} onClick={() => save.mutate()}>Save</button>}>
      <div className="formfield full"><label htmlFor="ts">Subject</label><input id="ts" value={f.subject} onChange={(e) => setF({ ...f, subject: e.target.value })} /></div>
      <div className="formfield full"><label htmlFor="tb">Body</label><textarea id="tb" rows={5} value={f.body} onChange={(e) => setF({ ...f, body: e.target.value })} /></div>
      <p className="tiny muted">Use {"{{variable}}"} placeholders. Unknown variables are left blank; values are escaped before sending.</p>
    </Modal>
  );
}

function Builder({ w, onClose }: { w: Workflow | null; onClose: () => void }) {
  const triggers = useGet<Trigger[]>("/automation/triggers");
  const templates = useGet<Template[]>("/automation/templates");
  const versions = useGet<{ version: number; changedAt?: string; changedBy?: string }[]>(w ? `/automation/workflows/${w.id}/versions` : null);
  const [step, setStep] = useState(0);
  const [f, setF] = useState({ code: w?.code ?? "", name: w?.name ?? "", description: w?.description ?? "", triggerType: w?.triggerType ?? "", triggerConfig: JSON.stringify(w?.triggerConfig ?? {}) });
  const [conds, setConds] = useState<Cond[]>(w?.conditions ?? []);
  const [acts, setActs] = useState<Action[]>(w?.actions ?? []);
  const trig = triggers.data?.find((t) => t.type === f.triggerType);
  let cfgOk = true;
  try { JSON.parse(f.triggerConfig || "{}"); } catch { cfgOk = false; }
  const save = useAction(() => {
    const body = { ...f, triggerConfig: JSON.parse(f.triggerConfig || "{}"), conditions: conds, actions: acts };
    return w ? api.put(`/automation/workflows/${w.id}`, body) : api.post("/automation/workflows", body);
  }, { success: w ? "Saved as a new version" : "Workflow created (switched off until you turn it on)", onDone: onClose });
  const STEPS = ["Trigger", "Conditions", "Actions", "Delivery", "Review"];
  const valid = f.code && f.name && f.triggerType && cfgOk && acts.length > 0 && acts.every((a) => a.audience && a.template && a.channels.length);
  return (
    <Modal open title={w ? `Edit workflow: ${w.name}` : "New workflow"} width={860} onClose={onClose} footer={<>
      {step > 0 && <button className="btn" onClick={() => setStep(step - 1)}>Back</button>}
      {step < 4 ? <button className="btn primary" onClick={() => setStep(step + 1)}>Next</button> : <button className="btn primary" disabled={!valid || save.isPending} onClick={() => save.mutate()}>Save workflow</button>}
    </>}>
      <div className="tabs" role="tablist">{STEPS.map((s, i) => <button key={s} role="tab" aria-selected={step === i} className={step === i ? "active" : ""} onClick={() => setStep(i)}>{i + 1}. {s}</button>)}</div>
      {step === 0 && (
        <div className="formgrid">
          <div className="formfield"><label htmlFor="w1">Code</label><input id="w1" disabled={!!w} value={f.code} onChange={(e) => setF({ ...f, code: e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, "_") })} /></div>
          <div className="formfield"><label htmlFor="w2">Name</label><input id="w2" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
          <div className="formfield full"><label htmlFor="w3">Description</label><input id="w3" value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
          <div className="formfield full"><label htmlFor="w4">When this happens</label><select id="w4" value={f.triggerType} onChange={(e) => setF({ ...f, triggerType: e.target.value })}><option value="">Choose a trigger…</option>{triggers.data?.map((t) => <option key={t.type} value={t.type}>{t.label}</option>)}</select></div>
          <div className="formfield full"><label htmlFor="w5">Trigger settings (JSON)</label><input id="w5" className="mono" value={f.triggerConfig} onChange={(e) => setF({ ...f, triggerConfig: e.target.value })} />{!cfgOk && <span className="err">Not valid JSON</span>}<span className="hint">e.g. {`{"daysBefore":[7,3,1]}`} for due-date reminders</span></div>
          {trig && <p className="small full">Available variables: {trig.variables.map((v) => <code key={v} style={{ marginRight: 4 }}>{`{{${v}}}`}</code>)}</p>}
        </div>
      )}
      {step === 1 && (
        <>
          <p className="small muted">All conditions must match. Leave empty to run on every event.</p>
          {conds.map((c, i) => (
            <div key={i} className="btn-row" style={{ marginBottom: 5 }}>
              <select aria-label="Field" value={c.field} onChange={(e) => setConds(conds.map((x, j) => (j === i ? { ...x, field: e.target.value } : x)))}><option value="">Field…</option>{trig?.variables.map((v) => <option key={v} value={v}>{v}</option>)}</select>
              <select aria-label="Operator" value={c.op} onChange={(e) => setConds(conds.map((x, j) => (j === i ? { ...x, op: e.target.value } : x)))}>{OPS.map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select>
              <input aria-label="Value" value={Array.isArray(c.value) ? (c.value as unknown[]).join(",") : String(c.value ?? "")} onChange={(e) => setConds(conds.map((x, j) => (j === i ? { ...x, value: x.op === "in" ? e.target.value.split(",").map((s) => s.trim()) : isNaN(Number(e.target.value)) || e.target.value === "" ? e.target.value : Number(e.target.value) } : x)))} />
              <button className="btn sm" aria-label="Remove condition" onClick={() => setConds(conds.filter((_, j) => j !== i))}>×</button>
            </div>
          ))}
          <button className="btn sm" onClick={() => setConds([...conds, { field: "", op: "eq", value: "" }])}>＋ Condition</button>
        </>
      )}
      {(step === 2 || step === 3) && (
        <>
          <p className="small muted">{step === 2 ? "Who should hear about it, and with which message?" : "Channels are tried in the order ticked. A recipient without consent or an address for a channel is skipped and logged as suppressed."}</p>
          {acts.map((a, i) => (
            <div key={i} className="notice">
              <div className="btn-row">
                <select aria-label="Audience" value={a.audience} onChange={(e) => setActs(acts.map((x, j) => (j === i ? { ...x, audience: e.target.value } : x)))}><option value="">Audience…</option>{(trig?.audiences ?? []).map((v) => <option key={v} value={v}>{humanize(v)}</option>)}</select>
                <select aria-label="Template" value={a.template} onChange={(e) => setActs(acts.map((x, j) => (j === i ? { ...x, template: e.target.value } : x)))}><option value="">Template…</option>{templates.data?.map((t) => <option key={t.code} value={t.code}>{t.name}</option>)}</select>
                <button className="btn sm" aria-label="Remove action" onClick={() => setActs(acts.filter((_, j) => j !== i))}>×</button>
              </div>
              {step === 3 && <div className="btn-row" style={{ marginTop: 6 }}>{CHANNELS.map((c) => <label key={c} className="check"><input type="checkbox" checked={a.channels.includes(c)} onChange={(e) => setActs(acts.map((x, j) => (j === i ? { ...x, channels: e.target.checked ? [...x.channels, c] : x.channels.filter((y) => y !== c) } : x)))} /> {humanize(c)}</label>)}</div>}
              {step === 2 && <small className="muted">Channels: {a.channels.map(humanize).join(", ") || "none yet (set on the Delivery step)"}</small>}
            </div>
          ))}
          {step === 2 && <button className="btn sm" onClick={() => setActs([...acts, { type: "NOTIFY", audience: "", template: "", channels: ["IN_APP"] }])}>＋ Action</button>}
        </>
      )}
      {step === 4 && (
        <>
          <dl className="kv"><dt>Trigger</dt><dd>{trig?.label ?? "—"} <span className="mono tiny">{f.triggerConfig}</span></dd>
            <dt>Conditions</dt><dd>{conds.length ? conds.map((c) => `${c.field} ${c.op} ${JSON.stringify(c.value)}`).join(" AND ") : "Always"}</dd>
            <dt>Actions</dt><dd>{acts.map((a, i) => <div key={i}>{humanize(a.audience)} ← {a.template} via {a.channels.map(humanize).join(" → ")}</div>)}</dd></dl>
          {!valid && <Banner tone="warn">Complete the code, name, trigger and at least one action with an audience, a template and a channel.</Banner>}
          <Banner tone="info">Saving creates a new version. {w ? (w.enabled ? "The workflow stays on." : "The workflow stays off until you turn it on.") : "New workflows start switched off."}</Banner>
          {versions.data && versions.data.length > 0 && <p className="tiny muted">History: {versions.data.map((v) => `v${v.version}`).join(", ")}</p>}
        </>
      )}
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}
