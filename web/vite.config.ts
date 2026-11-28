import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

// Dev: /api goes to the live demo unless API_TARGET points elsewhere (e.g. http://localhost:8080).
const apiTarget = process.env.API_TARGET ?? "https://careflow.vinhnq.com";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  base: "/",
  build: {
    // Spring Boot serves this folder at /. The old hand-written index.html is replaced.
    outDir: "../src/main/resources/static",
    emptyOutDir: true,
    // recharts is most of the bundle (~200 kB gzip total); fine for an internal tool on one page load.
    chunkSizeWarningLimit: 800,
  },
  server: {
    port: 5173,
    proxy: {
      "/api": { target: apiTarget, changeOrigin: true, secure: true },
    },
  },
});
