import { expect, test, type Page } from "@playwright/test";

/** Seam 2: the case-tab bundle in a browser, embedded by a fake GZAC parent frame. */

const context = { documentId: "6f1c1a8e-3b0a-4a8e-9d4e-2f5b7c9e0a11", pluginConfigurationId: "c0ffee00-0000-4000-8000-000000000001" };

type Answer = { status: number; body: unknown };

async function openTab(page: Page, options: { locale?: string; documents?: Answer }) {
  await page.goto("http://localhost:4710/");
  await page.evaluate(
    (scenario) => (window as any).fakeGzac.start(scenario),
    {
      context,
      locale: options.locale ?? "nl",
      pluginData: { "GET /documents": options.documents ?? { status: 200, body: { content: [] } } },
    },
  );
  return page.frameLocator("iframe");
}

const documents = (...titels: string[]): Answer => ({
  status: 200,
  body: { content: titels.map((titel, i) => ({ fileId: `file-${i}`, titel })) },
});

test("lists the Case's Documents by Titel", async ({ page }) => {
  const tab = await openTab(page, { documents: documents("Besluit", "Aanvraag") });

  await expect(tab.getByRole("columnheader")).toHaveText(["Titel"]);
  await expect(tab.getByRole("row").filter({ has: tab.getByRole("cell") })).toHaveText(["Besluit", "Aanvraag"]);
});

test("asks the app for the Documents of the tab's Case", async ({ page }) => {
  const tab = await openTab(page, { documents: documents("Besluit") });
  await expect(tab.getByRole("cell", { name: "Besluit" })).toBeVisible();

  const requests = await page.evaluate(() =>
    (window as any).fakeGzac.events.filter((e: any) => e.event === "proxyRequest").map((e: any) => e.payload),
  );
  expect(requests).toEqual([expect.objectContaining({ target: "plugin", method: "GET", path: "/documents" })]);
});

test("follows GZAC's language: English", async ({ page }) => {
  const tab = await openTab(page, { locale: "en", documents: documents("Besluit") });

  await expect(tab.getByRole("columnheader")).toHaveText(["Title"]);
  await expect(tab.locator("html")).toHaveAttribute("lang", "en");
});

test("follows GZAC's language: Dutch", async ({ page }) => {
  const tab = await openTab(page, { locale: "nl", documents: documents("Besluit") });

  await expect(tab.getByRole("columnheader")).toHaveText(["Titel"]);
  await expect(tab.locator("html")).toHaveAttribute("lang", "nl");
});

test("says so when the Case has no Documents", async ({ page }) => {
  const tab = await openTab(page, { locale: "en", documents: documents() });

  await expect(tab.getByText("This case has no documents.")).toBeVisible();
});

test("says so when the Documents cannot be loaded", async ({ page }) => {
  const tab = await openTab(page, { locale: "nl", documents: { status: 503, body: { error: "unavailable" } } });

  await expect(tab.getByRole("alert")).toHaveText("De documenten konden niet worden geladen.");
});

test("shows a Titel as text, never as markup", async ({ page }) => {
  const tab = await openTab(page, { documents: documents("<img src=x onerror=alert(1)>") });

  await expect(tab.getByRole("cell")).toHaveText("<img src=x onerror=alert(1)>");
});
