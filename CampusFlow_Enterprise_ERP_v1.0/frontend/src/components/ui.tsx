"use client";
import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { humanize, initials, toneOf } from "@/lib/format";
import { ApiError } from "@/lib/api";

export function PageTitle({ title, intro, actions }: { title: string; intro?: ReactNode; actions?: ReactNode }) {
  return (
    <div className="spread" style={{ alignItems: "flex-start", marginBottom: 12 }}>
      <div>
        <h1 style={{ fontSize: 19, margin: "0 0 3px", letterSpacing: "-.5px" }}>{title}</h1>
        {intro && <p className="muted" style={{ fontSize: 10.5, margin: 0, maxWidth: 720 }}>{intro}</p>}
      </div>
      {actions && <div className="btn-row no-print">{actions}</div>}
    </div>
  );
}

export function Page({ children }: { children: ReactNode }) { return <div className="page">{children}</div>; }

export function Panel({ title, meta, actions, children, pad = true }: { title?: ReactNode; meta?: ReactNode; actions?: ReactNode; children: ReactNode; pad?: boolean }) {
  return (
    <section className="panel">
      {(title || meta || actions) && (
        <div className="ph"><h3>{title}</h3><div className="btn-row">{meta && <small>{meta}</small>}{actions}</div></div>
      )}
      {pad ? <div className="pb">{children}</div> : children}
    </section>
  );
}

export function Metric({ label, value, note, icon, tone = "blue" }: { label: string; value: ReactNode; note?: ReactNode; icon: string; tone?: string }) {
  return (
    <div className="metric">
      <div className="metric-top"><span>{label}</span><span className={`metric-icon ${tone}`} aria-hidden>{icon}</span></div>
      <strong>{value}</strong>
      {note && <small>{note}</small>}
    </div>
  );
}

export function Pill({ status, label }: { status?: string | null; label?: string }) {
  return <span className={`pill ${toneOf(status)}`}>{label ?? humanize(status)}</span>;
}

export type Col<T> = { key: string; label: string; render?: (row: T) => ReactNode; num?: boolean; width?: number | string };

export function Table<T extends Record<string, unknown>>({ cols, rows, onRow, empty = "Nothing to show yet.", rowKey }: {
  cols: Col<T>[]; rows: T[] | undefined; onRow?: (r: T) => void; empty?: string; rowKey?: (r: T, i: number) => string;
}) {
  if (!rows) return <Loading rows={4} />;
  return (
    <div className="tablebox">
      <table>
        <thead><tr>{cols.map((c) => <th key={c.key} className={c.num ? "num" : ""} style={{ width: c.width }}>{c.label}</th>)}</tr></thead>
        <tbody>
          {rows.length === 0 && <tr><td colSpan={cols.length}><div className="state">{empty}</div></td></tr>}
          {rows.map((r, i) => (
            <tr key={rowKey ? rowKey(r, i) : String(r.id ?? i)} className={onRow ? "click" : ""} onClick={onRow ? () => onRow(r) : undefined}
              tabIndex={onRow ? 0 : undefined} onKeyDown={onRow ? (e) => { if (e.key === "Enter") onRow(r); } : undefined}>
              {cols.map((c) => <td key={c.key} className={c.num ? "num" : ""}>{c.render ? c.render(r) : String(r[c.key] ?? "—")}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function Loading({ rows = 3 }: { rows?: number }) {
  return <div className="stack" style={{ padding: 12 }} aria-busy="true" aria-label="Loading">{Array.from({ length: rows }).map((_, i) => <div key={i} className="skeleton" style={{ width: `${90 - i * 12}%` }} />)}</div>;
}

export function ErrorState({ error, retry }: { error: unknown; retry?: () => void }) {
  const e = error as ApiError;
  const forbidden = e?.status === 403;
  return (
    <div className="state error" role="alert">
      <b>{forbidden ? "You do not have access to this" : e?.status === 404 ? "Not found" : "Could not load this"}</b>
      <span>{e?.message ?? "Unexpected error"}</span>
      {retry && !forbidden && <div style={{ marginTop: 8 }}><button className="btn sm" onClick={retry}>Try again</button></div>}
    </div>
  );
}

/** Renders loading / error / content for a query result. */
export function Q<T>({ q, children }: { q: { data?: T; error: unknown; isLoading: boolean; refetch: () => unknown }; children: (d: T) => ReactNode }) {
  if (q.isLoading) return <Loading />;
  if (q.error) return <ErrorState error={q.error} retry={() => q.refetch()} />;
  if (q.data === undefined) return <Loading />;
  return <>{children(q.data)}</>;
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return <div className="state"><b>{title}</b>{children}</div>;
}

export function Banner({ tone = "info", children }: { tone?: "info" | "warn" | "danger" | "ok"; children: ReactNode }) {
  return <div className={`banner ${tone}`}>{children}</div>;
}

export function Modal({ title, open, onClose, children, footer, width }: { title: string; open: boolean; onClose: () => void; children: ReactNode; footer?: ReactNode; width?: number }) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", onKey);
    ref.current?.querySelector<HTMLElement>("input,select,textarea,button")?.focus();
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);
  if (!open) return null;
  return (
    <div className="modalback show" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title} ref={ref} style={width ? { width: `min(${width}px,100%)` } : undefined}>
        <div className="modalhead"><h2>{title}</h2><button className="close" onClick={onClose} aria-label="Close">×</button></div>
        {children}
        {footer && <div className="modalfoot">{footer}</div>}
      </div>
    </div>
  );
}

export function Tabs({ tabs, value, onChange }: { tabs: { key: string; label: string; hidden?: boolean }[]; value: string; onChange: (k: string) => void }) {
  return (
    <div className="tabs" role="tablist">
      {tabs.filter((t) => !t.hidden).map((t) => (
        <button key={t.key} role="tab" aria-selected={value === t.key} className={value === t.key ? "active" : ""} onClick={() => onChange(t.key)}>{t.label}</button>
      ))}
    </div>
  );
}

export function Field({ label, error, hint, children, full }: { label: string; error?: string; hint?: string; children: (id: string) => ReactNode; full?: boolean }) {
  const id = useId();
  return (
    <div className={`formfield${full ? " full" : ""}`}>
      <label htmlFor={id}>{label}</label>
      {children(id)}
      {error ? <span className="err">{error}</span> : hint ? <span className="hint">{hint}</span> : null}
    </div>
  );
}

/** Profile photo; sample illustrations are always labelled. */
export function Photo({ src, name, sample, size = 34 }: { src?: string | null; name?: string; sample?: boolean; size?: number }) {
  const [failed, setFailed] = useState(false);
  if (!src || failed) {
    return <span className="miniav" style={{ width: size, height: size, fontSize: Math.max(8, size / 3.2), borderRadius: size > 40 ? 12 : 7 }} aria-hidden>{initials(name)}</span>;
  }
  return (
    <span className="photo-wrap">
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img className="photo" src={src} alt={name ? `Photo of ${name}` : "Photo"} width={size} height={size} style={{ width: size, height: size, borderRadius: size > 40 ? 12 : 7 }} onError={() => setFailed(true)} />
      {sample && size >= 40 && <span className="sample-tag">SAMPLE</span>}
    </span>
  );
}

/** Maps stored photo keys to URLs: sample illustrations are static assets, real photos come back as signed URLs. */
export function photoUrl(key?: string | null, signed?: string | null) {
  if (signed) return signed;
  if (!key) return null;
  if (key.startsWith("sample:")) return "/samples/" + key.slice(7);
  return null;
}

export function Progress({ value, tone }: { value: number; tone?: "green" | "red" | "yellow" }) {
  const v = Math.max(0, Math.min(100, value));
  return <div className="progress" role="progressbar" aria-valuenow={Math.round(v)} aria-valuemin={0} aria-valuemax={100}><i className={tone} style={{ width: `${v}%`, background: tone === "green" ? "var(--green)" : tone === "red" ? "var(--red)" : tone === "yellow" ? "var(--yellow)" : undefined }} /></div>;
}

export function Confirm({ open, title, body, confirmLabel = "Confirm", danger, onConfirm, onClose, busy }: {
  open: boolean; title: string; body: ReactNode; confirmLabel?: string; danger?: boolean; onConfirm: () => void; onClose: () => void; busy?: boolean;
}) {
  return (
    <Modal open={open} title={title} onClose={onClose} footer={<>
      <button className="btn" onClick={onClose}>Cancel</button>
      <button className={`btn ${danger ? "maroon" : "primary"}`} disabled={busy} onClick={onConfirm}>{busy ? "Working…" : confirmLabel}</button>
    </>}>
      <div className="small" style={{ color: "#56657b" }}>{body}</div>
    </Modal>
  );
}
