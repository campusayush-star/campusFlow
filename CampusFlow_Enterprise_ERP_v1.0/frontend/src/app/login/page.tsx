"use client";
import { useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { homeFor, useAuth } from "@/lib/auth";
import { ApiError } from "@/lib/api";

type DemoAccount = { email: string; name: string; institution: string; institutionCode: string; roles: string; portal: string };
type Demo = { enabled: boolean; password?: string; accounts?: DemoAccount[]; notice?: string };

const GROUPS = [
  { key: "admin", label: "Administrator", sub: "Institution control", icon: "▦", bg: "var(--maroon2)", fg: "var(--maroon)", portals: ["ADMIN", "PLATFORM"] },
  { key: "student", label: "Student", sub: "Learning & services", icon: "♙", bg: "var(--blue2)", fg: "var(--blue)", portals: ["STUDENT"] },
  { key: "parent", label: "Parent", sub: "Family dashboard", icon: "♡", bg: "var(--pink2)", fg: "var(--maroon)", portals: ["PARENT"] },
  { key: "staff", label: "Staff / Faculty", sub: "People & payroll", icon: "♧", bg: "var(--purple2)", fg: "var(--purple)", portals: ["TEACHER", "STAFF", "FINANCE", "HR"] },
] as const;

const schema = z.object({
  email: z.string().trim().email("Enter a valid email address"),
  password: z.string().min(1, "Enter your password"),
});
type Form = z.infer<typeof schema>;

export default function LoginPage() {
  const { me, ready, login, verifyMfa } = useAuth();
  const router = useRouter();
  const [demo, setDemo] = useState<Demo | null>(null);
  const [group, setGroup] = useState<(typeof GROUPS)[number]["key"]>("admin");
  const [inst, setInst] = useState("SVPS");
  const [error, setError] = useState<string | null>(null);
  const [challenge, setChallenge] = useState<string | null>(null);
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);
  const { register, handleSubmit, setValue, getValues, formState: { errors } } = useForm<Form>({ resolver: zodResolver(schema), defaultValues: { email: "", password: "" } });

  const autoFilled = useRef("");
  useEffect(() => { if (ready && me) router.replace(homeFor(me)); }, [ready, me, router]);
  useEffect(() => {
    fetch("/api/v1/public/demo").then((r) => (r.ok ? r.json() : { enabled: false })).then(setDemo).catch(() => setDemo({ enabled: false }));
  }, []);

  const institutions = useMemo(() => {
    const m = new Map<string, string>();
    demo?.accounts?.forEach((a) => { if (a.institutionCode !== "PLATFORM") m.set(a.institutionCode, a.institution); });
    return [...m.entries()];
  }, [demo]);

  const choices = useMemo(() => {
    const g = GROUPS.find((x) => x.key === group)!;
    return (demo?.accounts ?? []).filter((a) => (g.portals as readonly string[]).includes(a.portal) && (a.institutionCode === inst || (a.portal === "PLATFORM" && group === "admin")));
  }, [demo, group, inst]);

  useEffect(() => {
    if (!demo?.enabled) return;
    const first = choices.find((c) => c.portal !== "PLATFORM") ?? choices[0];
    // Prefill only while the field is empty or still holds an earlier prefill: never overwrite what the user typed.
    const current = getValues("email");
    if (first && (!current || current === autoFilled.current)) {
      autoFilled.current = first.email;
      setValue("email", first.email);
      setValue("password", demo.password ?? "");
    }
  }, [choices, demo, setValue, getValues]);

  const onSubmit = async (f: Form) => {
    setBusy(true); setError(null);
    try {
      const r = await login(f.email, f.password);
      if (r.mfaRequired && r.challenge) setChallenge(r.challenge);
    } catch (e) {
      const a = e as ApiError;
      setError(a.status === 429 ? "Too many sign-in attempts. Wait a minute and try again." : a.message || "Sign-in failed");
    } finally { setBusy(false); }
  };

  const onMfa = async () => {
    if (!challenge) return;
    setBusy(true); setError(null);
    try { await verifyMfa(challenge, code.trim()); } catch (e) { setError((e as Error).message); } finally { setBusy(false); }
  };

  return (
    <div className="login-screen">
      <div className="login-art">
        <div className="login-brand">campus<span>flow</span></div>
        <div className="login-copy">
          <div className="eyebrow">ONE CONNECTED CAMPUS · ONE SMARTER EXPERIENCE</div>
          <h1>Every part of your institution, working together.</h1>
          <p>A unified education ERP and people platform for students, parents, faculty, finance, HR and administration, across every campus.</p>
          <div className="login-points">
            <div className="login-point"><b>Academic life</b><small>Attendance, timetable, results and learning</small></div>
            <div className="login-point"><b>Fee & payments</b><small>Transparent dues, digital payment, instant receipts</small></div>
            <div className="login-point"><b>People & payroll</b><small>Staff attendance, leave and approved payroll</small></div>
            <div className="login-point"><b>Automation</b><small>Workflows your institution switches on</small></div>
          </div>
        </div>
        <div className="login-footer">CAMPUSFLOW EDUCATION ERP + HRMS {demo?.enabled ? <>&nbsp;·&nbsp; DEMO ENVIRONMENT</> : null}</div>
      </div>
      <div className="login-panel">
        <div className="login-card">
          <h2>Welcome to CampusFlow</h2>
          <p className="sub">{challenge ? "Enter the 6-digit code from your authenticator app." : "Sign in to continue to your workspace."}</p>
          {!challenge && demo?.enabled && (
            <>
              <div className="role-grid" role="radiogroup" aria-label="Portal">
                {GROUPS.map((g) => (
                  <button key={g.key} type="button" role="radio" aria-checked={group === g.key} className={`role${group === g.key ? " active" : ""}`} onClick={() => setGroup(g.key)}>
                    <span className="role-icon" style={{ background: g.bg, color: g.fg }}>{g.icon}</span>
                    <span><strong>{g.label}</strong><small>{g.sub}</small></span>
                  </button>
                ))}
              </div>
              <div className="f">
                <label htmlFor="inst">DEMO INSTITUTION</label>
                <select id="inst" value={inst} onChange={(e) => setInst(e.target.value)}>
                  {institutions.map(([c, n]) => <option key={c} value={c}>{n}</option>)}
                </select>
              </div>
              <div className="f">
                <label htmlFor="acct">DEMO ACCOUNT</label>
                <select id="acct" onChange={(e) => { autoFilled.current = e.target.value; setValue("email", e.target.value); setValue("password", demo.password ?? ""); }}>
                  {choices.map((c) => <option key={c.email} value={c.email}>{c.name} · {c.roles}</option>)}
                </select>
              </div>
            </>
          )}
          {!challenge ? (
            <form onSubmit={handleSubmit(onSubmit)} noValidate>
              <div className="f"><label htmlFor="email">EMAIL / USER ID</label><input id="email" autoComplete="username" placeholder="Enter your email" {...register("email")} />{errors.email && <span className="err">{errors.email.message}</span>}</div>
              <div className="f"><label htmlFor="password">PASSWORD</label><input id="password" type="password" autoComplete="current-password" placeholder="Enter your password" {...register("password")} />{errors.password && <span className="err">{errors.password.message}</span>}</div>
              {error && <div className="banner danger" role="alert">{error}</div>}
              <button className="btn primary full" disabled={busy} type="submit">{busy ? "Signing in…" : "Sign in securely"}</button>
            </form>
          ) : (
            <div>
              <div className="f"><label htmlFor="otp">AUTHENTICATOR CODE</label><input id="otp" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value)} /></div>
              {error && <div className="banner danger" role="alert">{error}</div>}
              <button className="btn primary full" disabled={busy || code.length < 6} onClick={onMfa}>Verify</button>
              <button className="btn full" style={{ marginTop: 6 }} onClick={() => { setChallenge(null); setCode(""); }}>Back</button>
            </div>
          )}
          {demo?.enabled ? (
            <div className="demo-note"><b>Demo environment:</b> every person, photo and record here is fictional. All demo accounts share the password <span className="mono">{demo.password}</span>. Demo credentials are disabled automatically outside demo mode.</div>
          ) : demo ? (
            <div className="demo-note">Forgot your password? Contact your institution administrator to reset it.</div>
          ) : null}
        </div>
      </div>
    </div>
  );
}
