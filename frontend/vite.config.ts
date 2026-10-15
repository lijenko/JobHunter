import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// O backend (Spring) serve o build em /app (frontend/dist/app). Em desenvolvimento (npm run dev),
// o Vite encaminha API e login para o backend em http://localhost:8080.
const backend = 'http://localhost:8080'

export default defineConfig({
  base: '/app/',
  plugins: [react(), tailwindcss()],
  build: {
    outDir: 'dist/app',
    emptyOutDir: true,
  },
  server: {
    port: 5173,
    proxy: {
      '/api': backend,
      '/login': backend,
      '/logout': backend,
    },
  },
})
