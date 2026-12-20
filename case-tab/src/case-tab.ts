import { ValtimoPluginSDK } from "@valtimo/plugin-sdk/frontend";

/** A row of the Document list, as the app's `/data` route returns it. */
interface DocumentRow {
  fileId: string;
  titel: string | null;
}

const sdk = new ValtimoPluginSDK();
const app = document.getElementById("app")!;

function element<K extends keyof HTMLElementTagNameMap>(tag: K, text?: string): HTMLElementTagNameMap[K] {
  const el = document.createElement(tag);
  if (text !== undefined) el.textContent = text;
  return el;
}

function show(...children: Node[]): void {
  app.replaceChildren(...children);
}

function documentTable(rows: DocumentRow[]): HTMLTableElement {
  const table = element("table");
  const headerRow = table.createTHead().insertRow();
  headerRow.append(element("th", sdk.t("caseTab.column.titel")));
  const body = table.createTBody();
  for (const row of rows) {
    body.insertRow().append(element("td", row.titel ?? ""));
  }
  return table;
}

async function main(): Promise<void> {
  // ready() resolves once GZAC's init (with the locale) and the manifest translations are in.
  await sdk.ready();
  document.documentElement.lang = sdk.getLocale() ?? "nl";
  document.title = sdk.t("caseTab.title");

  show(element("p", sdk.t("caseTab.loading")));
  const result = await sdk.getPluginData("/documents").catch(() => null);
  if (!result || result.status !== 200) {
    const alert = element("p", sdk.t("caseTab.error"));
    alert.setAttribute("role", "alert");
    show(alert);
    return;
  }

  const rows = (result.body as { content?: DocumentRow[] }).content ?? [];
  show(rows.length === 0 ? element("p", sdk.t("caseTab.empty")) : documentTable(rows));
}

void main();
