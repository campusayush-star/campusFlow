"use client";
import { use } from "react";
import { useRouter } from "next/navigation";
import { useGet } from "@/lib/query";
import { money } from "@/lib/format";
import { Q } from "@/components/ui";

type Slip = { id: string; runStatus: string; year: number; month: number; code: string; employee: string; department?: string; designation?: string; workingDays: number; payableDays: number; lopDays: number; overtimeHours: number; gross: number; deductions: number; net: number; lines: { code: string; kind: string; name: string; amount: number }[]; bankAccount?: string; institution: string };

export default function Payslip({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const q = useGet<Slip>(`/payroll/payslips/${id}`);
  return (
    <div className="page">
      <Q q={q}>{(s) => {
        const earn = s.lines.filter((l) => l.kind === "EARNING");
        const ded = s.lines.filter((l) => l.kind !== "EARNING");
        const period = new Date(s.year, s.month - 1, 1).toLocaleDateString("en-IN", { month: "long", year: "numeric" });
        return (
          <>
            <div className="receipt" style={{ maxWidth: 720 }}>
              <div className="receipt-head"><div><b style={{ fontSize: 15 }}>{s.institution}</b><br /><small className="muted">Payslip for {period}</small></div><div style={{ textAlign: "right" }}><b>{s.employee}</b><br /><small className="mono">{s.code}</small></div></div>
              <dl className="kv" style={{ margin: "10px 0" }}><dt>Designation</dt><dd>{s.designation ?? "—"}</dd><dt>Department</dt><dd>{s.department ?? "—"}</dd><dt>Days</dt><dd>{s.payableDays} paid of {s.workingDays}{s.lopDays ? ` · ${s.lopDays} loss of pay` : ""}</dd><dt>Overtime</dt><dd>{s.overtimeHours} hours</dd><dt>Bank account</dt><dd className="mono">{s.bankAccount ?? "—"}</dd></dl>
              <div className="grid2">
                <div><b className="small">Earnings</b>{earn.map((l) => <div key={l.code} className="sumrow"><span>{l.name}</span><b>{money(l.amount, true)}</b></div>)}<div className="sumrow total"><span>Gross</span><b>{money(s.gross, true)}</b></div></div>
                <div><b className="small">Deductions</b>{ded.map((l) => <div key={l.code} className="sumrow"><span>{l.name}</span><b>{money(l.amount, true)}</b></div>)}<div className="sumrow total"><span>Total deductions</span><b>{money(s.deductions, true)}</b></div></div>
              </div>
              <div className="receipt-total"><span>Net pay</span><b>{money(s.net)}</b></div>
              {s.runStatus !== "LOCKED" && <p className="small" style={{ color: "var(--red)" }}>Draft: this payroll has not been locked yet.</p>}
              <p className="tiny muted">Computer-generated payslip from CampusFlow.</p>
            </div>
            <div className="btn-row no-print" style={{ justifyContent: "center", marginTop: 14 }}><button className="btn primary" onClick={() => window.print()}>Print or save as PDF</button><button className="btn" onClick={() => router.back()}>Back</button></div>
          </>
        );
      }}</Q>
    </div>
  );
}
