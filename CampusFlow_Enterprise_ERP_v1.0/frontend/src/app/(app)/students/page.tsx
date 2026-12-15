"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { useAuth } from "@/lib/auth";
import { money } from "@/lib/format";
import { PageTitle, Panel, Photo, Pill, Table } from "@/components/ui";

export type StudentRow = { id: string; admissionNo: string; firstName: string; lastName: string; gender: string; status: string; hosteller: boolean; usesTransport: boolean; isSample: boolean; className?: string; sectionName?: string; sectionId?: string; rollNo?: number; campus?: string; outstanding: number; photoUrl?: string };
type Page = { items: StudentRow[]; total: number; page: number; size: number };
type Section = { id: string; name: string; className: string };

export default function Students() {
  const { can } = useAuth();
  const router = useRouter();
  const [q, setQ] = useState("");
  const [sectionId, setSection] = useState("");
  const [status, setStatus] = useState("ENROLLED");
  const [page, setPage] = useState(0);
  const sections = useGet<Section[]>("/academic/sections");
  const list = useGet<Page>("/students", { q, sectionId, status, page, size: 25 });
  const pages = list.data ? Math.max(1, Math.ceil(list.data.total / list.data.size)) : 1;
  return (
    <div className="page">
      <PageTitle title="Student directory" intro="Every student you are allowed to see, with class, dues and services. Records outside your scope are not returned by the server."
        actions={can("student.create") && <Link className="btn primary" href="/students/new">＋ Admit a student</Link>} />
      <div className="toolbar">
        <div className="filters">
          <input placeholder="Search name, admission no…" aria-label="Search students" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} />
          <select aria-label="Class" value={sectionId} onChange={(e) => { setSection(e.target.value); setPage(0); }}>
            <option value="">All classes</option>
            {sections.data?.map((s) => <option key={s.id} value={s.id}>{s.className} {s.name}</option>)}
          </select>
          <select aria-label="Status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
            {["ENROLLED", "WITHDRAWN", "TRANSFERRED", "GRADUATED", "ALUMNI", ""].map((s) => <option key={s} value={s}>{s ? s[0] + s.slice(1).toLowerCase() : "Any status"}</option>)}
          </select>
        </div>
        <small className="muted">{list.data ? `${list.data.total} students` : ""}</small>
      </div>
      <Panel pad={false}>
        <Table rows={list.data?.items} onRow={(s) => router.push(`/students/${s.id}`)} empty="No students match these filters." cols={[
          { key: "name", label: "Student", render: (s) => <span className="person"><Photo src={s.photoUrl} name={`${s.firstName} ${s.lastName}`} sample={s.isSample} /><span><b>{s.firstName} {s.lastName}</b><br /><small className="muted mono">{s.admissionNo}</small></span></span> },
          { key: "className", label: "Class", render: (s) => s.className ? `${s.className} ${s.sectionName ?? ""}` : "—" },
          { key: "rollNo", label: "Roll", num: true, render: (s) => s.rollNo ?? "—" },
          { key: "campus", label: "Campus", render: (s) => s.campus ?? "—" },
          { key: "services", label: "Services", render: (s) => <span className="btn-row">{s.hosteller && <span className="pill purple">Hostel</span>}{s.usesTransport && <span className="pill sky">Transport</span>}</span> },
          { key: "outstanding", label: "Dues", num: true, render: (s) => s.outstanding > 0 ? <b style={{ color: "var(--maroon)" }}>{money(s.outstanding)}</b> : <span className="muted">Clear</span> },
          { key: "status", label: "Status", render: (s) => <Pill status={s.status} /> },
        ]} />
      </Panel>
      <div className="spread" style={{ marginTop: 8 }}>
        <small className="muted">Page {page + 1} of {pages}</small>
        <div className="btn-row"><button className="btn sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button><button className="btn sm" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</button></div>
      </div>
    </div>
  );
}
