# Dependency versions and upgrades

All versions are pinned: Maven versions in `backend/pom.xml` (Spring Boot parent manages most), exact npm versions in
`frontend/package.json` with `package-lock.json` committed, container images by tag in `docker-compose.yml` and Dockerfiles.
No `latest` tags, no `^`/`~` ranges.

## Procedure
1. Branch. Upgrade one ecosystem at a time (backend, frontend, images).
2. Read the release notes/migration guides for major versions (Spring Boot, Spring Security, Next.js, React, Tailwind, Zod).
3. Backend: bump the Spring Boot parent first, then libraries it does not manage (springdoc, AWS SDK, Testcontainers, ZXing).
   `mvn -B verify`.
4. Frontend: `npm outdated`, bump exact versions, `npm install`, then `npm run typecheck && npm test && npm run build`
   and `npx playwright test` against a running stack.
5. Images: bump tags; for PostgreSQL major versions, dump/restore or `pg_upgrade` (volumes are not forward-compatible).
6. Run the full CI, deploy to staging, run the Playwright suite against staging, then release.

## Watch list
- Spring Boot 4.x / Jackson 3 (`tools.jackson.*` packages) — custom serializers live in `common/web/JsonConfig`.
- Next.js major upgrades can change route-handler and caching defaults; the `/api` proxy uses `cache: "no-store"`.
- Tailwind v4 uses CSS-first config (`@import "tailwindcss"` in `globals.css`), no `tailwind.config.js`.
- Security advisories: GitHub Dependabot or `npm audit` / OWASP dependency-check on a schedule.
