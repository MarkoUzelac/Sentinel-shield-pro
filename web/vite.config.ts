import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

const pagesBase = "/Sentinel-shield-pro/";

export default defineConfig(({ command }) => ({
  base: command === "build" ? pagesBase : "/",
  plugins: [react()],
  server: {
    host: "127.0.0.1",
    port: 43123,
  },
  preview: {
    host: "127.0.0.1",
    port: 43124,
  },
}));
