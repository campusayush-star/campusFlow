"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { dateTime, humanize } from "@/lib/format";
import { Banner, Confirm, Modal, PageTitle, Panel, Pill, Table, Tabs } from "@/components/ui";

type Perm = { code: string; module: string; action: string; description: string; sensitive: boolean; financial: boolean };
type Role = { id: string; code: string; name: string; portal: string; isSystem: boolean; userCount: number };
type Matrix = { sodWarnings: string[]; permissions: Perm[]; scopes: string[]; roles: Role[]; grants: Record<string, Record<string, string>> };
type User = { id: string; email: string; fullName: string; status: string; mfaEnabled: boolean; lastLoginAt?: string; roles: { userRoleId: string; roleId: string; role: string; code: string; campusId?: string; validUntil?: string }[] };
type Change = { id: number; role?: string; permission?: string; before?: string; after?: string; changedBy?: string; createdAt: string };

export default function Access() {
  const { can } = useAuth();
  const [tab, setTab] = useState("users");
  return (
    <div className="page">
      <PageTitle title="Access control centre" intro="Role-based access with scopes (all, campus, department, assigned, own, children). Every change is audited, separation-of-duties conflicts are flagged, and the server enforces every permission regardless of what the screen shows." />
      <Tabs value={tab} onChange={setTab} tabs={[{ key: "users", label: "Users & sessions", hidden: !can("users.manage") }, { key: "matrix", label: "Permission matrix", hidden: !can("access.manage") }, { key: "history", label: "Change history", hidden: !can("audit.read") }]} />
      {tab === "users" && <Users />}
      {tab === "matrix" && <MatrixView />}
      {tab === "history" && <History />}
    </div>
  );
}

function MatrixView() {
  const q = useGet<Matrix>("/access/matrix");
  const [roleId, setRoleId] = useState("");
  const [mod, setMod] = useState("");
  const [newRole, setNewRole] = useState(false);
  const set = useAction((v: { roleId: string; permission: string; scope: string }) => api.put(`/access/roles/${v.roleId}/permissions/${v.permission}`, { scope: v.scope }), { success: "Permission updated and audited", invalidate: ["/access"] });
  if (!q.data) return null;
  const m = q.data;
  const role = m.roles.find((r) => r.id === roleId) ?? m.roles[0];
  const grants = m.grants[role.id] ?? {};
  const mods = [...new Set(m.permissions.map((p) => p.module))];
  return (
    <>
      {m.sodWarnings.length > 0 && <Banner tone="warn"><b>Separation-of-duties warnings:</b> {m.sodWarnings.join(" · ")}</Banner>}
      <div className="toolbar"><div className="filters">
        <select aria-label="Role" value={role.id} onChange={(e) => setRoleId(e.target.value)}>{m.roles.map((r) => <option key={r.id} value={r.id}>{r.name} ({r.userCount})</option>)}</select>
        <select aria-label="Module" value={mod} onChange={(e) => setMod(e.target.value)}><option value="">All modules</option>{mods.map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select>
      </div><button className="btn" onClick={() => setNewRole(true)}>＋ Custom role</button></div>
      <Panel title={role.name} meta={`${humanize(role.portal)} PORTAL${role.isSystem ? " · SYSTEM TEMPLATE" : ""}`} pad={false}>
        <div className="tablebox"><table className="matrix">
          <thead><tr><th>Permission</th><th>Description</th><th>Access</th></tr></thead>
          <tbody>{m.permissions.filter((p) => !mod || p.module === mod).map((p) => (
            <tr key={p.code}>
              <td><span className="mono small">{p.code}</span>{p.sensitive && <span className="pill maroon" style={{ marginLeft: 4 }}>Sensitive</span>}{p.financial && <span className="pill warn" style={{ marginLeft: 4 }}>Financial</span>}</td>
              <td className="small">{p.description}</td>
              <td><select aria-label={`Scope for ${p.code}`} value={grants[p.code] ?? "NONE"} disabled={set.isPending} onChange={(e) => set.mutate({ roleId: role.id, permission: p.code, scope: e.target.value })}>
                <option value="NONE">No access</option>{m.scopes.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}</select></td>
            </tr>
          ))}</tbody>
        </table></div>
      </Panel>
      {newRole && <NewRole roles={m.roles} onClose={() => { setNewRole(false); q.refetch(); }} />}
    </>
  );
}

function NewRole({ roles, onClose }: { roles: Role[]; onClose: () => void }) {
  const [f, setF] = useState({ code: "", name: "", portal: "STAFF", description: "", copyFromRoleId: "" });
  const go = useAction(() => api.post("/access/roles", { ...f, copyFromRoleId: f.copyFromRoleId || null }), { success: "Role created", onDone: onClose });
  return (
    <Modal open title="Create a custom role" onClose={onClose} footer={<button className="btn primary" disabled={!f.code || !f.name || go.isPending} onClick={() => go.mutate()}>Create</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="r1">Code</label><input id="r1" value={f.code} onChange={(e) => setF({ ...f, code: e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, "_") })} /></div>
        <div className="formfield"><label htmlFor="r2">Name</label><input id="r2" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="r3">Portal</label><select id="r3" value={f.portal} onChange={(e) => setF({ ...f, portal: e.target.value })}>{["ADMIN", "TEACHER", "STAFF", "FINANCE", "HR"].map((p) => <option key={p} value={p}>{humanize(p)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="r4">Start from</label><select id="r4" value={f.copyFromRoleId} onChange={(e) => setF({ ...f, copyFromRoleId: e.target.value })}><option value="">No permissions</option>{roles.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}</select></div>
        <div className="formfield full"><label htmlFor="r5">Description</label><input id="r5" value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
      </div>
    </Modal>
  );
}

function Users() {
  const users = useGet<User[]>("/access/users");
  const matrix = useGet<Matrix>("/access/matrix");
  const [q, setQ] = useState("");
  const [sel, setSel] = useState<User | null>(null);
  const [adding, setAdding] = useState(false);
  const shown = (users.data ?? []).filter((u) => !q || `${u.fullName} ${u.email}`.toLowerCase().includes(q.toLowerCase()));
  return (
    <>
      <div className="toolbar"><input placeholder="Search users" aria-label="Search users" value={q} onChange={(e) => setQ(e.target.value)} /><button className="btn primary" onClick={() => setAdding(true)}>＋ Invite user</button></div>
      <Panel pad={false}><Table rows={shown} onRow={setSel} cols={[
        { key: "fullName", label: "User", render: (u) => <><b>{u.fullName}</b><br /><small className="muted">{u.email}</small></> },
        { key: "roles", label: "Roles", render: (u) => u.roles.map((r) => <span key={r.userRoleId} className="pill blue" style={{ marginRight: 3 }}>{r.role}</span>) },
        { key: "mfaEnabled", label: "MFA", render: (u) => (u.mfaEnabled ? <span className="pill green">On</span> : <span className="pill grey">Off</span>) },
        { key: "lastLoginAt", label: "Last sign-in", render: (u) => (u.lastLoginAt ? dateTime(u.lastLoginAt) : "Never") },
        { key: "status", label: "Status", render: (u) => <Pill status={u.status} /> },
      ]} /></Panel>
      {sel && <UserDrawer u={sel} roles={matrix.data?.roles ?? []} onClose={() => { setSel(null); users.refetch(); }} />}
      {adding && <Invite roles={matrix.data?.roles ?? []} onClose={() => { setAdding(false); users.refetch(); }} />}
    </>
  );
}

function UserDrawer({ u, roles, onClose }: { u: User; roles: Role[]; onClose: () => void }) {
  const [grant, setGrant] = useState("");
  const [confirm, setConfirm] = useState<"" | "SUSPENDED" | "DEACTIVATED" | "ACTIVE" | "reset">("");
  const [temp, setTemp] = useState<string | null>(null);
  const add = useAction(() => api.post(`/access/users/${u.id}/roles`, { roleId: grant }), { success: "Role granted", onDone: onClose });
  const revoke = useAction((id: string) => api.del(`/access/users/${u.id}/roles/${id}`), { success: "Role removed", onDone: onClose });
  const status = useAction((s: string) => api.post(`/access/users/${u.id}/status`, { status: s }), { success: "Account status changed; active sessions were signed out", onDone: onClose });
  const reset = useAction(() => api.post<{ temporaryPassword?: string }>(`/access/users/${u.id}/reset-password`), { success: "Password reset", onDone: (r) => { setConfirm(""); setTemp(r.temporaryPassword ?? null); } });
  return (
    <Modal open title={u.fullName} width={620} onClose={onClose}>
      <dl className="kv"><dt>Email</dt><dd>{u.email}</dd><dt>Status</dt><dd><Pill status={u.status} /></dd><dt>MFA</dt><dd>{u.mfaEnabled ? "Enabled" : "Not enabled"}</dd><dt>Last sign-in</dt><dd>{u.lastLoginAt ? dateTime(u.lastLoginAt) : "Never"}</dd></dl>
      <b className="small">Roles</b>
      {u.roles.map((r) => <div key={r.userRoleId} className="list-row"><span>{r.role}{r.validUntil && <small className="muted"> · until {dateTime(r.validUntil)}</small>}</span><button className="btn sm" onClick={() => revoke.mutate(r.userRoleId)}>Remove</button></div>)}
      <div className="btn-row" style={{ margin: "6px 0 12px" }}><select aria-label="Grant role" value={grant} onChange={(e) => setGrant(e.target.value)}><option value="">Grant a role…</option>{roles.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}</select><button className="btn sm primary" disabled={!grant || add.isPending} onClick={() => add.mutate()}>Grant</button></div>
      {temp && <Banner tone="ok">Temporary password: <span className="mono">{temp}</span>. Share it securely; the user must change it at next sign-in. It will not be shown again.</Banner>}
      <div className="btn-row">
        <button className="btn" onClick={() => setConfirm("reset")}>Reset password</button>
        {u.status === "ACTIVE" ? <button className="btn" onClick={() => setConfirm("SUSPENDED")}>Suspend</button> : <button className="btn" onClick={() => setConfirm("ACTIVE")}>Reactivate</button>}
        {u.status !== "DEACTIVATED" && <button className="btn danger" onClick={() => setConfirm("DEACTIVATED")}>Deactivate</button>}
      </div>
      <Confirm open={!!confirm} title={confirm === "reset" ? "Reset this user's password?" : `Set account to ${humanize(confirm || "")}?`} danger={confirm === "DEACTIVATED"} busy={status.isPending || reset.isPending}
        body={confirm === "reset" ? "All of the user's sessions end and a one-time temporary password is issued." : "Active sessions end immediately. The change is recorded in the audit log."}
        onClose={() => setConfirm("")} onConfirm={() => (confirm === "reset" ? reset.mutate() : status.mutate(confirm))} />
    </Modal>
  );
}

function Invite({ roles, onClose }: { roles: Role[]; onClose: () => void }) {
  const [f, setF] = useState({ email: "", fullName: "", phone: "", roleId: "" });
  const [temp, setTemp] = useState<string | null>(null);
  const go = useAction(() => api.post<{ temporaryPassword?: string }>("/access/users", f), { success: "User created", onDone: (r) => setTemp(r.temporaryPassword ?? "") });
  return (
    <Modal open title="Invite a user" onClose={onClose} footer={temp === null ? <button className="btn primary" disabled={!f.email || !f.fullName || !f.roleId || go.isPending} onClick={() => go.mutate()}>Create account</button> : <button className="btn primary" onClick={onClose}>Done</button>}>
      {temp === null ? (
        <div className="formgrid">
          <div className="formfield"><label htmlFor="u1">Full name</label><input id="u1" value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="u2">Email</label><input id="u2" type="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="u3">Phone</label><input id="u3" value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} /></div>
          <div className="formfield"><label htmlFor="u4">Role</label><select id="u4" value={f.roleId} onChange={(e) => setF({ ...f, roleId: e.target.value })}><option value="">Choose…</option>{roles.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}</select></div>
        </div>
      ) : <Banner tone="ok">Account created. {temp ? <>Temporary password: <span className="mono">{temp}</span>. It must be changed at first sign-in and will not be shown again.</> : "The user will receive sign-in instructions."}</Banner>}
    </Modal>
  );
}

function History() {
  const q = useGet<Change[]>("/audit/permission-changes");
  const logins = useGet<{ id: number; email: string; success: boolean; ip?: string; userAgent?: string; createdAt: string; reason?: string }[]>("/audit/logins", { limit: 50 });
  return (
    <div className="grid2">
      <Panel title="Permission changes" pad={false}><Table rows={q.data as unknown as Record<string, unknown>[] | undefined} rowKey={(_, i) => String(i)} empty="No permission changes yet." cols={[
        { key: "changedAt", label: "When", render: (c) => dateTime(c.changedAt) }, { key: "roleName", label: "Role", render: (c) => String(c.roleName ?? "—") },
        { key: "permission", label: "Permission", render: (c) => <span className="mono small">{String(c.permission ?? "")}</span> },
        { key: "change", label: "Change", render: (c) => `${c.oldScope ?? "none"} → ${c.newScope ?? "none"}` }, { key: "changedBy", label: "By", render: (c) => String(c.changedBy ?? "—") },
      ]} /></Panel>
      <Panel title="Sign-in history" pad={false}><Table rows={logins.data} cols={[
        { key: "createdAt", label: "When", render: (l) => dateTime(l.createdAt) }, { key: "email", label: "Account" },
        { key: "success", label: "Result", render: (l) => (l.success ? <span className="pill green">Success</span> : <span className="pill red">Failed{l.reason ? `: ${l.reason}` : ""}</span>) },
        { key: "ip", label: "IP", render: (l) => <span className="mono tiny">{l.ip}</span> },
      ]} /></Panel>
    </div>
  );
}
