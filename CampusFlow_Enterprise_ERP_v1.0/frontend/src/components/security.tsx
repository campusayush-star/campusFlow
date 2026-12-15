"use client";
import { useEffect, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date } from "@/lib/format";
import { Banner, Panel, Table } from "./ui";

type Sess = { id: string; createdAt: string; lastSeenAt?: string; userAgent?: string; ip?: string; current?: boolean };

export function Security() {
  const sessions = useGet<Sess[]>("/auth/sessions");
  const [pw, setPw] = useState({ currentPassword: "", newPassword: "", confirm: "" });
  const [mfa, setMfa] = useState<{ secret: string; otpauthUri?: string; qrDataUrl?: string } | null>(null);
  const [code, setCode] = useState("");
  const change = useAction(() => api.post("/auth/password", { currentPassword: pw.currentPassword, newPassword: pw.newPassword }), { success: "Password changed. Other sessions were signed out.", onDone: () => setPw({ currentPassword: "", newPassword: "", confirm: "" }) });
  const revoke = useAction((id: string) => api.del(`/auth/sessions/${id}`), { success: "Session ended", invalidate: ["/auth/sessions"] });
  const enrol = useAction(() => api.post<{ secret: string; otpauthUri?: string; qrDataUrl?: string }>("/auth/mfa/enrol"), { onDone: setMfa });
  const confirmMfa = useAction(() => api.post("/auth/mfa/confirm", { code }), { success: "Two-factor authentication is on", onDone: () => setMfa(null) });
  const strong = pw.newPassword.length >= 12 && /[A-Z]/.test(pw.newPassword) && /[a-z]/.test(pw.newPassword) && /\d/.test(pw.newPassword);
  useEffect(() => { setCode(""); }, [mfa]);
  return (
    <div className="grid2">
      <Panel title="Change password">
        <div className="formfield full"><label htmlFor="s1">Current password</label><input id="s1" type="password" autoComplete="current-password" value={pw.currentPassword} onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="s2">New password</label><input id="s2" type="password" autoComplete="new-password" value={pw.newPassword} onChange={(e) => setPw({ ...pw, newPassword: e.target.value })} /><span className="hint">At least 12 characters with upper case, lower case and a number</span></div>
        <div className="formfield full"><label htmlFor="s3">Confirm new password</label><input id="s3" type="password" autoComplete="new-password" value={pw.confirm} onChange={(e) => setPw({ ...pw, confirm: e.target.value })} /></div>
        <button className="btn primary" disabled={!strong || pw.newPassword !== pw.confirm || change.isPending} onClick={() => change.mutate()}>Change password</button>
      </Panel>
      <Panel title="Two-factor authentication">
        {!mfa ? <><p className="small">Use an authenticator app (TOTP) for a second step at sign-in.</p><button className="btn" onClick={() => enrol.mutate()}>Set up authenticator</button></> : (
          <>
            {mfa.qrDataUrl && /* eslint-disable-next-line @next/next/no-img-element */ <img className="qr-img" src={mfa.qrDataUrl} alt="Authenticator setup QR code" width={170} height={170} />}
            <p className="small">Or enter this key: <span className="mono">{mfa.secret}</span></p>
            <div className="formfield"><label htmlFor="otp">Code from the app</label><input id="otp" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value)} /></div>
            <button className="btn primary" disabled={code.length !== 6 || confirmMfa.isPending} onClick={() => confirmMfa.mutate()}>Confirm</button>
          </>
        )}
      </Panel>
      <Panel title="Active sessions" pad={false}><Table rows={sessions.data} cols={[
        { key: "userAgent", label: "Device", render: (s) => <small>{s.userAgent ?? "Unknown"}</small> }, { key: "ip", label: "IP", render: (s) => <span className="mono tiny">{s.ip}</span> },
        { key: "createdAt", label: "Signed in", render: (s) => date(s.createdAt) },
        { key: "act", label: "", render: (s) => (s.current ? <span className="pill green">This device</span> : <button className="btn sm" onClick={() => revoke.mutate(s.id)}>Sign out</button>) },
      ]} /></Panel>
      <Banner tone="info">Your data is processed under your institution&apos;s DPDP notice. Ask your administrator for a copy of your data or to correct it.</Banner>
    </div>
  );
}
