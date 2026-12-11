import react from '@vitejs/plugin-react'
import { defineConfig, type ProxyOptions } from 'vite'

// Same routing as nginx.conf.template in production: auth and user management go to
// user-service, everything else under /api to ledger-service.
const USER_SERVICE = process.env.USER_SERVICE_URL ?? 'http://localhost:8081'
const LEDGER_SERVICE = process.env.LEDGER_SERVICE_URL ?? 'http://localhost:8080'

// Like nginx, drop Origin: the browser sees the API as same-origin, so the services
// mustn't reject POSTs as cross-origin when the dev server runs on another port.
const to = (target: string): ProxyOptions => ({
  target,
  configure: (proxy) => proxy.on('proxyReq', (req) => req.removeHeader('origin')),
})

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api/auth': to(USER_SERVICE),
      '/api/users': to(USER_SERVICE),
      '/api/admin/users': to(USER_SERVICE),
      '/api': to(LEDGER_SERVICE),
    },
  },
})
