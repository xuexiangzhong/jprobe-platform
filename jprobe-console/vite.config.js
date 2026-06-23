import { defineConfig, loadEnv } from 'vite';
import vue from '@vitejs/plugin-vue';
import { fileURLToPath, URL } from 'node:url';
export default defineConfig(function (_a) {
    var mode = _a.mode;
    var env = loadEnv(mode, process.cwd(), '');
    var backendPort = env.VITE_JPROBE_SERVER_PORT || env.JPROBE_SERVER_PORT || '9092';
    var backendTarget = env.VITE_JPROBE_SERVER_URL || "http://localhost:".concat(backendPort);
    var wsTarget = backendTarget.replace(/^http/, 'ws');
    return {
        plugins: [vue()],
        resolve: {
            alias: {
                '@': fileURLToPath(new URL('./src', import.meta.url)),
            },
        },
        server: {
            port: 3000,
            proxy: {
                '/api': {
                    target: backendTarget,
                    changeOrigin: true,
                },
                '/ws': {
                    target: wsTarget,
                    ws: true,
                },
            },
        },
    };
});
