import vue from '@vitejs/plugin-vue';
import { defineConfig, loadEnv } from 'vite';
import fs from 'node:fs';
import path from 'node:path';
import type { Plugin } from 'vite';

function cesiumAssets(): Plugin {
  const root = path.resolve(__dirname, 'node_modules/cesium/Build/Cesium');
  return {
    name: 'mag-cesium-assets',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const url = req.url?.split('?')[0] || '';
        if (!url.startsWith('/cesium/')) {
          next();
          return;
        }
        const rel = decodeURIComponent(url.slice('/cesium/'.length));
        const file = path.resolve(root, rel);
        if (!file.startsWith(root) || !fs.existsSync(file) || fs.statSync(file).isDirectory()) {
          next();
          return;
        }
        const ext = path.extname(file);
        const types: Record<string, string> = {
          '.js': 'text/javascript',
          '.css': 'text/css',
          '.json': 'application/json',
          '.wasm': 'application/wasm'
        };
        res.setHeader('Content-Type', types[ext] || 'application/octet-stream');
        fs.createReadStream(file).pipe(res);
      });
    },
    closeBundle() {
      if (!fs.existsSync(root)) return;
      fs.cpSync(root, path.resolve(__dirname, 'dist/cesium'), { recursive: true });
    }
  };
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const apiPrefix = env.VITE_APP_BASE_API || '/dev-api';
  const backend = env.VITE_APP_BACKEND || 'http://127.0.0.1:8083';

  return {
    base: '/',
    plugins: [vue(), cesiumAssets()],
    resolve: {
      alias: {
        '@': path.resolve(__dirname, 'src')
      }
    },
    server: {
      host: '127.0.0.1',
      port: Number(env.VITE_APP_PORT || 5199),
      proxy: {
        [`${apiPrefix}/mag/mission`]: {
          target: env.VITE_APP_MISSION || 'http://127.0.0.1:8087',
          changeOrigin: true,
          rewrite: (p) => p.replace(new RegExp(`^${apiPrefix}`), '')
        },
        [`${apiPrefix}/mag/plan`]: {
          target: env.VITE_APP_MISSION || 'http://127.0.0.1:8087',
          changeOrigin: true,
          rewrite: (p) => p.replace(new RegExp(`^${apiPrefix}`), '')
        },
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
    optimizeDeps: {
      include: ['cesium']
    },
    build: {
      outDir: 'dist',
      // 环境 safe-delete 防护会拦截 vite 清空 dist（批量删除阈值），改为覆盖写入、不主动清空
      emptyOutDir: false,
      chunkSizeWarningLimit: 4000,
      rollupOptions: {
        output: {
          manualChunks: {
            cesium: ['cesium']
          }
        }
      }
    }
  };
});
