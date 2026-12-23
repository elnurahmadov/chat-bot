import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// The backend runs on http://localhost:8080 with the /chatbot context path; the dev server proxies API calls to it,
// so the browser sees one origin and no CORS configuration is needed. Override with CHATBOT_BACKEND_URL.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '');
  return {
    plugins: [react()],
    server: {
      port: 5173,
      proxy: {
        '/chatbot': {
          target: env.CHATBOT_BACKEND_URL || 'http://localhost:8080',
          changeOrigin: true,
        },
      },
    },
  };
});
