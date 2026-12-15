"use client";
import { useAuth } from "@/lib/auth";
import { ChildBar, WithChild } from "@/components/family";
import { FeesView } from "@/components/student-views";

export default function FamilyFees() {
  const { can } = useAuth();
  return (
    <div className="page">
      <ChildBar title="Fee centre" intro="Fee components, fines, receipts and secure online payment. Select the items to pay; a receipt is issued only after the payment is confirmed." />
      <WithChild>{(c) => <FeesView studentId={c.id} canPay={can("payment.initiate")} />}</WithChild>
    </div>
  );
}
