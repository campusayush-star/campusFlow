"use client";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { date, humanize, money, today } from "@/lib/format";
import { Banner, Modal, PageTitle, Panel, Pill, Table } from "@/components/ui";

type Exp = { id: string; voucherNo: string; description: string; billNo?: string; amount: number; expenseDate: string; paymentMode: string; status: string; category: string; vendor?: string; submittedBy: string; submittedById: string; approvedBy?: string; approvedAt?: string; budgetWarning?: string };
export type Masters = { vendors: { id: string; name: string; serviceType?: string }[]; departments: { id: string; name: string }[]; categories: { id: string; code: string; name: string }[] };

export default function Expenses() {
  const { me, can } = useAuth();
  const [status, setStatus] = useState("");
  const q = useGet<Exp[]>("/finance/expenses", { status });
  const [adding, setAdding] = useState(false);
  const [deciding, setDeciding] = useState<Exp | null>(null);
  const paid = useAction((id: string) => api.post(`/finance/expenses/${id}/paid`), { success: "Marked as paid and posted to the cash book", invalidate: ["/finance"] });
  return (
    <div className="page">
      <PageTitle title="Expenses & vouchers" intro="Maker–checker: the person who raises a voucher can never approve it. Approved vouchers are paid separately and only then reach the cash book."
        actions={can("expense.create") && <button className="btn primary" onClick={() => setAdding(true)}>＋ New voucher</button>} />
      <div className="toolbar"><div className="filters">
        <select aria-label="Status" value={status} onChange={(e) => setStatus(e.target.value)}>{["", "SUBMITTED", "APPROVED", "PAID", "REJECTED"].map((s) => <option key={s} value={s}>{s ? humanize(s) : "All statuses"}</option>)}</select>
      </div></div>
      <Panel pad={false}>
        <Table rows={q.data} empty="No vouchers." cols={[
          { key: "voucherNo", label: "Voucher", render: (e) => <><b className="mono">{e.voucherNo}</b><br /><small className="muted">{date(e.expenseDate)}</small></> },
          { key: "description", label: "Particulars", render: (e) => <>{e.description}<br /><small className="muted">{e.category}{e.vendor ? ` · ${e.vendor}` : ""}{e.billNo ? ` · bill ${e.billNo}` : ""}</small></> },
          { key: "submittedBy", label: "Raised / approved", render: (e) => <>{e.submittedBy}<br /><small className="muted">{e.approvedBy ? `✓ ${e.approvedBy}` : "—"}</small></> },
          { key: "paymentMode", label: "Mode", render: (e) => humanize(e.paymentMode) }, { key: "amount", label: "Amount", num: true, render: (e) => <b>{money(e.amount)}</b> },
          { key: "status", label: "Status", render: (e) => <Pill status={e.status} /> },
          { key: "act", label: "", render: (e) => {
            if (e.status === "SUBMITTED" && can("expense.approve")) return e.submittedById === me?.id ? <small className="muted">Needs another approver</small> : <button className="btn sm" onClick={() => setDeciding(e)}>Review</button>;
            if (e.status === "APPROVED" && can("expense.create")) return <button className="btn sm" disabled={paid.isPending} onClick={() => paid.mutate(e.id)}>Mark paid</button>;
            return null;
          } },
        ]} />
      </Panel>
      {adding && <NewExpense onClose={() => { setAdding(false); q.refetch(); }} />}
      {deciding && <Decide e={deciding} onClose={() => { setDeciding(null); q.refetch(); }} />}
    </div>
  );
}

function NewExpense({ onClose }: { onClose: () => void }) {
  const m = useGet<Masters>("/finance/masters");
  const [f, setF] = useState({ categoryId: "", departmentId: "", vendorId: "", description: "", billNo: "", amount: "", expenseDate: today(), paymentMode: "BANK_TRANSFER" });
  const save = useAction(() => api.post<{ voucherNo: string; budget?: { hasBudget: boolean; overBudget?: boolean } }>("/finance/expenses", { ...f, amount: Number(f.amount), departmentId: f.departmentId || null, vendorId: f.vendorId || null }),
    { success: (r) => `Voucher ${r.voucherNo} sent for approval${r.budget?.overBudget ? ". Warning: this takes the category over its budget." : ""}`, onDone: onClose });
  return (
    <Modal open title="New expense voucher" onClose={onClose} width={620} footer={<button className="btn primary" disabled={!f.categoryId || !f.description || !(Number(f.amount) > 0) || save.isPending} onClick={() => save.mutate()}>Submit for approval</button>}>
      <div className="formgrid">
        <div className="formfield"><label htmlFor="e1">Category</label><select id="e1" value={f.categoryId} onChange={(e) => setF({ ...f, categoryId: e.target.value })}><option value="">Choose…</option>{m.data?.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="e2">Department</label><select id="e2" value={f.departmentId} onChange={(e) => setF({ ...f, departmentId: e.target.value })}><option value="">None</option>{m.data?.departments.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="e3">Vendor</label><select id="e3" value={f.vendorId} onChange={(e) => setF({ ...f, vendorId: e.target.value })}><option value="">None</option>{m.data?.vendors.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="e4">Bill number</label><input id="e4" value={f.billNo} onChange={(e) => setF({ ...f, billNo: e.target.value })} /></div>
        <div className="formfield full"><label htmlFor="e5">Description</label><input id="e5" value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="e6">Amount (₹)</label><input id="e6" type="number" min={1} value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="e7">Bill date</label><input id="e7" type="date" max={today()} value={f.expenseDate} onChange={(e) => setF({ ...f, expenseDate: e.target.value })} /></div>
        <div className="formfield"><label htmlFor="e8">Payment mode</label><select id="e8" value={f.paymentMode} onChange={(e) => setF({ ...f, paymentMode: e.target.value })}>{["BANK_TRANSFER", "CHEQUE", "CASH", "UPI"].map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select></div>
      </div>
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
    </Modal>
  );
}

function Decide({ e, onClose }: { e: Exp; onClose: () => void }) {
  const [note, setNote] = useState("");
  const go = useAction((approve: boolean) => api.post(`/finance/expenses/${e.id}/decision`, { approve, note }), { success: "Decision recorded", onDone: onClose });
  return (
    <Modal open title={`Review voucher ${e.voucherNo}`} onClose={onClose} footer={<>
      <button className="btn danger" disabled={!note.trim() || go.isPending} onClick={() => go.mutate(false)}>Reject</button>
      <button className="btn primary" disabled={go.isPending} onClick={() => go.mutate(true)}>Approve</button></>}>
      <dl className="kv"><dt>Particulars</dt><dd>{e.description}</dd><dt>Category</dt><dd>{e.category}</dd><dt>Vendor</dt><dd>{e.vendor ?? "—"}</dd><dt>Amount</dt><dd><b>{money(e.amount)}</b></dd><dt>Raised by</dt><dd>{e.submittedBy}</dd></dl>
      <div className="formfield full"><label htmlFor="dn">Note (required to reject)</label><textarea id="dn" rows={2} value={note} onChange={(ev) => setNote(ev.target.value)} /></div>
    </Modal>
  );
}
