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

**Deployment URL:** https://ledger-frontend-lwoc.onrender.com (Render free plan: the first request after
idle time can take up to a minute while the services wake up).

## Team

Solo project: Brandon ([Bradondev](https://github.com/Bradondev)).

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
- **Dashboard:** net worth with a 6- or 12-month trend, this month's income / spent / saved, spending
  by category, and the budgets closest to their limit.
- **Accounts view:** accounts shown as a scrollable stack of cards; opening one shows its balance
  history and recent activity.
- **Budgets:** monthly limits per category, with a live alert the first time one goes over.
- **AI insights:** Claude reads the month's numbers and points out what stands out, on demand.
- **Real-time:** Server-Sent Events push changes to every open tab.

## APIs used

| API | Type | How it's used |
|---|---|---|
| **Ledger REST API** (this project) | Private: JWT bearer token | Everything the frontend does: accounts, transactions, budgets, summaries, admin. See [Authentication and authorization](#authentication-and-authorization). |
| **[Plaid](https://plaid.com/docs/)** | Private: client ID + secret, per-bank access tokens | Links real bank accounts; imports accounts, balances and transactions, then keeps them in sync on a schedule. |
| **[Frankfurter](https://frankfurter.dev/)** | Public: no key | Daily ECB exchange rates, used to convert every account into your base currency for net worth and summaries. |
| **[Claude API](https://docs.anthropic.com/)** (Anthropic) | Private: API key (`ANTHROPIC_API_KEY`) | AI insights on the dashboard: reads the month's totals, categories, cash flow and budgets and returns a headline plus 3-5 specific observations and next steps. |

Plaid's free sandbox is enough for development and demos. Claude is called only when you press
**Generate** on the AI insights card (model `claude-opus-5-5`, low effort, structured JSON output, 60 s
timeout); it receives aggregates only, never account names, institutions or individual transactions,
and a repeat click within 30 seconds reuses the last answer. Frankfurter has no key and no published
rate limit; ledger-service caches rates for an hour.

## Data model

PostgreSQL 16. Each service owns its tables and migrates them with Flyway
(`*/src/main/resources/db/migration`).

| Table | Service | What it holds |
|---|---|---|
| `users` | user-service | email, BCrypt `password_hash`, `display_name`, `user_type` (`NORMAL` / `ADMIN`), `user_status` (`VERIFIED` / `UNVERIFIED` / `SUSPENDED`), `base_currency`, `last_login_at` |
| `accounts` | ledger-service | one row per account: `owner_id`, `account_type` (`ASSET` / `LIABILITY` / ...), `subtype` (checking, credit card, loan...), `currency`, `institution`, `mask`, `source` (`MANUAL` / `PLAID` / `SYSTEM`), `archived` |
| `transactions` | ledger-service | one business event: `transaction_type` (income, expense, transfer, adjustment, reversal), `amount`, `currency`, `from_account_id` / `to_account_id`, `category`, `merchant_name`, `occurred_at`, unique `idempotency_key`, `status` (`POSTED` / `REVERSED`), `reverses_transaction_id` |
| `ledger_entries` | ledger-service | the double-entry lines behind each transaction: `account_id`, `amount > 0`, `entry_type` (`DEBIT` / `CREDIT`), `effective_at`. Every transaction's debits equal its credits. |
| `budgets` | ledger-service | `owner_id`, `category`, `monthly_limit`, `currency`, `last_alerted_month` |
| `plaid_connections` | ledger-service | one per linked bank: encrypted `access_token`, `institution_name`, `sync_cursor`, `status`, `last_synced_at` |

```
users 1 ──< accounts 1 ──< ledger_entries >── 1 transactions
users 1 ──< budgets
users 1 ──< plaid_connections 1 ──< accounts (bank-linked ones)
```

Balances are never stored: an account's balance at any time is the sum of its ledger entries up to
then, which is how balance history and "as of" balances work. `owner_id` refers to `users.id` across
the service boundary, so it is not a database foreign key.

## Authentication and authorization

- **Login:** `POST /api/auth/register` and `POST /api/auth/login` (user-service) check the password
  against its BCrypt hash and return a JWT signed with HS256 using `JWT_SECRET`. The token's subject
  is the user's id, it carries the user's role, and it expires after `JWT_TTL` (default 8 hours).
  Suspended users can't log in.
- **Every other request** must send `Authorization: Bearer <token>`. Both services validate the
  signature with the same `JWT_SECRET` (Spring Security OAuth2 resource server); a missing, expired or
  tampered token gets **401**.
- **Roles (RBAC):**
  - `NORMAL`: manages only their own accounts, transactions, budgets, bank links and profile.
  - `ADMIN`: everything above, plus `/api/admin/**`, which lists, suspends, re-roles and deletes users
    (user-service), and shows platform stats and forces bank syncs (ledger-service).
  - Enforced twice: `hasRole("ADMIN")` on `/api/admin/**` in each `SecurityConfig`, and
    `@PreAuthorize("hasRole('ADMIN')")` on the admin controllers. A `NORMAL` user gets **403**.
  - The first admin comes from `ADMIN_EMAIL` / `ADMIN_PASSWORD` at startup; admins can promote others.
- **Data ownership:** the ledger reads the user id from the verified token (`CurrentUser.id(jwt)`), never
  from the request body, and scopes every query to it, so one user can't read or change another's data.
- **Secrets:** come only from environment variables (`.env` is git-ignored). Plaid access tokens are
  encrypted at rest with `APP_ENCRYPTION_KEY`.

Quick check with Postman (`postman/ledger.postman_collection.json`): `GET /api/accounts` without a token
returns 401, with a token returns 200; `GET /api/admin/users` as a `NORMAL` user returns 403.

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
| ledger-service | `/api/accounts` (CRUD, `/{id}/balance`, `/{id}/history`), `/api/transactions` (CRUD, `/transfer`, `/export`, `/categories`), `/api/budgets` (CRUD), `/api/summary`, `/api/summary/net-worth-history`, `/api/insights` (GET last, POST generate), `/api/fx/latest`, `/api/fx/convert`, `/api/plaid/*`, `/api/connections`, `/api/events/stream`, `/api/admin/ledger/*` (ADMIN) |

Errors always come back as `{"timestamp","status","error","message"}`.

## Configuration

| Variable | Used by | Notes |
|---|---|---|
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | both | Postgres connection |
| `JWT_SECRET` | both | **must be identical**, at least 32 characters |
| `JWT_TTL` | user-service | token lifetime, ISO-8601 duration, default `PT8H` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | user-service | creates or promotes the first admin at startup |
| `APP_ENCRYPTION_KEY` | ledger-service | encrypts Plaid access tokens; changing it means re-linking banks |
| `PLAID_CLIENT_ID`, `PLAID_SECRET`, `PLAID_ENV` | ledger-service | `sandbox` or `production` |
| `ANTHROPIC_API_KEY` | ledger-service | Claude API key for AI insights; leave empty to turn the feature off |
| `AI_MODEL` | ledger-service | Claude model for insights, default `claude-opus-5-5` |
| `PLAID_SYNC_INTERVAL` | ledger-service | ISO-8601 duration, default `PT6H` |
| `APP_CORS_ORIGINS` | both | only needed if the frontend is served from a different origin |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | both | alternative to `SPRING_DATASOURCE_*` (what Render provides) |
| `PORT` | both | defaults 8081 / 8080 |
| `USER_SERVICE_URL`, `LEDGER_SERVICE_URL`, `PORT` | frontend | where nginx proxies the API; defaults match docker-compose |

## Deploying

### Render (Blueprint)

[`render.yaml`](render.yaml) describes the whole stack on Render's free plan: a Postgres database, the
two Spring services and the frontend. `JWT_SECRET` and `APP_ENCRYPTION_KEY` are generated for you.

1. In the [Render dashboard](https://dashboard.render.com): **New > Blueprint**, connect GitHub, pick this
   repository and the branch to deploy (`main` once the PR is merged).
2. Render asks for the values it can't generate:
   - `ADMIN_EMAIL`, `ADMIN_PASSWORD`: your admin login
   - `PLAID_CLIENT_ID`, `PLAID_SECRET`: sandbox keys (optional; only bank linking needs them)
   - `ANTHROPIC_API_KEY`: a Claude API key (optional; only AI insights needs it)
   - `USER_SERVICE_URL`, `LEDGER_SERVICE_URL`: enter
     `https://ledger-user-service.onrender.com` and `https://ledger-service.onrender.com`
3. Click **Apply**. The first build takes several minutes.
4. Check the real URLs on each service's page. If Render added a suffix (because a name was taken),
   update `USER_SERVICE_URL` / `LEDGER_SERVICE_URL` on **ledger-frontend** (no trailing slash) and
   redeploy it.
5. Open the **ledger-frontend** URL. That's the app's public URL; put it at the top of this README.

How it fits together: the browser only talks to the frontend; its nginx (`ledger-frontend/nginx.conf.template`)
proxies `/api/auth`, `/api/users` and `/api/admin/users` to user-service and the rest of `/api` to
ledger-service, so no CORS setup is needed. The services read the database from `DB_HOST`, `DB_PORT`,
`DB_NAME`, `DB_USER` and `DB_PASSWORD`, which the Blueprint fills in from the database.

Free plan notes: services sleep after about 15 minutes idle and take up to a minute to wake on the next
request (open the app a few minutes before a demo), and the free database expires after 30 days unless
upgraded.

### Other hosts

Each folder has its own Dockerfile, so any container host works. Give both services the same
`JWT_SECRET`, either `SPRING_DATASOURCE_URL` or the `DB_*` variables, and set the frontend's `PORT`,
`USER_SERVICE_URL` and `LEDGER_SERVICE_URL`.

## Known limitations

- **Free hosting:** on Render's free plan the services sleep when idle (slow first request) and the free
  database expires after 30 days.
- **Plaid** has only been run against a local mock so far; real sandbox keys still need to be set and
  tested end to end.
- **Suspending a user** blocks new logins, but a token they already hold stays valid until it expires
  (`JWT_TTL`, 8 hours by default). There are no refresh tokens or token revocation.
- **The JWT is kept in the browser's localStorage**, so it would be exposed to any XSS bug in the frontend.
- **Currencies Frankfurter doesn't cover** are left out of net worth and summaries (the dashboard names them under net worth).
- **Budgets** are monthly only, one per category.
- **AI insights** are kept in memory per user (lost on restart) and cost a few cents per generation.
