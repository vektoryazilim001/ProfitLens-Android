import { defineConfig } from "vite";

export default defineConfig({
  appType: "spa",
  build: { outDir: "dist", emptyOutDir: true },
  server: { host: "127.0.0.1", port: 3000, strictPort: true },
});
