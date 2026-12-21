# The GZAC app contract

What the app relies on from GZAC, and the details that are easy to get wrong. The app targets **Valtimo 13.56.0 or later** (the spec; `compatibility.minGzacVersion` in the manifest). Each fact names its source in [`valtimo-platform/valtimo`](https://github.com/valtimo-platform/valtimo) at tag `13.56.0`. Read the sources at that tag, not at a local branch: a fork or an older checkout differs. Re-check when the minimum version moves.

The full contract: `dev-docs/external-plugins/develop-an-app.md`, `develop-a-plugin.md` and `valtimo-api-and-events.md`. The reference app is `plugin-host/sample-apps/demo-app/src`.

## Signed calls (GZAC → app)

- Every route under `/api/host/` is signed. `GET /health` is polled **unsigned**: guarding it makes GZAC count failed polls.
- Signature: hex HMAC-SHA256, keyed by the admin token, over `{METHOD}\n{path}\n{timestamp}\n{sha256hex(body)}`. Headers `X-Valtimo-Signature` and `X-Valtimo-Timestamp` (ISO-8601 instant). The window is ±5 minutes.
- The signed `path` **excludes the query string**. Source: `backend/external-plugin/.../client/ExternalPluginHostClient.kt` (`sign` call site).
- Golden vectors: `plugin-host/test-fixtures/hmac-vectors.json`, copied to `app/src/test/resources/`.

## Discovery and configuration push

- `GET /api/host/plugins` returns `[{pluginId, version, manifest, contentHash}]`. GZAC pins the `contentHash` when the admin accepts the app. If you omit it, GZAC derives one from the manifest. Either way, changing the manifest or the bundles under the same version **freezes the app** until the admin accepts it again, so bump `version` with any such change.
- A push carries `expectedContentHash`. If it differs from what the app serves, answer `409`.
- `GET /api/host/configurations` returns summaries only. The admin token is shared by every GZAC instance, so tokens and properties must never appear in it.
- `PUT /api/host/gzac-instances` announces the GZAC frontend origins. These are the only origins allowed in the bundle's `frame-ancestors`.

## Manifest

- `permissions.endpoints` requires the `gzac_api` capability.
- `frontend_data` gates `/data`.
- `http_request`, `permissions.egress` and `x-egress-target` only configure the Wasm sandbox. An app doesn't run in one, so leave them out.
- `x-secret: true` on a configuration property: GZAC stores it encrypted and never returns it to the browser.
- A `frontendBundles[].title` is shown **literally** in admin pickers; only `page` bundles translate it. Tab strings come from `translations`, which the SDK loads from `/plugin-manifest`.
- Without a `config` bundle, GZAC generates the configuration form from a flat `configurationSchema`, labelled per property by `config.<property>.label`, `.tooltip` and `.placeholder` in each language bucket. Source: `develop-a-plugin.md`, "The generated forms".

## The case-tab iframe

- GZAC sandboxes the iframe with `allow-scripts allow-forms allow-downloads` and no `allow-same-origin`. The bundle's own CSP `sandbox` directive must grant the same, or it takes downloads away again. The bundle runs at an opaque origin, so its requests carry `Origin: null`; the public routes answer CORS `*`. Source: `frontend/projects/valtimo/plugin/src/lib/components/external-plugin-iframe/`.
- The bundle can ask GZAC to open a case page with the SDK's `navigate` event, but only from a click handler and only to `/cases/<key>[/document/<id>[/<tab>]]`. Opening a new browser tab is not possible yet (#22).
- GZAC sends `init` when the iframe loads, with `context` (`documentId` is the **Case** id), `accessToken`, `theme` and `locale`. `locale` comes from GZAC's translate service; `sdk.ready()` resolves once the init and the manifest translations are in.
- `sdk.getPluginData(path)` is proxied by GZAC's frontend as `POST /plugins/{id}/{version}/data` with `{configurationId, method, path, query, body, context, userToken}`. The context is set by the browser, so treat it as untrusted.

## `/data` and the user token

- Check the user token on every call: `GET {gzacBaseUrl}/api/v1/external-plugin/user-token/introspect`, with the token itself as bearer. It answers `{subject, configurationId, expiresAt}`, or 401/403 for a token GZAC doesn't accept. Source: `backend/external-plugin/.../web/rest/ExternalPluginUserTokenIntrospectionResource.kt`.
- Cache a verdict for at most 60 s and never past `expiresAt`. When GZAC doesn't answer, refuse (503).
- Call GZAC **as the Case Worker** with the user token: GZAC applies their permissions (PBAC) and the app's endpoint allowlist. The service token bypasses PBAC, so it is for calls with no Case Worker behind them.

## GZAC endpoints the app calls

| Endpoint | Notes |
|---|---|
| `GET /api/v2/zaken-api/document/{caseId}/files` | The Case's Documents as `Page<DocumentenApiDocumentDto>` (`titel`, `fileId`, `bestandsnaam`, `canView`, `canModify`, `canDelete`, …). Spring paging: 20 rows by default, at most 2000 per page. Source: `backend/zgw/zaken-api/.../web/rest/ZaakDocumentResource.kt`. |
