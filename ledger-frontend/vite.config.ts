import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Same routing as nginx.conf in production: auth and user management go to
// user-service, everything else under /api to ledger-service.
const USER_SERVICE = process.env.USER_SERVICE_URL ?? 'http://localhost:8081'
const LEDGER_SERVICE = process.env.LEDGER_SERVICE_URL ?? 'http://localhost:8080'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api/auth': USER_SERVICE,
      '/api/users': USER_SERVICE,
      '/api/admin/users': USER_SERVICE,
      '/api': LEDGER_SERVICE,
    },
  },
})
