// Two origins, like production: the app serves the bundle (4711) and GZAC's frontend embeds it (4710).
// The bundle server mirrors the app's public routes: bundles, plugin-manifest and frame-policy.
import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { extname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = fileURLToPath(new URL(".", import.meta.url));
const dist = resolve(here, "../dist");
const manifestPath = resolve(here, "../../app/src/main/resources/manifest.json");
const types = { ".html": "text/html", ".js": "text/javascript", ".json": "application/json" };

const bundleBase = "/plugins/document-editing/0.1.0";

createServer(async (req, res) => {
  const url = new URL(req.url, "http://localhost");
  res.setHeader("Access-Control-Allow-Origin", "*");
  try {
    if (url.pathname === `${bundleBase}/plugin-manifest`) {
      res.setHeader("Content-Type", "application/json");
      return res.end(await readFile(manifestPath));
    }
    if (url.pathname === `${bundleBase}/frame-policy`) {
      res.setHeader("Content-Type", "application/json");
      return res.end(JSON.stringify({ allowed: url.searchParams.get("origin") === "http://localhost:4710" }));
    }
    if (url.pathname.startsWith(`${bundleBase}/bundles/`)) {
      const file = resolve(dist, url.pathname.slice(`${bundleBase}/bundles/`.length));
      if (!file.startsWith(dist)) throw new Error("traversal");
      res.setHeader("Content-Type", types[extname(file)] ?? "application/octet-stream");
      return res.end(await readFile(file));
    }
  } catch {
    // fall through to 404
  }
  res.statusCode = 404;
  res.end();
}).listen(4711);

createServer(async (req, res) => {
  const url = new URL(req.url, "http://localhost");
  if (url.pathname === "/health") return res.end("ok");
  if (url.pathname === "/") {
    res.setHeader("Content-Type", "text/html");
    return res.end(await readFile(join(here, "fake-gzac.html")));
  }
  res.statusCode = 404;
  res.end();
}).listen(4710);
