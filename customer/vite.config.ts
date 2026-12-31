import { defineConfig, loadEnv } from "vite";
import vue from "@vitejs/plugin-vue";
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), "");
  const proxy = {
    "/api": {
      target: env.VITE_BACKEND_TARGET || "http://127.0.0.1:8080",
      changeOrigin: true,
    },
  };
  return {
    plugins: [vue()],
    server: { host: "127.0.0.1", port: 8081, strictPort: true, proxy },
    preview: { port: 8081, strictPort: true, proxy },
  };
});
