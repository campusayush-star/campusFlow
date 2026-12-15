"use client";
import Link from "next/link";
import { use, useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { useToast } from "@/components/toast";
import { dateTime, humanize, money, monthName } from "@/lib/format";
import { Banner, Confirm, Metric, PageTitle, Panel, Pill, Q, Table } from "@/components/ui";
import { barOption, Chart } from "@/components/chart";

type Slip = { id: string; code: string; employee: string; department?: string; category: string; workingDays: number; payableDays: number; lopDays: number; overtimeHours: number; gross: number; deductions: number; net: number; bankAccount?: string };
type Run = { id: string; period_year: number; period_month: number; status: string; working_days: number; employee_count: number; total_gross: number; total_deductions: number; total_net: number; created_by: string; submitted_by?: string; approved_at?: string; locked_at?: string; payslips: Slip[]; byDepartment: { department: string; employees: number; gross: number; net: number }[] };
type Step = "calculate" | "submit" | "approve" | "return" | "lock" | "cancel";

export default function RunDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { me, can } = useAuth();
  const toast = useToast();
  const q = useGet<Run>(`/payroll/runs/${id}`);
  const [step, setStep] = useState<Step | null>(null);
  const act = useAction((s: Step) => api.post(`/payroll/runs/${id}/${s}`, s === "return" ? { reason: "Returned for correction" } : {}), { success: "Payroll updated", invalidate: ["/payroll"], onDone: () => { setStep(null); q.refetch(); } });
  const bank = async () => { try { await api.download(`/payroll/runs/${id}/bank-export`, `bank-transfer-${id}.csv`); } catch (e) { toast((e as Error).message, "error"); } };
  const TEXT: Record<Step, [string, string]> = {
    calculate: ["Calculate payroll?", "Uses approved staff attendance, leave and current salary structures. You can recalculate until the run is submitted."],
    submit: ["Submit for approval?", "The run is frozen for review. A different authorised person must approve it."],
    approve: ["Approve this payroll?", "You confirm the totals are correct. Approval does not move any money."],
    return: ["Return for correction?", "The run goes back to the payroll officer."],
    lock: ["Lock and publish payslips?", "Locked runs can never be edited. Payslips become visible to employees."],
    cancel: ["Cancel this run?", "The run is kept for the audit trail but no payslips are issued."],
  };
  return (
    <div className="page">
      <Q q={q}>{(r) => {
        const preparedByMe = r.created_by === me?.id || r.submitted_by === me?.id;
        return (
          <>
            <PageTitle title={`Payroll · ${monthName(r.period_year, r.period_month)}`} intro={`${r.working_days} working days · ${r.employee_count} employees`} actions={<>
              <Pill status={r.status} />
              {can("payroll.prepare") && ["DRAFT", "CALCULATED"].includes(r.status) && <button className="btn" onClick={() => setStep("calculate")}>{r.status === "DRAFT" ? "Calculate" : "Recalculate"}</button>}
              {can("payroll.prepare") && r.status === "CALCULATED" && <button className="btn primary" onClick={() => setStep("submit")}>Submit for approval</button>}
              {can("payroll.approve") && r.status === "SUBMITTED" && (preparedByMe ? <small className="muted">You prepared this run, so another approver is needed</small> : <><button className="btn" onClick={() => setStep("return")}>Return</button><button className="btn primary" onClick={() => setStep("approve")}>Approve</button></>)}
              {can("payroll.approve") && r.status === "APPROVED" && <button className="btn primary" onClick={() => setStep("lock")}>Lock & publish</button>}
              {r.status === "LOCKED" && can("payroll.prepare") && <button className="btn primary" onClick={bank}>Download bank file</button>}
              {can("payroll.prepare") && ["DRAFT", "CALCULATED"].includes(r.status) && <button className="btn danger" onClick={() => setStep("cancel")}>Cancel</button>}
            </>} />
            {r.status === "LOCKED" && <Banner tone="info">Locked {dateTime(r.locked_at)}. The bank file is for you to upload to your bank&apos;s portal. CampusFlow does not initiate transfers.</Banner>}
            <div className="metrics" style={{ gridTemplateColumns: "repeat(3,1fr)" }}>
              <Metric label="Gross" value={money(r.total_gross)} icon="₹" tone="blue" />
              <Metric label="Deductions" value={money(r.total_deductions)} icon="−" tone="maroon" />
              <Metric label="Net pay" value={money(r.total_net)} icon="=" tone="green" />
            </div>
            {r.byDepartment?.length > 0 && <Panel title="Net pay by department"><Chart label="Net pay by department" height={180} option={barOption(r.byDepartment.map((d) => d.department), [{ name: "Net", data: r.byDepartment.map((d) => d.net) }], { horizontal: true, valueFormatter: (v) => money(v) })} /></Panel>}
            <Panel title="Payslips" pad={false}>
              <Table rows={r.payslips} empty="Calculate the run to generate payslips." cols={[
                { key: "employee", label: "Employee", render: (s) => <><Link href={`/payslips/${s.id}`}><b>{s.employee}</b></Link><br /><small className="muted">{s.code} · {s.department}</small></> },
                { key: "category", label: "Category", render: (s) => humanize(s.category) },
                { key: "payableDays", label: "Paid days", num: true, render: (s) => <>{s.payableDays}{s.lopDays ? <small className="muted"> ({s.lopDays} LOP)</small> : null}</> },
                { key: "overtimeHours", label: "OT hrs", num: true }, { key: "gross", label: "Gross", num: true, render: (s) => money(s.gross) },
                { key: "deductions", label: "Deductions", num: true, render: (s) => money(s.deductions) }, { key: "net", label: "Net", num: true, render: (s) => <b>{money(s.net)}</b> },
                { key: "bankAccount", label: "Account", render: (s) => <span className="mono tiny">{s.bankAccount ?? "—"}</span> },
              ]} />
            </Panel>
            {step && <Confirm open title={TEXT[step][0]} body={TEXT[step][1]} danger={step === "cancel"} busy={act.isPending} onClose={() => setStep(null)} onConfirm={() => act.mutate(step)} />}
          </>
        );
      }}</Q>
    </div>
  );
}
