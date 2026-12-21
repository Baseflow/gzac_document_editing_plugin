# Coding standards

Judgement calls the reviewer enforces. Mechanical rules (ktlint, compiler warnings, types, tests) live in `./gradlew check`.

## Domain language

Code, tests and UI strings use the terms in `GLOSSARY.md`: **Case Worker**, **Case**, **Document**, **Version**, **Editing Session**. Test helpers and fakes count. External names (`titel`, `documentId`, `zaken-api`) stay as the external API spells them, at the boundary only.

## Talking to GZAC

- `GzacClient` owns every GZAC call. What a GZAC answer means (accepted, refused, missing, unavailable) is decided through `GzacResponse`'s predicates. When a call needs a new distinction, add a predicate there and use it at the call site.
- A list GZAC pages is shown whole or with visible paging. The client walks every page until the case tab has paging controls of its own (#14).
- Calls on behalf of a Case Worker use their user token, so GZAC's permissions apply. The service token is for work with no Case Worker behind it, such as an abandoned Editing Session.

## Errors

Every error the app answers with is `{"error": "…"}`, built by `errorResponse` / `errorBody` in `ErrorResponses.kt`.

## Tests

- Tests go through the app's HTTP surface (Seam 1) or the bundle in a browser (Seam 2), as in the spec's Testing section. The injectable clock is the only internal hook.
- A fake answers the way its real counterpart does. Take response shapes and status codes from the GZAC source named in `docs/gzac-contract.md`, and cite it in the fake.
