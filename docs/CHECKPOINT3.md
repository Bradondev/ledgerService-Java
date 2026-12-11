# Checkpoint 3 – draft answers

Draft answers for each question, built from real responses captured from the running app.
Screenshots still need to be taken: run the Postman collection in `postman/` and open the frontend.
Anything marked **TODO** is something only you can fill in.

---

## Q1 – Team & repository

- Team: **TODO** (e.g. "Solo")
- Repository: https://github.com/Bradondev/ledgerService-Java
- Changes since the last checkpoint: the backend is now split into two Spring Boot services,
  `user-service` (accounts/login/roles) and `ledger-service` (money). The React frontend is in
  `ledger-frontend`. All of it is in the same repository.

---

## Q2 – API 2: Plaid (private)

- **API name:** Plaid API (https://plaid.com/docs/api/)
- **Purpose:** links the user's real bank accounts (checking, savings, credit cards, loans) so every
  account shows up in one ledger. Plaid returns the accounts, their balances and the transaction
  history. The app imports them and keeps them in sync every 6 hours or when you press "Sync now".
- **Public or private:** **Private.** Every request needs our `client_id` + `secret` from the Plaid
  dashboard. Reading a user's bank also needs a per-bank `access_token`, which only exists after the
  user logs in to their bank through Plaid Link (an OAuth-style flow: link token → bank login →
  public token → exchanged server-side for the access token). The secrets live only in the server's
  environment variables. Access tokens are stored encrypted (AES-256-GCM) in the database.
- **Endpoints in our backend:** `POST /api/plaid/link-token`, `POST /api/plaid/exchange`,
  `POST /api/plaid/sandbox/connect`, `GET /api/connections`, `POST /api/connections/{id}/sync`,
  `DELETE /api/connections/{id}`
- **Screenshot:** Postman folder "7. Private API – Plaid" → *Sandbox connect*. **TODO:** set real
  sandbox keys first (see README).
- **Sample output** (`POST /api/plaid/sandbox/connect`):

```json
{
  "connectionId": "848da3fa-b171-4e8c-9c36-a68b13f75692",
  "institutionName": "First Platypus Bank",
  "accountsSynced": 2,
  "transactionsAdded": 3,
  "transactionsModified": 0,
  "transactionsRemoved": 0,
  "balanceAdjustments": 2,
  "syncedAt": "2026-11-22T20:42:22.947284895Z"
}
```

> This sample came from a local stand-in for the Plaid API (no real keys were available while
> building). Re-capture it with your sandbox keys before submitting. The shape is the same, but the
> counts will differ.

---

## Q3 – API 3: Frankfurter exchange rates (public)

- **API name:** Frankfurter (https://frankfurter.dev), European Central Bank reference rates
- **Purpose:** you can hold accounts in different currencies (e.g. a USD checking account and a
  EUR account). Frankfurter's rates convert every balance into your chosen base currency, so net
  worth, the per-bank totals, cash flow and budgets add up correctly. Rates are cached for an hour.
- **Public or private:** **Public.** No API key, no account, no OAuth. Anyone can call it.
- **Endpoints in our backend:** `GET /api/fx/latest?base=USD&symbols=EUR,GBP`,
  `GET /api/fx/convert?amount=900&from=EUR&to=USD`. The rates are also used inside `GET /api/summary`.
- **Screenshot:** Postman folder "6. Public API – Frankfurter FX", plus the dashboard's
  "FX rates from ECB" label.
- **Sample output:**

```json
{"base":"USD","date":"2026-11-20","rates":{"CAD":1.4307,"EUR":0.90992,"GBP":0.76192,"JPY":158.64}}
```
```json
{"amount":900,"from":"EUR","converted":989.10,"to":"USD","rateDate":"2026-11-20"}
```

> **TODO:** your checkpoint-2 API counts as the first of the three. If it was Plaid or Frankfurter,
> one more API is needed. Tell me which API you used and I'll adjust.

---

## Q4 – Authentication & RBAC

**How users log in (JWT):**
1. `POST /api/auth/register` or `POST /api/auth/login` (user-service). Passwords are hashed with
   BCrypt and never stored in plain text.
2. user-service returns a **JWT** signed with HS256. The token holds the user's id (`sub`) and **role** (`role`)
   and expires after 8 hours.
3. The frontend sends `Authorization: Bearer <token>` on every request to **both** services.
   ledger-service checks the signature with the shared secret, so it never needs to call
   user-service to know who you are.

Decoded token payload:
```json
{"sub":"4237236c-70eb-4ff7-b279-18241cdec0e9","role":"NORMAL","iss":"ledger-user-service",
 "name":"Sample User","email":"sample@ledger.local","iat":1795380867,"exp":1795409667}
```

**Roles and how they're stored:** two roles, `NORMAL` and `ADMIN`, stored in the `users.user_type`
column (PostgreSQL). Everyone registers as `NORMAL`: the register endpoint ignores any role field,
so nobody can make themselves admin. The first admin is created from the `ADMIN_EMAIL` /
`ADMIN_PASSWORD` environment variables at startup. After that, admins promote or demote users with
`PATCH /api/admin/users/{id}`. Accounts can also be `SUSPENDED`, which blocks login.

Sample rows from `users`:
```
                  id                  |        email        | display_name | user_type | user_status | password_hash
--------------------------------------+---------------------+--------------+-----------+-------------+---------------
 8ef61f28-f290-4bdd-aa82-f7732e213114 | admin@ledger.local  | Admin        | ADMIN     | VERIFIED    | $2a$10$M.qgm…
 4237236c-70eb-4ff7-b279-18241cdec0e9 | sample@ledger.local | Sample User  | NORMAL    | VERIFIED    | $2a$10$0196Z…
```

**Workflow per role:**
- **NORMAL user:**
  - registers or logs in
  - adds accounts by hand, or links a bank through Plaid
  - records income, expenses and transfers
  - sets monthly budgets
  - sees the dashboard (net worth across all accounts, cash flow, spending by category)
  - gets live updates
  - can only ever see their own data: another user's account id returns 404
- **ADMIN:**
  - everything a normal user can do, plus the Admin page
  - lists all users, changes roles and suspends or reactivates accounts
  - deletes users
  - sees system stats (users, accounts, bank connections in error, live streams)
  - triggers a sync of all banks
  - admins can't read anyone's balances or transactions: the admin endpoints only return totals, on
    purpose, because this is personal financial data
  - an admin can't demote or suspend themselves, and the last admin can't be deleted

**How roles are enforced (protected route example):** two layers. First, a URL rule in
`SecurityConfig` requires `ROLE_ADMIN` for everything under `/api/admin/**`. Second, the controller
itself is annotated `@PreAuthorize`. The `role` claim from the token becomes the Spring authority
`ROLE_ADMIN` or `ROLE_NORMAL`.

```java
// user-service/src/main/java/com/Brandon/user_service/security/SecurityConfig.java
.authorizeHttpRequests(auth -> auth
    .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
    .requestMatchers("/api/admin/**").hasRole("ADMIN")      // layer 1: URL rule
    .anyRequest().authenticated())
...
converter.setJwtGrantedAuthoritiesConverter(jwt ->
    List.of(new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role"))));

// user-service/src/main/java/com/Brandon/user_service/admin/AdminUserController.java
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")                          // layer 2: method security
public class AdminUserController { ... }
```

A NORMAL user's token on that route:
```
GET /api/admin/users   →  403
{"status":403,"error":"Forbidden","message":"You do not have permission to do that"}
```
No token at all on any `/api/**` route → `401 {"message":"Missing or invalid access token"}`.

**Ownership checks** (users can't read each other's data): every ledger query is scoped by the
user id from the token, e.g. `accountRepository.findByIdAndOwnerId(id, ownerId)`. Someone else's id
returns 404, so the API never even confirms that it exists.

**Real-time updates:** `GET /api/events/stream` (Server-Sent Events). When a transaction is
recorded, reversed or synced from the bank, or a budget goes over, the server pushes an event to
that user's open tabs only, after the database commit. The UI shows a toast and refreshes on its
own.

---

## Q5 – CRUD: Accounts

Core resource: **Account** (`/api/accounts`, ledger-service). Every request needs the Bearer token.
Transactions and budgets also have full CRUD (see Postman folders 4 and 5).

**Create** – `POST /api/accounts` → `201 Created`
```json
// request
{"name":"Everyday Checking","subtype":"CHECKING","institution":"Chase","mask":"4821","openingBalance":2500}
// response
{"id":"6b73b416-6317-4da9-a6d7-3757cea3d541","ownerId":"4237236c-70eb-4ff7-b279-18241cdec0e9",
 "name":"Everyday Checking","accountType":"ASSET","subtype":"CHECKING","currency":"USD",
 "institution":"Chase","mask":"4821","source":"MANUAL","connectionId":null,"archived":false,
 "balance":2500.00,"createdAt":"2026-11-22T20:54:27.272789541Z"}
```

**Read** – `GET /api/accounts` (all, with live balances) and `GET /api/accounts/{id}` → `200 OK`
```json
{"id":"6b73b416-…","name":"Everyday Checking","subtype":"CHECKING","balance":2500.00, …}
```

**Update** – `PATCH /api/accounts/{id}` → `200 OK`
```json
// request
{"name":"Main Checking","institution":"Chase Bank"}
// response
{"id":"6b73b416-…","name":"Main Checking","institution":"Chase Bank","balance":2500.00, …}
```

**Delete** – `DELETE /api/accounts/{id}` → `200 OK`
```json
{"id":"1e1d92af-fc26-4fdd-bbf0-467c91c2e0b2","outcome":"DELETED"}   // no money ever moved: removed
{"id":"6b73b416-6317-4da9-a6d7-3757cea3d541","outcome":"ARCHIVED"}  // has history: archived
```
An account with history is archived, not deleted. Deleting it would erase the other half of every
transfer it was part of, and the books would no longer balance.

Frontend: the **Accounts** page has Add / Edit / Delete buttons wired to these same calls.

---

## Reminder: deployment

See the README's "Deploying" section.
