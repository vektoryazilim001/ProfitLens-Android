import { defineConfig } from "vite";
import { fileURLToPath } from "node:url";

const fromRoot = (path) => fileURLToPath(new URL(path, import.meta.url));

export default defineConfig({
  appType: "spa",
  build: {
    outDir: "dist",
    emptyOutDir: true,
    rollupOptions: {
      input: {
        index: fromRoot("./index.html"),
        workspace: fromRoot("./workspace.html"),
        privacy: fromRoot("./privacy.html"),
        deleteAccount: fromRoot("./delete-account.html"),
      },
    },
  },
  server: { host: "127.0.0.1", port: 3000, strictPort: true },
});
