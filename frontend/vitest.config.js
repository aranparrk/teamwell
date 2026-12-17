import { defineConfig, mergeConfig } from "vitest/config";
import viteConfig from "./vite.config.js";

// 테스트 설정만 따로 둔다. 빌드·개발 서버 설정(vite.config.js)은 그대로 가져온다.
export default mergeConfig(
  viteConfig,
  defineConfig({
    test: {
      environment: "jsdom",
      setupFiles: ["./src/setupTests.js"],
      include: ["src/**/*.test.{js,jsx}"],
    },
  }),
);
