"use client";
import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import { useAction } from "@/lib/query";
import { Banner, Modal } from "./ui";

/** Square crop chosen in the browser; the server re-validates the image, applies the crop and strips metadata. */
export function PhotoUpload({ studentId, onClose }: { studentId: string; onClose: () => void }) {
  const [file, setFile] = useState<File | null>(null);
  const [url, setUrl] = useState<string | null>(null);
  const [dim, setDim] = useState<{ w: number; h: number } | null>(null);
  const [size, setSize] = useState(100);
  const [x, setX] = useState(50);
  const [y, setY] = useState(50);
  const [consent, setConsent] = useState(false);

  useEffect(() => {
    if (!file) return;
    const u = URL.createObjectURL(file);
    setUrl(u);
    const img = new Image();
    img.onload = () => setDim({ w: img.naturalWidth, h: img.naturalHeight });
    img.src = u;
    return () => URL.revokeObjectURL(u);
  }, [file]);

  const side = dim ? Math.round((Math.min(dim.w, dim.h) * size) / 100) : 0;
  const cx = dim ? Math.round(((dim.w - side) * x) / 100) : 0;
  const cy = dim ? Math.round(((dim.h - side) * y) / 100) : 0;
  const upload = useAction(async () => {
    const fd = new FormData();
    fd.append("file", file!);
    return api.post(`/students/${studentId}/photo?x=${cx}&y=${cy}&w=${side}&h=${side}&consent=true`, fd);
  }, { success: "Photo updated. The previous photo is kept in history.", onDone: onClose });

  const scale = dim && side ? 180 / side : 1;
  return (
    <Modal open title="Update student photo" onClose={onClose} width={560} footer={<button className="btn primary" disabled={!file || !consent || upload.isPending} onClick={() => upload.mutate()}>Upload photo</button>}>
      <div className="formfield full"><label htmlFor="ph-file">Photo (JPG or PNG, up to 5 MB)</label><input id="ph-file" type="file" accept="image/jpeg,image/png" onChange={(e) => setFile(e.target.files?.[0] ?? null)} /></div>
      {url && dim && (
        <div className="grid2" style={{ alignItems: "center" }}>
          <div style={{ width: 180, height: 180, borderRadius: 14, overflow: "hidden", border: "1px solid var(--line)", position: "relative" }} aria-label="Crop preview">
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img src={url} alt="Crop preview" style={{ position: "absolute", left: -cx * scale, top: -cy * scale, width: dim.w * scale, height: dim.h * scale, maxWidth: "none" }} />
          </div>
          <div className="stack">
            <label className="small">Zoom <input type="range" min={30} max={100} value={size} onChange={(e) => setSize(Number(e.target.value))} /></label>
            <label className="small">Left–right <input type="range" min={0} max={100} value={x} onChange={(e) => setX(Number(e.target.value))} /></label>
            <label className="small">Up–down <input type="range" min={0} max={100} value={y} onChange={(e) => setY(Number(e.target.value))} /></label>
          </div>
        </div>
      )}
      <label className="check" style={{ marginTop: 10 }}><input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} /> The student&apos;s guardian has consented to this photo being stored for identification on the campus roster.</label>
      <Banner tone="info">Photos are used only to help staff recognise students during attendance. They are never used for automatic decisions.</Banner>
    </Modal>
  );
}
