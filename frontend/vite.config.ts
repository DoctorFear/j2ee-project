// Cấu hình máy chủ và build frontend
import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import { fileURLToPath, URL } from "node:url";
import { normalizeApiBaseUrl } from "./src/lib/api-base-url";

export default defineConfig(({ mode }) => {
  const variables = loadEnv(mode, process.cwd(), "VITE_");

  normalizeApiBaseUrl(process.env.VITE_API_BASE_URL ?? variables.VITE_API_BASE_URL);

  const bypassHtml = (req: { headers: { accept?: string } }) => {
    if (req.headers.accept?.includes("text/html")) {
      return "/index.html";
    }
  };

  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) },
    },
    server: {
      port: 5173,
      proxy: {
        "/auth": {
          target: "http://localhost:8080",
          changeOrigin: true,
          bypass: bypassHtml,
        },
        "/user": {
          target: "http://localhost:8080",
          changeOrigin: true,
          bypass: bypassHtml,
        },
        "/bookings": {
          target: "http://localhost:8080",
          changeOrigin: true,
          bypass: bypassHtml,
        },
        "/tickets": {
          target: "http://localhost:8080",
          changeOrigin: true,
          bypass: bypassHtml,
        },
        "/trips": {
          target: "http://localhost:8080",
          changeOrigin: true,
          bypass: bypassHtml,
        },
        "/stations": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "/routes": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "/route-stops": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "/vehicles": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "/drivers": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "/trip-drivers": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "/trip-statistics": {
          target: "http://localhost:8080",
          changeOrigin: true,
        },
        "^/driver(?:/|$)": {
          target: "http://localhost:8080",
          changeOrigin: true,
          bypass: bypassHtml,
        },
        "/api": {
          target: "http://localhost:8080",
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/api/, ""),
        },
      },
    },
  };
});
