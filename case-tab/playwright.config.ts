import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "test",
  use: { browserName: "chromium" },
  webServer: {
    command: "node test/servers.mjs",
    url: "http://localhost:4710/health",
    reuseExistingServer: false,
  },
});
