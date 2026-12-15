"use client";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { Banner, PageTitle, Panel } from "@/components/ui";

const phone = z.string().trim().regex(/^[0-9+ -]{8,16}$/, "Enter a valid phone number");
const schema = z.object({
  firstName: z.string().trim().min(1, "Required").max(100), lastName: z.string().trim().min(1, "Required").max(100),
  dateOfBirth: z.string().min(1, "Required").refine((d) => new Date(d) < new Date(), "Must be in the past"),
  gender: z.enum(["FEMALE", "MALE", "OTHER"]), email: z.union([z.literal(""), z.string().email("Invalid email")]), phone: z.string().optional(),
  address: z.string().optional(), city: z.string().optional(), bloodGroup: z.string().optional(), house: z.string().optional(), previousSchool: z.string().optional(), medicalInfo: z.string().optional(),
  campusId: z.string().uuid("Choose a campus"), sectionId: z.string().uuid("Choose a class"), hosteller: z.boolean(), usesTransport: z.boolean(),
  guardian: z.object({
    fullName: z.string().trim().min(1, "Required"), relation: z.enum(["FATHER", "MOTHER", "GUARDIAN"]), email: z.union([z.literal(""), z.string().email("Invalid email")]),
    phone, occupation: z.string().optional(), consentSms: z.boolean(), consentWhatsapp: z.boolean(), createPortalAccount: z.boolean(),
  }),
  guardianDataConsent: z.boolean().refine((v) => v, "Consent is required to store guardian data"),
});
type Form = z.infer<typeof schema>;
type Inst = { campuses: { id: string; name: string }[] };
type Section = { id: string; name: string; className: string; campusId: string; capacity: number; enrolled: number };

export default function AdmitStudent() {
  const router = useRouter();
  const inst = useGet<Inst>("/institution");
  const sections = useGet<Section[]>("/academic/sections");
  const { register, handleSubmit, watch, formState: { errors } } = useForm<Form>({
    resolver: zodResolver(schema),
    defaultValues: { gender: "FEMALE", email: "", hosteller: false, usesTransport: false, guardianDataConsent: false, guardian: { relation: "FATHER", email: "", consentSms: true, consentWhatsapp: false, createPortalAccount: true } } as Partial<Form>,
  });
  const campusId = watch("campusId");
  const admit = useAction((f: Form) => api.post<{ id: string; admissionNo: string }>("/students", { ...f, email: f.email || null, guardian: { ...f.guardian, email: f.guardian.email || null } }),
    { success: (r) => `Admitted with number ${r.admissionNo}`, invalidate: ["/students"], onDone: (r) => router.push(`/students/${r.id}`) });
  const err = (m?: string) => m ? <span className="err">{m}</span> : null;
  return (
    <div className="page">
      <PageTitle title="Admit a student" intro="Creates the student, the guardian, the enrolment and the fee allocation in one step. Admission numbers are issued by the server." />
      <form onSubmit={handleSubmit((f) => admit.mutate(f))} noValidate>
        <Panel title="Student">
          <div className="formgrid">
            <div className="formfield"><label htmlFor="fn">First name *</label><input id="fn" {...register("firstName")} />{err(errors.firstName?.message)}</div>
            <div className="formfield"><label htmlFor="ln">Last name *</label><input id="ln" {...register("lastName")} />{err(errors.lastName?.message)}</div>
            <div className="formfield"><label htmlFor="dob">Date of birth *</label><input id="dob" type="date" {...register("dateOfBirth")} />{err(errors.dateOfBirth?.message)}</div>
            <div className="formfield"><label htmlFor="g">Gender *</label><select id="g" {...register("gender")}><option value="FEMALE">Female</option><option value="MALE">Male</option><option value="OTHER">Other</option></select></div>
            <div className="formfield"><label htmlFor="em">Student email</label><input id="em" {...register("email")} />{err(errors.email?.message)}</div>
            <div className="formfield"><label htmlFor="bg">Blood group</label><input id="bg" {...register("bloodGroup")} /></div>
            <div className="formfield"><label htmlFor="ad">Address</label><input id="ad" {...register("address")} /></div>
            <div className="formfield"><label htmlFor="ct">City</label><input id="ct" {...register("city")} /></div>
            <div className="formfield"><label htmlFor="ps">Previous school</label><input id="ps" {...register("previousSchool")} /></div>
            <div className="formfield"><label htmlFor="hs">House</label><input id="hs" {...register("house")} /></div>
            <div className="formfield full"><label htmlFor="med">Medical notes</label><textarea id="med" rows={2} {...register("medicalInfo")} /></div>
          </div>
        </Panel>
        <Panel title="Placement">
          <div className="formgrid">
            <div className="formfield"><label htmlFor="cp">Campus *</label><select id="cp" {...register("campusId")}><option value="">Choose…</option>{inst.data?.campuses.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select>{err(errors.campusId?.message)}</div>
            <div className="formfield"><label htmlFor="sc">Class & section *</label><select id="sc" {...register("sectionId")}><option value="">Choose…</option>{sections.data?.filter((s) => !campusId || s.campusId === campusId).map((s) => <option key={s.id} value={s.id} disabled={s.enrolled >= s.capacity}>{s.className} {s.name} ({s.enrolled}/{s.capacity})</option>)}</select>{err(errors.sectionId?.message)}</div>
            <label className="check"><input type="checkbox" {...register("hosteller")} /> Hostel resident</label>
            <label className="check"><input type="checkbox" {...register("usesTransport")} /> Uses school transport</label>
          </div>
        </Panel>
        <Panel title="Primary guardian">
          <div className="formgrid">
            <div className="formfield"><label htmlFor="gn">Full name *</label><input id="gn" {...register("guardian.fullName")} />{err(errors.guardian?.fullName?.message)}</div>
            <div className="formfield"><label htmlFor="gr">Relation *</label><select id="gr" {...register("guardian.relation")}><option value="FATHER">Father</option><option value="MOTHER">Mother</option><option value="GUARDIAN">Guardian</option></select></div>
            <div className="formfield"><label htmlFor="gp">Mobile *</label><input id="gp" inputMode="tel" {...register("guardian.phone")} />{err(errors.guardian?.phone?.message)}</div>
            <div className="formfield"><label htmlFor="ge">Email</label><input id="ge" {...register("guardian.email")} />{err(errors.guardian?.email?.message)}</div>
            <div className="formfield"><label htmlFor="go">Occupation</label><input id="go" {...register("guardian.occupation")} /></div>
            <label className="check"><input type="checkbox" {...register("guardian.consentSms")} /> Consents to SMS</label>
            <label className="check"><input type="checkbox" {...register("guardian.consentWhatsapp")} /> Consents to WhatsApp</label>
            <label className="check"><input type="checkbox" {...register("guardian.createPortalAccount")} /> Create a parent portal account (needs email)</label>
          </div>
          <label className="check" style={{ marginTop: 8 }}><input type="checkbox" {...register("guardianDataConsent")} /> The guardian has consented to CampusFlow storing this personal data for the purposes of education and communication (DPDP Act).</label>
          {err(errors.guardianDataConsent?.message)}
        </Panel>
        {admit.error && <Banner tone="danger">{admit.error.message}</Banner>}
        <div className="btn-row" style={{ marginTop: 10 }}><button className="btn primary" type="submit" disabled={admit.isPending}>{admit.isPending ? "Admitting…" : "Admit student"}</button><button type="button" className="btn" onClick={() => router.back()}>Cancel</button></div>
      </form>
    </div>
  );
}
