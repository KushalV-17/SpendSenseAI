import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  use: {
    channel: process.env.PLAYWRIGHT_CHANNEL || undefined,
    baseURL: `http://127.0.0.1:${process.env.PLAYWRIGHT_PORT || 5173}`,
    headless: true,
  },
  projects: [
    { name: 'desktop', use: { viewport: { width: 1440, height: 1000 } } },
    { name: 'mobile', use: { viewport: { width: 390, height: 844 } } },
  ],
  webServer: {
    command: process.env.PLAYWRIGHT_REAL_BACKEND ? 'npm run dev -- --bypass-lock' : 'npm run dev',
    url: `http://127.0.0.1:${process.env.PLAYWRIGHT_PORT || 5173}`,
    reuseExistingServer: !process.env.CI && !process.env.PLAYWRIGHT_REAL_BACKEND,
  },
});
