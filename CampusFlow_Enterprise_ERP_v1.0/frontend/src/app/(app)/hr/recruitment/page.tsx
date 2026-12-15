"use client";
import { useGet, useAction } from "@/lib/query";
import { api } from "@/lib/api";
import { date, humanize } from "@/lib/format";
import { PageTitle, Panel, Pill, Q } from "@/components/ui";

type R = { pipeline: { id: string; name: string; email: string; stage: string; opening: string; createdAt: string }[]; openings: { id: string; title: string; positions: number; status: string; department?: string; applicants: number }[] };
const STAGES = ["APPLIED", "SCREENING", "INTERVIEW", "SELECTED", "OFFERED", "JOINED", "REJECTED"];

export default function Recruitment() {
  const q = useGet<R>("/hr/recruitment");
  const move = useAction((v: { id: string; stage: string }) => api.post(`/hr/recruitment/applicants/${v.id}/stage`, { stage: v.stage }), { success: "Applicant moved", invalidate: ["/hr/recruitment"] });
  return (
    <div className="page">
      <PageTitle title="Recruitment" intro="Openings and applicants by stage. Moving a candidate to Joined does not create an employee automatically: HR completes onboarding from Add employee." />
      <Q q={q}>{(d) => (
        <>
          <div className="pagegrid" style={{ marginBottom: 10 }}>{d.openings.map((o) => <div key={o.id} className="info-card"><small>{o.department ?? "Opening"}</small><b>{o.title}</b><span className="small muted">{o.positions} positions · {o.applicants} applicants</span> <Pill status={o.status} /></div>)}</div>
          <div className="wf" style={{ gridTemplateColumns: `repeat(${STAGES.length}, minmax(150px,1fr))`, overflowX: "auto" }}>
            {STAGES.map((s) => (
              <Panel key={s} title={humanize(s)} meta={String(d.pipeline.filter((p) => p.stage === s).length)}>
                {d.pipeline.filter((p) => p.stage === s).map((p) => (
                  <div key={p.id} className="notice">
                    <b>{p.name}</b><p>{p.opening} · {date(p.createdAt, false)}</p>
                    <select aria-label={`Move ${p.name}`} value={p.stage} disabled={move.isPending} onChange={(e) => move.mutate({ id: p.id, stage: e.target.value })}>{STAGES.map((x) => <option key={x} value={x}>{humanize(x)}</option>)}</select>
                  </div>
                ))}
              </Panel>
            ))}
          </div>
        </>
      )}</Q>
    </div>
  );
}
