#!/usr/bin/env python3
"""Exports the OpenAPI document from a running backend and writes docs/api/openapi.json + docs/api/API_REFERENCE.md.

    python3 scripts/generate-api-docs.py [http://localhost:8080]
"""
import collections, json, pathlib, sys, urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
base = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080"
d = json.load(urllib.request.urlopen(base + "/v3/api-docs"))
(ROOT / "docs/api/openapi.json").write_text(json.dumps(d, indent=1) + "\n")
g = collections.OrderedDict()
for p, ops in sorted(d["paths"].items()):
    seg = p.split("/")[3] if p.startswith("/api/v1/") else p.split("/")[1]
    for m, o in ops.items():
        if m in ("get", "post", "put", "patch", "delete"):
            g.setdefault(seg, []).append((m.upper(), p, o.get("operationId", ""), [x["name"] for x in o.get("parameters", []) if x.get("in") == "query"]))
total = sum(len(v) for v in g.values())
out = ["# API reference", "",
       "The machine-readable contract is [`openapi.json`](openapi.json) (OpenAPI 3, exported from the running backend by "
       "`scripts/generate-api-docs.py`). Interactive docs: `http://localhost:8080/swagger-ui.html` (disable or protect in production).", "",
       "## Conventions", "",
       "- Base path `/api/v1`. JSON in and out. Dates are ISO-8601 (`2026-12-15`), instants are UTC (`2026-12-15T10:30:00Z`), money is a decimal number in INR.",
       "- Authentication: `POST /api/v1/auth/login` returns a 15-minute bearer access token and sets an httpOnly refresh cookie; `POST /auth/refresh` rotates it. Send `Authorization: Bearer <token>`.",
       "- Authorisation: each endpoint checks a permission code (e.g. `payroll.approve`) and narrows data to the caller's scope (ALL, CAMPUS, DEPARTMENT, ASSIGNED, OWN, CHILDREN). A missing permission returns `403`; a record outside the caller's tenant or scope returns `404`, so its existence is not revealed.",
       "- Errors are RFC 9457 problem details: `{\"status\":403,\"title\":\"Forbidden\",\"code\":\"FORBIDDEN\",\"detail\":\"Missing permission payroll.approve\"}`. Validation errors add `errors: {field: message}`.",
       "- Sign-in is rate-limited (per IP and per account) and accounts lock for 15 minutes after 5 wrong passwords (`423`).",
       "- Payment webhooks (`/payments/webhooks/{provider}`) are unauthenticated but verified by HMAC signature and de-duplicated by event id.",
       "", f"## Endpoints ({total} operations)", ""]
for seg, ops in g.items():
    out += [f"### {seg}", "", "| Method | Path | Operation | Query parameters |", "|---|---|---|---|"]
    out += [f"| {m} | `{p}` | {op} | {', '.join(qp)} |" for m, p, op, qp in ops]
    out.append("")
(ROOT / "docs/api/API_REFERENCE.md").write_text("\n".join(out) + "\n")
print(f"{len(d['paths'])} paths, {total} operations")
