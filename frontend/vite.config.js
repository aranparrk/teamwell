import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      "/api": {
        target: process.env.BACKEND_PROXY_TARGET ?? "http://127.0.0.1:8080",
        changeOrigin: true,
      },
      // 실시간 알림. 백엔드가 같은 주소의 화면인지 Host로 확인하므로 changeOrigin을 켜지 않는다.
      "/ws": {
        target: process.env.BACKEND_PROXY_TARGET ?? "http://127.0.0.1:8080",
        ws: true,
      },
    },
  },
});
