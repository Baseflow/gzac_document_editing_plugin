# AGENTS.md

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues on Baseflow/gzac_document_editing_plugin, using the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

The default five labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

## Working in this repo

- **GZAC contract**: before touching a GZAC-facing route, the case-tab iframe, or a call to GZAC, read `docs/gzac-contract.md`.
- **Checks**: `./gradlew check` runs the app tests, the case-tab typecheck and its browser tests. It needs Docker running, plus `npx playwright install chromium` once in `case-tab/`.
