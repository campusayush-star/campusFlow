"use client";
import Link from "next/link";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, humanize, money, moneyShort } from "@/lib/format";
import { Banner, Metric, Modal, PageTitle, Panel, Table } from "@/components/ui";
import { barOption, Chart, PALETTE } from "@/components/chart";
import { FeesView } from "@/components/student-views";
import type { StudentRow } from "../students/page";
import { StudentLookup } from "@/components/student-lookup";

type Summary = { byCategory: { category: string; billed: number; collected: number }[]; monthly: { month: string; collected: number; receipts: number }[]; totals: Record<string, number>; recentReceipts: { id: string; receiptNo: string; amount: number; method: string; issuedAt: string; student: string }[] };

export default function Collections() {
  const { can } = useAuth();
  const s = useGet<Summary>("/fees/summary");
  const [student, setStudent] = useState<StudentRow | null>(null);
  const [counter, setCounter] = useState(false);
  const t = s.data?.totals ?? {};
  return (
    <div className="page">
      <PageTitle title="Fee collections" intro="Billing, collections and dues for the academic year. Receipts are created only from verified payments: online through the gateway, or at the counter by an authorised cashier."
        actions={can("fees.collect") && <button className="btn primary" onClick={() => setCounter(true)}>＋ Counter payment</button>} />
      <div className="metrics">
        <Metric label="Billed" value={moneyShort(t.billed)} note={`${moneyShort(t.concessions)} in concessions`} icon="₹" tone="blue" />
        <Metric label="Collected" value={moneyShort(t.collected)} note="Verified receipts" icon="✓" tone="green" />
        <Metric label="Outstanding" value={moneyShort(t.outstanding)} note={`${moneyShort(t.overdue)} already overdue`} icon="!" tone="maroon" />
        <Metric label="Late fines" value={moneyShort(t.fines)} note="Posted to ledgers" icon="⏱" tone="yellow" />
      </div>
      <StudentLookup onPick={setStudent} />
      {student && <Panel title={`${student.firstName} ${student.lastName} · ${student.className ?? ""} ${student.sectionName ?? ""}`} actions={<button className="btn sm" onClick={() => setStudent(null)}>Close</button>}><FeesView studentId={student.id} /></Panel>}
      {s.data && (
        <div className="grid2" style={{ marginTop: 10 }}>
          <Panel title="Collections by month" meta="VERIFIED"><Chart label="Monthly collections" option={barOption(s.data.monthly.map((m) => m.month), [{ name: "Collected", data: s.data.monthly.map((m) => m.collected), color: PALETTE[2] }], { valueFormatter: (v) => money(v) })} /></Panel>
          <Panel title="Billed vs collected by category"><Chart label="By category" option={barOption(s.data.byCategory.map((c) => c.category.split(" (")[0]), [{ name: "Billed", data: s.data.byCategory.map((c) => c.billed), color: PALETTE[1] }, { name: "Collected", data: s.data.byCategory.map((c) => c.collected), color: PALETTE[0] }], { horizontal: true, valueFormatter: (v) => money(v) })} /></Panel>
        </div>
      )}
      <Panel title="Recent receipts" pad={false}>
        <Table rows={s.data?.recentReceipts} cols={[
          { key: "receiptNo", label: "Receipt", render: (r) => <Link className="mono" href={`/receipts/${r.id}`}>{r.receiptNo}</Link> }, { key: "student", label: "Student" },
          { key: "issuedAt", label: "Date", render: (r) => date(r.issuedAt) }, { key: "method", label: "Method", render: (r) => humanize(r.method) }, { key: "amount", label: "Amount", num: true, render: (r) => money(r.amount) },
        ]} />
      </Panel>
      {counter && <CounterPayment onClose={() => { setCounter(false); s.refetch(); }} />}
    </div>
  );
}

function CounterPayment({ onClose }: { onClose: () => void }) {
  const [st, setSt] = useState<StudentRow | null>(null);
  const [f, setF] = useState({ amount: "", mode: "CASH", reference: "" });
  const pay = useAction(() => api.post<{ receiptId?: string; receiptNo?: string }>("/payments/counter", { studentId: st!.id, ...f }), { success: (r) => `Receipt ${r.receiptNo ?? ""} issued`, invalidate: ["/fees", "/dashboard"], onDone: onClose });
  const needsRef = f.mode !== "CASH";
  return (
    <Modal open title="Record a counter payment" onClose={onClose} footer={<button className="btn primary" disabled={!st || !(Number(f.amount) > 0) || (needsRef && !f.reference) || pay.isPending} onClick={() => pay.mutate()}>Record & issue receipt</button>}>
      {!st ? <StudentLookup onPick={setSt} label="Student" /> : <div className="list-row"><span><b>{st.firstName} {st.lastName}</b> <small className="muted">{st.admissionNo} · due {money(st.outstanding)}</small></span><button className="btn sm" onClick={() => setSt(null)}>Change</button></div>}
      <div className="formgrid" style={{ marginTop: 8 }}>
        <div className="formfield"><label htmlFor="cp1">Amount (₹)</label><input id="cp1" type="number" min={1} value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="cp2">Mode</label><select id="cp2" value={f.mode} onChange={(e) => setF({ ...f, mode: e.target.value })}>{["CASH", "CHEQUE", "DD", "CARD_POS", "UPI", "BANK_TRANSFER"].map((m) => <option key={m} value={m}>{humanize(m)}</option>)}</select></div>
        <div className="formfield full"><label htmlFor="cp3">Reference {needsRef ? "(cheque / UTR / POS slip no., required)" : "(optional)"}</label><input id="cp3" value={f.reference} onChange={(e) => setF({ ...f, reference: e.target.value })} /></div>
      </div>
      <Banner tone="info">The amount is applied to the oldest dues first, including fines. Card numbers and bank credentials are never recorded here.</Banner>
    </Modal>
  );
}
