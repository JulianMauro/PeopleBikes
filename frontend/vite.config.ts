import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  build: {
    // Las fuentes nunca van en linea: Vite mete como data: URI los archivos de menos de 4 KB
    // (varios subconjuntos de @fontsource), y la CSP del nginx (font-src 'self') los bloquea (D-31).
    // Para el resto de los archivos, el criterio por defecto de Vite.
    assetsInlineLimit: (archivo) => (/\.(woff2?|ttf|otf|eot)$/.test(archivo) ? false : undefined),
  },
})
