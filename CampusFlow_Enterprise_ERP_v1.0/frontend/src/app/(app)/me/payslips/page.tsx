"use client";
import { useRouter } from "next/navigation";
import { useGet } from "@/lib/query";
import { money, monthName } from "@/lib/format";
import { PageTitle, Panel, Table } from "@/components/ui";

type Slip = { id: string; year: number; month: number; gross: number; deductions: number; net: number; payableDays: number; lopDays: number; paidOn?: string };

export default function MyPayslips() {
  const router = useRouter();
  const q = useGet<Slip[]>("/payroll/payslips/me");
  return (
    <div className="page">
      <PageTitle title="My payslips" intro="Payslips appear here after payroll for the month is approved and locked." />
      <Panel pad={false}><Table rows={q.data} onRow={(s) => router.push(`/payslips/${s.id}`)} empty="No payslips yet." cols={[
        { key: "month", label: "Month", render: (s) => <b>{monthName(s.year, s.month)}</b> }, { key: "payableDays", label: "Paid days", num: true, render: (s) => <>{s.payableDays}{s.lopDays ? <small className="muted"> ({s.lopDays} LOP)</small> : null}</> },
        { key: "gross", label: "Gross", num: true, render: (s) => money(s.gross) }, { key: "deductions", label: "Deductions", num: true, render: (s) => money(s.deductions) }, { key: "net", label: "Net pay", num: true, render: (s) => <b>{money(s.net)}</b> },
      ]} /></Panel>
    </div>
  );
}
