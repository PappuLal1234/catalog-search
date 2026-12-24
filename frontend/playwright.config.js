import { defineConfig } from '@playwright/test';

// Mocked journeys need only the Vite dev server (started below). Live journeys
// (E2E_LIVE=1) also need the backend on :8080 and MongoDB seeded; see README.
const port = Number(process.env.E2E_PORT || 5173);

export default defineConfig({
  testDir: './e2e',
  reporter: 'list',
  workers: 1,
  use: {
    baseURL: `http://localhost:${port}`,
    // PW_CHANNEL=chrome uses an installed Google Chrome instead of `npx playwright install chromium`.
    channel: process.env.PW_CHANNEL || undefined
  },
  webServer: {
    command: `npm run dev -- --port ${port} --strictPort`,
    url: `http://localhost:${port}`,
    reuseExistingServer: true,
    timeout: 60_000
  }
});
