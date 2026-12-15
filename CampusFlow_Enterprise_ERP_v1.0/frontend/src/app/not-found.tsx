import Link from "next/link";
export default function NotFound() {
  return (
    <div style={{ display: "grid", placeItems: "center", minHeight: "100vh" }}>
      <div className="panel" style={{ padding: 24, textAlign: "center", maxWidth: 380 }}>
        <h1 style={{ fontSize: 18, margin: "0 0 6px" }}>Page not found</h1>
        <p className="muted small">The page you opened does not exist or has moved.</p>
        <Link className="btn primary" href="/">Go to my workspace</Link>
      </div>
    </div>
  );
}
