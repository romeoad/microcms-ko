import { defineConfig } from "@playwright/test";
import { mkdtempSync, writeFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { tmpdir } from "node:os";

const root = resolve(process.cwd(), "..");
const storeFile = resolve(process.cwd(), ".playwright-store.json");
const uploadsDir = mkdtempSync(join(tmpdir(), "microcms-playwright-uploads-"));
const appUrl = "http://127.0.0.1:3001";
const seed = JSON.stringify([
  {
    id: "post-1",
    version: 1,
    title: "First post",
    subtitle: "First subtitle",
    post: "First content\nwith two lines",
    tags: ["spring", "testing"],
    interviewee: "Alex",
    author: "Sam",
    created_at: "2026-01-02",
    updated_at: "2026-01-03",
  },
  {
    id: "post-2",
    version: 1,
    title: "Second post",
    post: "Second content",
    tags: [],
    created_at: "2026-02-02",
    updated_at: "2026-02-02",
  },
]);

process.env.PLAYWRIGHT_STORE_FILE = storeFile;
process.env.PLAYWRIGHT_UPLOADS_PATH = uploadsDir;
writeFileSync(storeFile, seed);

export default defineConfig({
  testDir: "./tests",
  fullyParallel: false,
  workers: 1,
  use: {
    baseURL: appUrl,
    headless: true,
  },
  webServer: [
    {
      command: "node tests/mock-openrouter.cjs",
      cwd: process.cwd(),
      url: "http://127.0.0.1:8082/health",
      reuseExistingServer: false,
      timeout: 60_000,
    },
    {
      command: "./mvnw -q spring-boot:run",
      cwd: root,
      url: "http://127.0.0.1:8081/api/posts/",
      env: {
        SERVER_PORT: "8081",
        STORE_FILE_PATH: storeFile,
        UPLOADS_PATH: uploadsDir,
        OPENROUTER_API_KEY: "test-key",
        MICROCMS_AI_OPENROUTER_URL: "http://127.0.0.1:8082/chat/completions",
      },
      reuseExistingServer: false,
      timeout: 120_000,
    },
    {
      command: "pnpm start",
      cwd: process.cwd(),
      url: appUrl,
      env: {
        BLOG_API_URL: "http://127.0.0.1:8081/api/posts/",
        HOSTNAME: "127.0.0.1",
        PORT: "3001",
      },
      reuseExistingServer: false,
      timeout: 60_000,
    },
  ],
});
