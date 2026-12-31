import { defineConfig } from '@playwright/test'
export default defineConfig({
  testDir: './e2e', workers: 1, fullyParallel: false,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: { baseURL: 'http://127.0.0.1:15173', browserName: 'chromium', launchOptions: { executablePath: process.env.PW_CHROMIUM_PATH || undefined, args: ['--no-sandbox'] }, trace: 'retain-on-failure' },
  webServer: [
    { command: 'node e2e/mock-server.mjs', url: 'http://127.0.0.1:18080/api/menu/drinks', reuseExistingServer: false },
    { command: 'npm run dev -- --host 127.0.0.1 --port 15173 --strictPort', url: 'http://127.0.0.1:15173', reuseExistingServer: false, env: { VITE_BACKEND_TARGET: 'http://127.0.0.1:18080' } },
  ],
})
