# The plugin is the WOPI host, for any Documenten API

Collabora Online needs a WOPI host to read and save **Documents**. We build that host into our own external app. It turns each save into standard Documenten API calls (lock, check the latest **Version** against the **Base Version**, PATCH new `inhoud`, unlock), so the plugin works with Open Zaak, CG-DMF and any other compliant implementation. We chose this over relying on CG-DMF's built-in WOPI host for two reasons. First, CG-DMF has no known municipal deployments, while Open Zaak is the dominant Documenten API. Second, CG-DMF's host creates a **Version** for every autosave, holds the Documenten API lock for the whole **Editing Session**, and does no conflict detection, so fixing it would be the same work and would only help CG-DMF users.

## Considered Options

- **Pin to CG-DMF's WOPI host** (as the existing `documenten-api-wopi-plugin` does): rejected for the reasons above. Revisit only if every target customer commits to CG-DMF.
- **A hybrid that delegates to a Documenten API's own WOPI host when one exists**: rejected for now. No native host does more than ours would, and a hybrid adds a second token flow and a second network path for Collabora.

## Consequences

- Our app holds the Documenten API credentials and keeps the editor's in-between saves itself, so it needs retention, cleanup and encryption at rest.
- Only our app has to be reachable from Collabora; the Documenten API stays internal.
- Every save uploads the whole file. The app streams files rather than buffering them, and uses multi-part upload (bestandsdelen) above a size threshold.
- The minimum supported version is Open Zaak 1.31.2. Earlier releases cap content uploads at 2.5 MB or refuse updates to *definitief* **Documents**. A contract test suite runs in CI against Open Zaak and CG-DMF, and against any other implementation when a municipality onboards.
