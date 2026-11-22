# Ledger

A personal finance app that puts all your accounts in one place. Checking, savings, credit cards,
loans and investments from any bank, linked through Plaid or added by hand, all on one double-entry
ledger with net worth, cash flow and budgets.

| Part | Stack | Port |
|---|---|---|
| `user-service` | Spring Boot 4, Spring Security, issues JWTs | 8081 |
| `ledger-service` | Spring Boot 4, JPA/Flyway, Plaid + Frankfurter clients, SSE | 8080 |
| `ledger-frontend` | React 19 + Vite, served by nginx in Docker | 5173 |
| Postgres 16 | shared database, one Flyway history table per service | 5432 |

## Features

- **Auth & roles:** register and log in, JWT (HS256) shared by both services, `NORMAL` / `ADMIN`
  roles, suspended accounts, admin user management.
- **Accounts:** manual or bank-linked. Assets and liabilities. Archive instead of delete once money
  has moved.
- **Transactions:**
  - income, expenses and transfers between your own accounts, with idempotency keys
  - a transfer that would overdraw a cash account is refused
  - deleting a transaction reverses it, so history is never rewritten
  - search and filters, CSV export
- **Bank linking (Plaid):**
  - accounts and transactions are imported and kept in sync on a schedule
  - each balance is reconciled with what the bank reports
  - access tokens are stored encrypted
- **Multi-currency:** live ECB rates from Frankfurter convert everything into your base currency.
- **Dashboard:** net worth, assets and liabilities, a 12-month net-worth history, monthly cash flow,
  spending by category, totals per institution.
- **Budgets:** monthly limits per category, with a live alert the first time one goes over.
- **Real-time:** Server-Sent Events push changes to every open tab.

## Run it locally (Docker)

```bash
cp .env.example .env      # set JWT_SECRET, APP_ENCRYPTION_KEY, optional PLAID_* keys
docker compose up --build
```

Open http://localhost:5173. The admin login is `ADMIN_EMAIL` / `ADMIN_PASSWORD` from `.env`
(default `admin@ledger.local` / `ChangeMe123!`).

### Plaid sandbox keys (free)

1. Sign up at https://dashboard.plaid.com/signup.
2. Go to Developers → Keys and copy the **client_id** and the **Sandbox secret** into `.env`
   (`PLAID_CLIENT_ID`, `PLAID_SECRET`, `PLAID_ENV=sandbox`).
3. In the app, go to **Linked banks** → **Add test bank (sandbox)**, or use **Connect a bank** and log
   in with `user_good` / `pass_good`.

## Run without Docker (development)

```bash
docker compose up -d postgres
(cd user-service   && ADMIN_EMAIL=admin@ledger.local ADMIN_PASSWORD='ChangeMe123!' ./mvnw spring-boot:run)
(cd ledger-service && PLAID_CLIENT_ID=... PLAID_SECRET=... ./mvnw spring-boot:run)
(cd ledger-frontend && npm install && npm run dev)   # proxies /api to both services
```

Tests: `./mvnw test` in each service, `npm run lint && npm run build` in the frontend.

## API

The Postman collection is in `postman/ledger.postman_collection.json`. Run it top to bottom; it saves
the token and ids as it goes.

| Service | Endpoints |
|---|---|
| user-service | `POST /api/auth/register`, `POST /api/auth/login`, `GET/PATCH/DELETE /api/users/me`, `PUT /api/users/me/password`, `GET/PATCH/DELETE /api/admin/users[/{id}]` (ADMIN) |
| ledger-service | `/api/accounts` (CRUD, `/{id}/balance`, `/{id}/history`), `/api/transactions` (CRUD, `/transfer`, `/export`, `/categories`), `/api/budgets` (CRUD), `/api/summary`, `/api/summary/net-worth-history`, `/api/fx/latest`, `/api/fx/convert`, `/api/plaid/*`, `/api/connections`, `/api/events/stream`, `/api/admin/ledger/*` (ADMIN) |

Errors always come back as `{"timestamp","status","error","message"}`.

## Configuration

| Variable | Used by | Notes |
|---|---|---|
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | both | Postgres connection |
| `JWT_SECRET` | both | **must be identical**, at least 32 characters |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | user-service | creates or promotes the first admin at startup |
| `APP_ENCRYPTION_KEY` | ledger-service | encrypts Plaid access tokens; changing it means re-linking banks |
| `PLAID_CLIENT_ID`, `PLAID_SECRET`, `PLAID_ENV` | ledger-service | `sandbox` or `production` |
| `PLAID_SYNC_INTERVAL` | ledger-service | ISO-8601 duration, default `PT6H` |
| `APP_CORS_ORIGINS` | both | only needed if the frontend is served from a different origin |
| `PORT` | both | defaults 8081 / 8080 |

## Deploying

Each folder has its own Dockerfile, so any host that runs containers will work: Render, Railway,
Fly.io, or a single VM with `docker compose`. The simplest setup:

1. A managed Postgres (Neon, Render, Railway). Point `SPRING_DATASOURCE_*` at it for **both** services.
2. Deploy `user-service` and `ledger-service` as web services with the variables above. Use a long
   random `JWT_SECRET` and `APP_ENCRYPTION_KEY`, and real admin credentials.
3. Deploy `ledger-frontend`. Its `nginx.conf` proxies `/api/...` to hosts named `user-service` and
   `backend`. On a platform without docker-compose networking, change those two `proxy_pass` hosts to
   the deployed service URLs. The browser then talks to a single origin, so no CORS setup is needed.
