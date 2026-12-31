import { defineConfig } from '@playwright/test'
// Explicit opt-in: this test creates one real order. Never use a business database.
if (process.env.LIVE_E2E !== '1' || !process.env.VITE_BACKEND_TARGET) {
  throw new Error('请先启动连接独立测试数据库的后端，并设置 LIVE_E2E=1 和 VITE_BACKEND_TARGET。此测试会真实下单。')
}
export default defineConfig({
  testDir: './live-e2e', workers: 1, fullyParallel: false, retries: 0,
  reporter: [['list'], ['html', {open:'never', outputFolder:'playwright-live-report'}]],
  use: {baseURL:'http://127.0.0.1:15174', browserName:'chromium', trace:'retain-on-failure'},
  webServer: {command:'npm run dev -- --host 127.0.0.1 --port 15174 --strictPort',url:'http://127.0.0.1:15174',reuseExistingServer:false,env:{VITE_BACKEND_TARGET:process.env.VITE_BACKEND_TARGET}},
})
