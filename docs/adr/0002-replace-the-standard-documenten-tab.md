# Our case tab replaces the standard Documenten tab

Valtimo's own Documenten tab can only be extended by plugins that are compiled into the GZAC frontend (`DOCUMENT_ACTION_ITEM_TOKEN`). External apps cannot add actions to it. Our plugin is an external app, so it provides a case tab that replaces the standard Documenten tab completely. The tab lists, uploads, downloads, previews and deletes **Documents** and edits their metadata, behaving the same as the standard tab, and adds viewing and editing of content in Collabora. We chose to replace the standard tab rather than put a second tab next to it, so that **Case Workers** have one place for a **Case**'s **Documents**.

## Considered Options

- **A second tab next to the standard one, only for editing**: less to build, but **Case Workers** would have two lists of the same **Documents** with different actions.
- **An in-tree Valtimo plugin using `DOCUMENT_ACTION_ITEM_TOKEN`**: rejected because the plugin must install as an external app, without rebuilding the GZAC frontend.

## Consequences

- The tab has to keep up with changes to the standard tab: its upload flow (temporary resource plus the case's `DOCUMENT_UPLOAD` process), its metadata dialog and its permission checks.
- External app screens run in a sandboxed iframe that cannot open a new browser tab. The editor must open in a new tab, so the first release waits until Valtimo supports this (for example an `openExternal` SDK event limited to allowlisted origins). We contribute that change to Valtimo.
- If Valtimo later lets external apps add actions to the standard tab, this tab can be retired in favour of an edit action there.
