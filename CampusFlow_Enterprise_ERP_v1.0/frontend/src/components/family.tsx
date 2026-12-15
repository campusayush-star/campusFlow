"use client";
import { useEffect, useState } from "react";
import { useGet } from "@/lib/query";
import { useAuth } from "@/lib/auth";
import { Empty, Loading, Photo } from "./ui";

export type Child = { id: string; firstName: string; lastName: string; admissionNo: string; isSample: boolean; className?: string; sectionName?: string; hosteller: boolean; usesTransport: boolean; photoUrl?: string };
const KEY = "cf.child";

/** The student the family portal is showing: the student themself, or the parent's selected child (remembered per browser). */
export function useChild() {
  const { me } = useAuth();
  const parent = me?.portal === "PARENT";
  const kids = useGet<Child[]>(parent ? "/students/my-children" : null);
  const self = useGet<{ id: string; firstName: string; lastName: string; admissionNo: string; isSample: boolean; photoUrl?: string; hosteller: boolean; usesTransport: boolean; enrolment: { status: string; className: string; sectionName: string }[] }>(!parent && me?.studentId ? `/students/${me.studentId}` : null);
  const [sel, setSel] = useState<string | null>(null);
  useEffect(() => { setSel(typeof window !== "undefined" ? window.localStorage.getItem(KEY) : null); }, []);
  const choose = (id: string) => { setSel(id); window.localStorage.setItem(KEY, id); };
  let children: Child[] = kids.data ?? [];
  if (!parent && self.data) {
    const e = self.data.enrolment.find((x) => x.status === "ACTIVE");
    children = [{ ...self.data, className: e?.className, sectionName: e?.sectionName }];
  }
  const child = children.find((c) => c.id === sel) ?? children[0] ?? null;
  return { child, children, choose, parent, loading: kids.isLoading || self.isLoading };
}

export function ChildBar({ title, intro }: { title: string; intro?: string }) {
  const { child, children, choose, parent } = useChild();
  return (
    <div className="spread" style={{ alignItems: "center", marginBottom: 12 }}>
      <div><h1 style={{ fontSize: 19, margin: "0 0 3px" }}>{title}</h1>{intro && <p className="muted" style={{ fontSize: 10.5, margin: 0 }}>{intro}</p>}</div>
      {child && (
        <div className="person">
          <Photo src={child.photoUrl} name={`${child.firstName} ${child.lastName}`} sample={child.isSample} size={40} />
          {parent && children.length > 1 ? (
            <select aria-label="Choose child" value={child.id} onChange={(e) => choose(e.target.value)}>{children.map((c) => <option key={c.id} value={c.id}>{c.firstName} {c.lastName} · {c.className} {c.sectionName}</option>)}</select>
          ) : <span><b>{child.firstName} {child.lastName}</b><br /><small className="muted">{child.className} {child.sectionName} · {child.admissionNo}</small></span>}
        </div>
      )}
    </div>
  );
}

export function WithChild({ children }: { children: (c: Child) => React.ReactNode }) {
  const { child, loading } = useChild();
  if (loading) return <Loading />;
  if (!child) return <Empty title="No student is linked to this account">Please contact the school office to link your child.</Empty>;
  return <>{children(child)}</>;
}
