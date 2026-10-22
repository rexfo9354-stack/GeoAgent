import vue from '@vitejs/plugin-vue';
import { defineConfig, loadEnv } from 'vite';
import path from 'node:path';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const apiPrefix = env.VITE_APP_BASE_API || '/dev-api';
  const backend = env.VITE_APP_BACKEND || 'http://127.0.0.1:8083';

  return {
    base: '/',
    plugins: [vue()],
    resolve: {
      alias: {
        '@': path.resolve(__dirname, 'src')
      }
    },
    server: {
      host: '127.0.0.1',
      port: Number(env.VITE_APP_PORT || 5199),
      proxy: {
        [apiPrefix]: {
          target: backend,
          changeOrigin: true,
          rewrite: (p) => p.replace(new RegExp(`^${apiPrefix}`), '')
        },
        '/geoserver': {
          target: env.VITE_APP_GEOSERVER || 'http://127.0.0.1:8081',
          changeOrigin: true
        },
        '/ws': {
          target: env.VITE_APP_GATEWAY || 'http://127.0.0.1:8000',
          ws: true,
          changeOrigin: true
        }
      }
    },
    build: {
      outDir: 'dist',
      chunkSizeWarningLimit: 1200
    }
  };
});
