// Builds the case-tab bundle into dist/, which the app serves at /plugins/{id}/{version}/bundles/.
import { build } from "esbuild";
import { copyFile, mkdir } from "node:fs/promises";

await mkdir("dist", { recursive: true });
await build({
  entryPoints: ["src/case-tab.ts"],
  bundle: true,
  format: "esm",
  target: "es2022",
  minify: true,
  sourcemap: false,
  outfile: "dist/case-tab.bundle.js",
});
await copyFile("src/case-tab.html", "dist/case-tab.html");
