"use client";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Suspense, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useAuth } from "@/lib/auth";
import { activeItem, NAV, navFor, PORTAL_LABEL } from "@/lib/nav";
import { useGet } from "@/lib/query";
import { api } from "@/lib/api";
import { date, dateTime, initials } from "@/lib/format";
import { ErrorState, Loading } from "./ui";
import { ApiError } from "@/lib/api";

type Inbox = { id: string; subject: string; body: string; category: string; createdAt: string; readAt?: string }[];
type Notice = { id: string; title: string; body: string; audience: string; publishedAt: string };
type Evt = { id: string; title: string; location?: string; startsAt: string };

const RIGHT_RAIL = ["/dashboard", "/family", "/teacher", "/me"];

function greeting() {
  const h = Number(new Intl.DateTimeFormat("en-IN", { hour: "numeric", hour12: false, timeZone: "Asia/Kolkata" }).format(new Date()));
  return h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
}

export function AppShell({ children }: { children: ReactNode }) {
  const { me, ready, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (ready && !me) router.replace("/login");
  }, [ready, me, router]);

  if (!ready || !me) return <div style={{ padding: 40 }}><Loading rows={5} /></div>;
  return <Shell pathname={pathname} logout={async () => { await logout(); router.replace("/login"); }}>{children}</Shell>;
}

function Shell({ children, pathname, logout }: { children: ReactNode; pathname: string; logout: () => Promise<void> }) {
  const { me } = useAuth();
  const items = useMemo(() => navFor(me!), [me]);
  const current = activeItem(items, pathname);
  const inst = useGet<{ name: string; code: string }>(me!.institutionId ? "/institution" : null);
  const rail = RIGHT_RAIL.includes(pathname);
  // Cosmetic guard: a page whose menu entry the role does not have shows a clear refusal. The API enforces access regardless.
  const known = activeItem(NAV, pathname);
  const denied = !!known && !items.some((n) => n.key === known.key);
  const [menuOpen, setMenuOpen] = useState(false);
  const top = items.slice(0, 9);

  return (
    <div className="app">
      <a href="#main" className="skip">Skip to content</a>
      <header className="topbar">
        <Link href="/" className="brand" aria-label="CampusFlow home">
          <div className="brandmark">C</div>
          <div><div className="brandname">campus<span>flow</span></div><small>{inst.data?.name ?? "EDUCATION ERP + HRMS"}</small></div>
        </Link>
        <nav className="topnav" aria-label="Main">
          {top.map((n) => (
            <Link key={n.key} href={n.href} className={current?.key === n.key ? "active" : ""} aria-current={current?.key === n.key ? "page" : undefined}>
              <span className="ico" aria-hidden>{n.icon}</span>{n.label}
            </Link>
          ))}
          {items.length > top.length && (
            <button className={items.slice(9).some((n) => n.key === current?.key) ? "active" : ""} onClick={() => setMenuOpen((o) => !o)} aria-expanded={menuOpen}>
              <span className="ico" aria-hidden>⋯</span>More
            </button>
          )}
          {menuOpen && (
            <div className="dropdown" style={{ top: 58, right: 0, left: "auto", minWidth: 200 }} onMouseLeave={() => setMenuOpen(false)}>
              {items.slice(9).map((n) => <Link key={n.key} href={n.href} onClick={() => setMenuOpen(false)} className="searchres-link">{n.icon} &nbsp;{n.label}</Link>)}
            </div>
          )}
        </nav>
        <div className="topright">
          <GlobalSearch />
          <Bell />
          <div className="profile">
            <div className="avatar">{initials(me!.fullName)}</div>
            <div><b>{me!.fullName}</b><small>{PORTAL_LABEL[me!.portal] ?? me!.portal}</small></div>
          </div>
          <button className="btn" onClick={logout}>Logout</button>
        </div>
      </header>
      <div className={`layout${rail ? "" : " wide"}`}>
        <aside className="side" aria-label="Workspace">
          <div className="side-intro">
            <small>{(inst.data?.code ?? "PLATFORM") + " · " + (PORTAL_LABEL[me!.portal] ?? "").toUpperCase()}</small>
            <b>{greeting()}, {me!.fullName.split(" ")[0]}</b>
            <span>{me!.roles.join(", ")}</span>
          </div>
          {current?.children && current.children.length > 0 && (
            <div className="panel">
              <div className="ph"><h3>{current.label}</h3><small>SECTION</small></div>
              <div className="pb"><div className="side-links">
                {current.children.map((c) => {
                  const active = pathname === c.href.split("?")[0];
                  return <Link key={c.href} href={c.href} className={active ? "active" : ""} aria-current={active ? "page" : undefined}><span>{c.label}</span><span className="count">›</span></Link>;
                })}
              </div></div>
            </div>
          )}
          <div className="panel">
            <div className="ph"><h3>Workspace menu</h3><small>{items.length} AREAS</small></div>
            <div className="pb"><div className="side-links">
              {items.map((n) => (
                <Link key={n.key} href={n.href} className={current?.key === n.key ? "active" : ""}><span>{n.icon} &nbsp; {n.label}</span><span className="count">›</span></Link>
              ))}
            </div></div>
          </div>
          <div className="side-help">
            <b>Need help with your portal?</b>
            <p>Contact your institution office or portal administrator. Every action you take here is recorded in the audit trail.</p>
          </div>
        </aside>
        <main className="main" id="main">{denied
          ? <div className="page"><ErrorState error={new ApiError(403, { detail: "Your role does not include this area. Ask your administrator if you need access." })} /></div>
          : <Suspense fallback={<Loading />}>{children}</Suspense>}</main>
        {rail && <RightRail />}
      </div>
    </div>
  );
}

function RightRail() {
  const notices = useGet<Notice[]>("/communication/notices");
  const events = useGet<Evt[]>("/communication/events");
  return (
    <aside className="right" aria-label="Notices and schedule">
      <div className="panel">
        <div className="ph"><h3>Important notices</h3><small>INSTITUTION</small></div>
        <div className="pb">
          {notices.isLoading ? <Loading /> : (notices.data ?? []).slice(0, 4).map((n) => (
            <div className="notice" key={n.id}><b>{n.title}</b><p>{n.body}</p><small>{date(n.publishedAt)} · {n.audience.toLowerCase()}</small></div>
          ))}
          {notices.data?.length === 0 && <p className="muted small">No notices published.</p>}
        </div>
      </div>
      <div className="panel">
        <div className="ph"><h3>Upcoming schedule</h3><small>CALENDAR</small></div>
        <div className="pb">
          {events.isLoading ? <Loading /> : (events.data ?? []).slice(0, 5).map((e) => (
            <div className="notice" key={e.id}><b>{e.title}</b><small>{dateTime(e.startsAt)}{e.location ? ` · ${e.location}` : ""}</small></div>
          ))}
          {events.data?.length === 0 && <p className="muted small">Nothing scheduled.</p>}
        </div>
      </div>
    </aside>
  );
}

function Bell() {
  const [open, setOpen] = useState(false);
  const qc = useQueryClient();
  const inbox = useGet<Inbox>("/communication/inbox", undefined, { refetchInterval: 60_000 });
  const unread = (inbox.data ?? []).filter((n) => !n.readAt).length;
  const markRead = async (id: string) => {
    await api.post(`/communication/inbox/${id}/read`);
    qc.invalidateQueries({ queryKey: ["/communication/inbox"] });
  };
  return (
    <div style={{ position: "relative" }}>
      <button className="iconbtn" aria-label={`Notifications, ${unread} unread`} aria-expanded={open} onClick={() => setOpen((o) => !o)}>
        🔔{unread > 0 && <span className="dot">{unread > 9 ? "9+" : unread}</span>}
      </button>
      {open && (
        <div className="dropdown" style={{ width: 330, right: 0 }} role="dialog" aria-label="Notifications">
          <div className="spread" style={{ padding: "6px 8px" }}><b className="small">Notifications</b><button className="btn sm" onClick={() => setOpen(false)}>Close</button></div>
          {(inbox.data ?? []).length === 0 && <p className="muted small" style={{ padding: 8 }}>You are all caught up.</p>}
          {(inbox.data ?? []).slice(0, 12).map((n) => (
            <div key={n.id} className="notif" style={{ opacity: n.readAt ? 0.6 : 1 }}>
              <b>{n.subject}</b><p>{n.body}</p>
              <div className="spread"><small className="muted">{dateTime(n.createdAt)}</small>{!n.readAt && <button className="btn sm" onClick={() => markRead(n.id)}>Mark read</button>}</div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

type StudentHit = { id: string; firstName: string; lastName: string; className?: string; sectionName?: string; admissionNo: string };

function GlobalSearch() {
  const { me, can } = useAuth();
  const router = useRouter();
  const [q, setQ] = useState("");
  const [hits, setHits] = useState<StudentHit[]>([]);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const pages = useMemo(() => navFor(me!).flatMap((n) => [{ label: n.label, href: n.href }, ...(n.children ?? [])]), [me]);
  const canStudents = can("student.read") && me!.portal !== "PARENT" && me!.portal !== "STUDENT";

  useEffect(() => {
    if (timer.current) clearTimeout(timer.current);
    if (!canStudents || q.trim().length < 2) { setHits([]); return; }
    timer.current = setTimeout(async () => {
      try { setHits((await api.get<{ items: StudentHit[] }>("/students", { q: q.trim(), size: 6 })).items); } catch { setHits([]); }
    }, 250);
  }, [q, canStudents]);

  const pageHits = q.trim().length >= 2 ? pages.filter((p) => p.label.toLowerCase().includes(q.toLowerCase())).slice(0, 5) : [];
  const go = (href: string) => { setQ(""); router.push(href); };

  return (
    <div style={{ position: "relative" }}>
      <input className="topsearch" placeholder={canStudents ? "Search students, pages…" : "Search pages…"} aria-label="Search" value={q}
        onChange={(e) => setQ(e.target.value)} onKeyDown={(e) => { if (e.key === "Escape") setQ(""); }} />
      {(hits.length > 0 || pageHits.length > 0) && (
        <div className="dropdown searchres" style={{ width: 300 }}>
          {pageHits.map((p) => <a key={p.href} href={p.href} onClick={(e) => { e.preventDefault(); go(p.href); }}>↪ {p.label}</a>)}
          {hits.map((s) => (
            <a key={s.id} href={`/students/${s.id}`} onClick={(e) => { e.preventDefault(); go(`/students/${s.id}`); }}>
              ♙ {s.firstName} {s.lastName} <small className="muted">· {s.className} {s.sectionName} · {s.admissionNo}</small>
            </a>
          ))}
        </div>
      )}
    </div>
  );
}
