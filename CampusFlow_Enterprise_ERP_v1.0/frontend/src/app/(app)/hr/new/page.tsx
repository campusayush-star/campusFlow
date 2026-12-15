"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { humanize, today } from "@/lib/format";
import { Banner, PageTitle, Panel } from "@/components/ui";
import type { Ref } from "../page";

const CATS = ["TEACHING", "ADMINISTRATIVE", "FINANCE", "HR", "IT", "LIBRARY", "TRANSPORT", "SECURITY", "HOUSEKEEPING", "MAINTENANCE", "HOSTEL", "MEDICAL", "COUNSELLING", "SUPPORT"];
const ROLES = ["", "TEACHER", "STAFF", "ACCOUNTANT", "HR_MANAGER", "LIBRARIAN", "TRANSPORT_MANAGER", "HOSTEL_WARDEN", "EXAM_CONTROLLER", "ADMISSION_COUNSELLOR", "DRIVER", "HOD"];

export default function NewEmployee() {
  const router = useRouter();
  const ref = useGet<Ref>("/hr/reference");
  const emps = useGet<{ id: string; name: string }[]>("/hr/employees");
  const [f, setF] = useState({ firstName: "", lastName: "", email: "", phone: "", dateOfBirth: "", gender: "FEMALE", staffCategory: "TEACHING", departmentId: "", designationId: "", reportingManagerId: "", campusId: "", joiningDate: today(), employmentType: "PERMANENT", workLocation: "", bankAccount: "", bankIfsc: "", emergencyContactName: "", emergencyContactPhone: "", shiftId: "", monthlyBasic: "", portalRoleCode: "" });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const nul = (v: string) => v || null;
  const save = useAction(() => api.post<{ id: string; employeeCode: string }>("/hr/employees", {
    ...f, email: nul(f.email), dateOfBirth: nul(f.dateOfBirth), departmentId: nul(f.departmentId), designationId: nul(f.designationId), reportingManagerId: nul(f.reportingManagerId),
    shiftId: nul(f.shiftId), monthlyBasic: f.monthlyBasic ? Number(f.monthlyBasic) : null, portalRoleCode: nul(f.portalRoleCode),
  }), { success: (r) => `Employee ${r.employeeCode} created`, invalidate: ["/hr"], onDone: (r) => router.push(`/hr/${r.id}`) });
  const t = (k: keyof typeof f, label: string, type = "text") => <div className="formfield"><label htmlFor={`n-${k}`}>{label}</label><input id={`n-${k}`} type={type} value={f[k]} onChange={set(k)} /></div>;
  return (
    <div className="page">
      <PageTitle title="Add an employee" intro="Creates the employee record and, if you choose a portal role, a login that must change its password on first sign-in. Bank details are encrypted at rest." />
      <Panel title="Person"><div className="formgrid">
        {t("firstName", "First name *")}{t("lastName", "Last name *")}{t("email", "Email", "email")}{t("phone", "Phone")}{t("dateOfBirth", "Date of birth", "date")}
        <div className="formfield"><label htmlFor="n-g">Gender</label><select id="n-g" value={f.gender} onChange={set("gender")}><option value="FEMALE">Female</option><option value="MALE">Male</option><option value="OTHER">Other</option></select></div>
        {t("emergencyContactName", "Emergency contact")}{t("emergencyContactPhone", "Emergency phone")}
      </div></Panel>
      <Panel title="Role & placement"><div className="formgrid">
        <div className="formfield"><label htmlFor="n-c">Staff category *</label><select id="n-c" value={f.staffCategory} onChange={set("staffCategory")}>{CATS.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}</select></div>
        <div className="formfield"><label htmlFor="n-d">Designation</label><select id="n-d" value={f.designationId} onChange={set("designationId")}><option value="">Choose…</option>{ref.data?.designations.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="n-dp">Department</label><select id="n-dp" value={f.departmentId} onChange={set("departmentId")}><option value="">Choose…</option>{ref.data?.departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="n-cp">Campus *</label><select id="n-cp" value={f.campusId} onChange={set("campusId")}><option value="">Choose…</option>{ref.data?.campuses.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="n-m">Reports to</label><select id="n-m" value={f.reportingManagerId} onChange={set("reportingManagerId")}><option value="">None</option>{emps.data?.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="n-t">Employment type</label><select id="n-t" value={f.employmentType} onChange={set("employmentType")}>{["PERMANENT", "CONTRACT", "PROBATION", "VISITING", "PART_TIME"].map((c) => <option key={c} value={c}>{humanize(c)}</option>)}</select></div>
        {t("joiningDate", "Joining date *", "date")}
        <div className="formfield"><label htmlFor="n-s">Shift</label><select id="n-s" value={f.shiftId} onChange={set("shiftId")}><option value="">Default</option>{ref.data?.shifts.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</select></div>
        <div className="formfield"><label htmlFor="n-r">Portal access</label><select id="n-r" value={f.portalRoleCode} onChange={set("portalRoleCode")}>{ROLES.map((c) => <option key={c} value={c}>{c ? humanize(c) : "No login"}</option>)}</select></div>
      </div></Panel>
      <Panel title="Pay"><div className="formgrid">{t("monthlyBasic", "Monthly basic (₹)", "number")}{t("bankAccount", "Bank account")}{t("bankIfsc", "IFSC")}</div></Panel>
      {save.error && <Banner tone="danger">{save.error.message}</Banner>}
      <div className="btn-row" style={{ marginTop: 10 }}><button className="btn primary" disabled={!f.firstName || !f.lastName || !f.campusId || save.isPending} onClick={() => save.mutate()}>Create employee</button><button className="btn" onClick={() => router.back()}>Cancel</button></div>
    </div>
  );
}
