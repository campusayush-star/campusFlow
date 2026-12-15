# Design system

The approved visual reference (`campusflow_education_erp_hrms.html`) is the design authority. Its tokens and base
component rules are carried over verbatim into `frontend/src/app/globals.css`; rules after the "Application extensions"
marker only add states the static reference did not need (loading skeletons, errors, forms, tabs, the live attendance roster,
focus rings, print styles).

## Colour tokens

| Token | Value | Use |
|---|---|---|
| `--maroon` / `--maroon2` | `#762D45` / `#F5EAF0` | Brand, primary actions, active navigation |
| `--blue` / `--blue2` | `#2856A3` / `#EAF0FB` | Links, secondary emphasis, info states |
| `--sky` / `--sky2` | `#75C9ED` / `#EAF8FD` | Chart accent, excused/info pills |
| `--purple` / `--purple2` | `#7953A6` / `#F1EBF8` | Sandbox/mock badges, leave, accents |
| `--yellow` / `--yellow2` | `#F3CB55` / `#FFF8DF` | Warnings, due/pending |
| `--pink` / `--pink2` | `#E99AB8` / `#FFF0F5` | Soft highlights, resubmission |
| `--green` / `--green2` | `#27845B` / `#E8F6EF` | Success, paid, present |
| `--red` | `#BD4E58` | Errors, absent, overdue |
| `--ink` | `#263449` | Main text |
| `--muted` | `#778397` | Secondary text |
| `--line` | `#E5E9F0` | Borders, dividers |
| `--bg` | `#F5F6FA` | Page background (cards are white, so roughly half the screen stays white) |

Typography: Inter / Segoe UI, 13 px base, 1.45 line height; compact headings; monospace only for ids.
Shadows: one soft card shadow `0 5px 22px rgba(38,52,73,.055)`. Radii stay small; gradients are not used for surfaces.

## Layout
- Top bar: brand + institution name, primary navigation (first nine modules, then "More"), search, notifications, profile.
- Left workspace sidebar: section intro, the active module's sub-pages, workspace links, help.
- Main column with compact cards (`.panel`), KPI tiles (`.metric`), dense tables (`table`), pills for status (`.pill` + tone).
- Right rail (notices, events) on home pages only.
- Breakpoints collapse the sidebar and rail on tablets and stack the grid on phones.

## Status tones
`lib/format.ts → toneOf(status)` maps every workflow status to one tone so the same state looks the same everywhere
(e.g. PAID/PRESENT/APPROVED → green, PENDING/DUE/LATE → yellow, ABSENT/FAILED/OVERDUE → red, SANDBOX/MOCK → purple).

## Rules for new screens
1. Use existing classes and `components/ui.tsx` primitives (`Panel`, `Metric`, `Table`, `Pill`, `Modal`, `Tabs`, `Field`, `Banner`).
2. Every screen has loading, empty and error states (`Q`, `Empty`, `ErrorState`); never leave a skeleton on a failed request.
3. Every button does something real or is not shown; actions the user may not perform are hidden **and** refused by the API.
4. Charts only plot real data from the API (ECharts via `components/chart.tsx`), with the token colours.
5. Sample/mock/sandbox data is always labelled as such.
