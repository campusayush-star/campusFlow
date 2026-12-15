"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { useAuth } from "@/lib/auth";
import { humanize } from "@/lib/format";
import { PageTitle, Panel, Photo, Pill, Table } from "@/components/ui";

type Emp = { id: string; employeeCode: string; name: string; category: string; department?: string; designation?: string; email?: string; phone?: string; status: string; campus?: string; isSample: boolean; manager?: string; photoUrl?: string };
export type Ref = { shifts: { id: string; name: string; start: string; end: string }[]; designations: { id: string; name: string; category: string }[]; departments: { id: string; code: string; name: string }[]; campuses: { id: string; name: string }[]; categories: { category: string; count: number }[] };

export default function Directory() {
  const { can } = useAuth();
  const router = useRouter();
  const [q, setQ] = useState("");
  const [category, setCategory] = useState("");
  const ref = useGet<Ref>("/hr/reference");
  const list = useGet<Emp[]>("/hr/employees", { q, category });
  return (
    <div className="page">
      <PageTitle title="Staff directory" intro="Teaching, administrative, finance, transport, security, housekeeping and support staff across campuses." actions={can("employee.manage") && <Link className="btn primary" href="/hr/new">＋ Add employee</Link>} />
      <div className="toolbar"><div className="filters">
        <input placeholder="Search name, code, designation…" aria-label="Search staff" value={q} onChange={(e) => setQ(e.target.value)} />
        <select aria-label="Category" value={category} onChange={(e) => setCategory(e.target.value)}><option value="">All categories</option>{ref.data?.categories.map((c) => <option key={c.category} value={c.category}>{humanize(c.category)} ({c.count})</option>)}</select>
      </div><small className="muted">{list.data?.length ?? 0} people</small></div>
      <Panel pad={false}>
        <Table rows={list.data} onRow={(e) => router.push(`/hr/${e.id}`)} cols={[
          { key: "name", label: "Employee", render: (e) => <span className="person"><Photo src={e.photoUrl} name={e.name} sample={e.isSample} /><span><b>{e.name}</b><br /><small className="muted mono">{e.employeeCode}</small></span></span> },
          { key: "designation", label: "Role", render: (e) => <>{e.designation ?? "—"}<br /><small className="muted">{humanize(e.category)}</small></> },
          { key: "department", label: "Department", render: (e) => e.department ?? "—" }, { key: "campus", label: "Campus", render: (e) => e.campus ?? "—" },
          { key: "manager", label: "Reports to", render: (e) => e.manager ?? "—" }, { key: "phone", label: "Contact", render: (e) => <small>{e.phone}<br />{e.email}</small> },
          { key: "status", label: "Status", render: (e) => <Pill status={e.status} /> },
        ]} />
      </Panel>
    </div>
  );
}
