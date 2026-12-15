"use client";
import { useState } from "react";
import { useGet } from "@/lib/query";
import { money } from "@/lib/format";
import type { StudentRow } from "@/app/(app)/students/page";

export function StudentLookup({ onPick, label = "Find a student's fee account" }: { onPick: (s: StudentRow) => void; label?: string }) {
  const [q, setQ] = useState("");
  const res = useGet<{ items: StudentRow[] }>(q.trim().length >= 2 ? "/students" : null, { q: q.trim(), size: 8 });
  return (
    <div className="toolbar" style={{ position: "relative" }}>
      <input style={{ width: 340 }} placeholder={`${label}: name or admission no.`} aria-label={label} value={q} onChange={(e) => setQ(e.target.value)} />
      {q.trim().length >= 2 && res.data && (
        <div className="searchres" style={{ width: 380 }}>
          {res.data.items.length === 0 && <span className="small muted" style={{ padding: 8 }}>No students found</span>}
          {res.data.items.map((s) => <a key={s.id} href="#" onClick={(e) => { e.preventDefault(); onPick(s); setQ(""); }}>{s.firstName} {s.lastName} <small className="muted">· {s.className} {s.sectionName} · {s.admissionNo} · due {money(s.outstanding)}</small></a>)}
        </div>
      )}
    </div>
  );
}

