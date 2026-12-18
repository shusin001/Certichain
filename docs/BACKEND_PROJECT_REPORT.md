# CertiChain Backend and Project Guide

## How to use this guide

This report is a code-based explanation of the CertiChain repository, written to help you study the project and discuss it in interviews. It separates **implemented behavior** from **design interpretation**. The code and README describe a local portfolio demo with fictional issuer and certificate data. Do not present it as a production credential authority, a public blockchain, or a connection to a real college, company, or DigiLocker.

A useful study method is to follow one action end to end: UI event → HTTP request → controller → repository/entity → response → audit event. Then try explaining the same flow without reading this document.

## 1. Short project description

**CertiChain is a local certificate issuance, revocation, and public verification demo.** An issuer signs in using credentials configured at backend startup, creates certificate records, and can revoke or replace them. A recipient or verifier can open a public URL or QR locator and see the record's current verification status. The backend stores certificate and audit records in MySQL and uses SHA-256 digests to detect whether certificate fields changed after issuance.

### 30-second interview pitch

> “I built CertiChain as a full-stack credential lifecycle demo. The React UI talks to a Java 17 Spring Boot REST API. An issuer can sign in, issue a certificate, revoke it, or create a linked replacement. Each certificate gets a public ID and a SHA-256 digest over its key fields. A public endpoint recomputes that digest and reports whether the record is valid, expired, revoked, or altered. The data is persisted with Spring Data JPA in MySQL, while lifecycle actions are written to a hash-linked audit table. It is intentionally a local demo: it uses fictional issuer data and does not integrate with a blockchain or verify an issuer externally.”

Only use “I built” if that accurately reflects your contribution. Otherwise change it to “The project implements.”

## 2. Purpose, vision, and trust model

### Product problem it demonstrates

Paper or emailed credentials can be difficult to check quickly, and a copied document may be altered. CertiChain demonstrates a workflow in which an issuer creates a record once and shares a stable public locator. A verifier checks the current backend record instead of relying only on a screenshot or paper copy.

### Intended vision (interpretation)

The product direction appears to be making credential issuance and checking straightforward: an issuer manages a registry, a holder shares a URL/QR, and a verifier gets a compact status result. The demo emphasizes visible lifecycle state and tamper detection while keeping public verification simple.

### Trust boundaries

- **Issuer confirmation is the origin of the claim.** The system assumes the issuer entered truthful recipient/course/date information. The hash cannot establish that the original claim was true.
- **The database is authoritative for this demo.** Public verification consults the current database record. There is no independent network of validators.
- **SHA-256 is a change detector here.** The digest is recomputed from selected certificate fields and compared to the stored digest. It is not a digital signature and does not stop a privileged database operator from changing both data and digest.
- **Audit chaining is lightweight tamper evidence.** An event stores the previous event's hash and a hash for itself. The chain is stored in the same database, is not externally anchored, and the code does not verify the chain on reads.
- **QR codes are locators.** They encode a URL to the public verification page; they do not contain or cryptographically prove the certificate.
- **Public data is reduced but not private.** The response exposes recipient, course, issuer, issue date, expiry date, status, and verification time. Do not put sensitive data into demo records.

## 3. Technology stack and responsibilities

| Technology | Where | Role in this project |
|---|---|---|
| Java 17 | Backend | Language/runtime for the REST API and domain records. |
| Spring Boot 3.4.2 | `backend/pom.xml` | Application startup and auto-configuration. |
| Spring Web MVC | Backend | REST controllers, JSON request/response handling, and CORS configuration. |
| Spring Data JPA / Hibernate | Backend | Repository interfaces, ORM mapping, and schema updates. |
| Jakarta Validation | Backend | Request record constraints such as `@NotBlank` and `@NotNull`, activated with `@Valid`. |
| Spring Security Crypto / BCrypt | `AuthService` | Password hash creation and password verification. This is not the full Spring Security filter-chain framework. |
| MySQL 8.4 | Local runtime database | Persistent certificate and audit tables. Runtime driver is MySQL Connector/J. |
| H2 | Tests | In-memory test database, so lifecycle tests need not connect to local MySQL. |
| Maven | `backend/pom.xml` | Dependency and backend build management. |
| React | `frontend/src/main.jsx` | Single-page user interface. |
| Vite | `frontend/package.json` | Frontend development server/build. |
| `qrcode` | Frontend | Renders verification links as QR images in the browser. |
| `lucide-react` | Frontend | UI icons. |
| SHA-256 / UUID / SecureRandom | Java standard library | Integrity digest, public ID generation, and random bearer token generation. |

### Configuration

`application.properties` sets server port 8080, default MySQL URL/user, environment-driven password, and `spring.jpa.hibernate.ddl-auto=update`. `DB_URL`, `DB_USER`, and `DB_PASSWORD` can override database defaults. `DEMO_ISSUER_USERNAME` and `DEMO_ISSUER_PASSWORD` configure the single demo issuer. The password is BCrypt-hashed in memory during service construction. The README says `db/migration` is reserved for future Flyway use; Flyway is not currently a dependency or active migration system.

The frontend defaults its API host to the current page hostname on port 8080, under `/api`, and supports `VITE_API_BASE_URL` override. CORS allows localhost, loopback, and private LAN IPv4 Vite origins on port 5173.

## 4. Architecture and code map

### Request path

```text
Browser (React/Vite)
   | JSON REST + optional Authorization: Bearer <token>
   v
CertController (routing, validation, workflow decisions)
   | Spring Data repository calls
   +----------------------------+
   v                            v
CertRepository              AuditRepository
   |                            |
   +------------ MySQL ----------+
```

The backend currently has a controller and repository/entity layers. There is no separate certificate application service class: certificate workflow logic, hashing, and audit creation are in `CertController`. `AuthService` is a separate service for login/session checks. Thus, the README architecture diagram's “application services and validation” is a conceptual view, not a fully separated service layer in the current code.

### Important backend files

- `CertiChainApplication.java`: Spring Boot entry point.
- `CertController.java`: API routes, request records, certificate operations, SHA-256, and audit event creation.
- `AuthService.java`: demo credential check, BCrypt, in-memory bearer sessions, and issuer authorization.
- `Certificate.java`: JPA entity persisted as `certificates`.
- `Audit.java`: JPA entity persisted as `audit_events`.
- `CertRepository.java`: JPA operations for certificates, including lookup by public ID.
- `AuditRepository.java`: JPA operations and newest-first audit query.
- `CorsConfig.java`: browser cross-origin rules for `/api/**`.
- `application.properties`: server/database/issuer settings.
- `CertificateLifecycleTest.java`: HTTP-level lifecycle and authorization tests using Spring Boot/MockMvc.

## 5. Data model

### Certificate (`certificates`)

| Field | Meaning |
|---|---|
| `id` | Internal numeric primary key generated by the database. |
| `publicId` | Unique external identifier, formatted `CC-` plus 16 uppercase hex characters derived from a UUID. |
| `recipient`, `course` | Name and award/course shown in the public verification result. |
| `issueDate`, `expiryDate` | Issue date is required; expiry is optional. |
| `issuer` | Fixed demo issuer label: “Northstar Skills Institute (DEMO)”. |
| `status` | Starts as `VALID`; revocation changes it to `REVOKED`. Expiry is computed during verification rather than persisted as a status transition. |
| `revokeReason` | Required reason captured when revoked. |
| `replacesPublicId` | Optional link from a replacement certificate to the original public ID. |
| `integrityHash` | SHA-256 of the canonical string built from public ID, recipient, course, issue date, expiry date, and issuer. |

### Audit event (`audit_events`)

An audit record has a database ID, certificate ID, action, actor, free-text detail, creation timestamp, previous hash, and event hash. Actions currently include `ISSUED`, `REVOKED`, and `VERIFIED`. Public verification is recorded with actor `PUBLIC`; issuer actions use the configured issuer username.

The event hash input in current code is `previousHash + id + action + detail + createdAt`. It does not include the `actor` field, and concatenates values without explicit separators/canonical encoding. This is suitable as a demo illustration, but should not be described as a robust audit proof.

## 6. API reference and access

| Method and route | Access | Behavior |
|---|---|---|
| `POST /api/login` | Public | Accepts JSON `username` and `password`; returns bearer token and demo issuer label. |
| `GET /api/certificates` | Issuer token required | Returns all certificate entities. |
| `POST /api/certificates` | Issuer token required | Validates and creates a certificate, computes integrity digest, persists it, then adds issuance audit event. Returns 201. |
| `POST /api/certificates/{id}/revoke` | Issuer token required | Finds by public ID, rejects already-revoked record, sets status and reason, persists, then adds revocation event. |
| `GET /api/verify/{id}` | Public | Returns `NOT FOUND` for unknown ID; otherwise writes a verification audit event and returns public details plus computed status. |
| `GET /api/audit` | Issuer token required | Returns events newest-first. |

### Validation and errors

Login username/password, create recipient/course/issue date, and revoke reason have Jakarta validation constraints. Creation also rejects expiry dates before issue dates with HTTP 400. Missing/invalid credentials are rejected by `AuthService`; missing record during revocation yields HTTP 404, and double revocation yields HTTP 409. Invalid/expired sessions yield HTTP 401; an unknown but syntactically presented bearer token yields HTTP 403.

There is no custom global exception response format. Spring's default error handling is used, and the frontend attempts to show the JSON `message` property.

## 7. Core workflows and data flows

### A. Issuer login

1. Issuer enters configured username and password in the React form.
2. Frontend sends `POST /api/login` with JSON fields exactly `username` and `password`.
3. `AuthService` checks that configuration is present, compares username, and verifies the supplied password against the in-memory BCrypt hash.
4. On success it generates 32 random bytes using `SecureRandom`, URL-safe Base64 encodes them, stores the token with an expiry eight hours later, and returns it.
5. Frontend stores the token in `localStorage` and sends it as `Authorization: Bearer ...` on issuer-only calls.

Sessions are process-local. Restarting the backend clears the session map and invalidates all tokens. There is no user registration, refresh-token mechanism, persistent session store, or multi-issuer identity management.

### B. Certificate issuance

1. Issuer fills recipient, course, issue date, and optional expiry date.
2. Frontend sends `POST /api/certificates` with a bearer token.
3. Controller authorizes issuer and validates the request. It checks expiry is not earlier than issue date.
4. A public ID is created from a random UUID; issuer and initial status are assigned.
5. The controller builds a pipe-delimited canonical payload from selected fields and stores its SHA-256 hex digest.
6. `CertRepository.save` persists the certificate.
7. Controller writes an `ISSUED` audit event, linked to the most recently stored event hash (or `GENESIS`).
8. Response returns the created entity, including its public ID and integrity hash; UI refreshes registry and audit list.

### C. Public verification

1. Holder shares a URL `/verify/{publicId}`. Frontend also generates a QR code encoding that URL.
2. The verification page calls `GET /api/verify/{id}`; no token is required.
3. Unknown ID returns a status of `NOT FOUND` with a timestamp and does not create an audit event.
4. Found records generate a `VERIFIED` audit event and the backend recomputes the hash over current selected fields.
5. Status precedence is: integrity mismatch → `INTEGRITY CHECK FAILED`; otherwise revoked → `REVOKED`; otherwise expiry date before server's current local date → `EXPIRED`; otherwise → `VALID`.
6. Public JSON includes selected certificate fields, status, verification time, and `demo: true`.

Note that an expiry date equal to today is still valid in the current comparison; it becomes expired after that date. The API does not return `revokeReason` in public verification.

### D. Revocation and correction/replacement

1. Issuer chooses revoke; UI prompts for a reason and sends the revoke endpoint.
2. Backend validates issuer, looks up public ID, changes status to `REVOKED`, saves reason, then appends `REVOKED` audit event.
3. For a correction, UI first revokes the original. It then asks for replacement recipient/course and sends a new create request with `replacesPublicId` pointing to the original.
4. The old record remains revoked; the replacement is a separate certificate record. The registry UI displays the relationship as “Replaces” and “Superseded by.”

The replacement operation is two HTTP requests, not one atomic backend transaction. If the replacement request fails after revocation, the original remains revoked; the frontend explicitly reports that outcome.

### E. Developer/system flow

At startup, Spring Boot reads properties/environment, builds the application context, creates the `AuthService`, hashes the configured demo password if present, and connects JPA/Hibernate to the configured database. Hibernate `ddl-auto=update` updates schema as needed. For each request, Spring MVC routes to `CertController`; `@Valid` runs bean validation; the controller calls repositories; JPA/Hibernate maps entities to rows; Jackson serializes response objects to JSON. CORS permits configured frontend origins to call the API from browsers.

## 8. Security, reliability, and privacy review

### Implemented safeguards

- Password is not stored as plaintext in the service; BCrypt hash is created at startup.
- Tokens are generated from cryptographically secure random bytes and have an eight-hour expiry.
- Issuer-only operations check the bearer token.
- Certificate ID is unique in the database.
- Public verification returns only a selected subset of certificate fields.
- Certificate field changes covered by the hash are detectable during public verification.
- Request validation and date ordering checks prevent some invalid input.

### Limits visible in this version

- One configured issuer identity; no accounts, roles, password changes, or production identity provider.
- Token map is in memory, with no revocation/logout server endpoint, rate limit, or persistence. UI logout only removes the browser token.
- No HTTPS/TLS setup is included in the repository's local run instructions; use a secure deployment edge if exposed beyond a local demo.
- No rate limiting or abuse controls for public verification/login.
- No explicit DTO layer for responses: issuer list/create/revoke return JPA entities, which also exposes `integrityHash` and internal `id` to the signed-in issuer UI/API.
- Hash is unkeyed. A database writer able to change both certificate data and hash can forge consistency. SHA-256 does not prove issuer identity or truth of claims.
- Audit chain is not independently stored or verified and has no locking/transaction strategy for concurrent writes. Concurrent operations may read the same previous hash and create branches; hash input omits actor and is not unambiguously encoded.
- Certificate save and audit save are separate calls without an explicit transaction boundary in controller code; partial completion is possible if the second write fails.
- Public unknown-ID checks are not audited, while known-ID checks are.
- No pagination or filtering API for potentially large registry/audit tables; frontend filters registry data after loading it all.
- `ddl-auto=update` is convenient for a demo but not a controlled production schema migration strategy.
- No external issuer, blockchain, email delivery, document file, or credential standard integration is present.

These are useful interview discussion points. Frame them as known demo constraints and possible next steps rather than claiming the project already solves them.

## 9. Testing and what it demonstrates

`CertificateLifecycleTest` is a Spring Boot integration-style test using MockMvc and the H2 test configuration. It exercises HTTP routes and repository state. The tests cover:

- A normal verification, unknown public ID, revocation result, expired result, and tampered certificate field result.
- Unauthorized requests without a token and forbidden requests with fabricated tokens.
- Replacement linkage to the revoked original.

The README documents `cd backend && mvn test`. This report has not run the tests. If you want to verify locally, run that command after reviewing the code and environment. The tests currently do not cover token expiration timing, invalid date validation, audit hash verification, concurrency, or database failure scenarios.

## 10. Recruiter and technical interview preparation

### Likely questions with answer guidance

**What problem does the project solve?**
It demonstrates a faster share-and-check credential flow: issuer records a credential, holder shares a locator, verifier checks current record/status. Emphasize that this repository is a local demo, not an actual external credential authority.

**Why use a hash?**
To detect whether selected fields differ from the values that were hashed at issuance. It offers integrity checking against accidental/unauthorized field edits when the stored digest remains unchanged. It does not establish truth, ownership, or authorship; a signature or trusted issuer system would be needed for stronger guarantees.

**Why not blockchain?**
The current goal is to demonstrate lifecycle and verification with a straightforward database-backed app. A blockchain would add operational complexity and would not by itself make issuer claims true. The README explicitly states there is no public blockchain or personal data publication.

**How does authentication work?**
A single username/password comes from environment configuration. Password is BCrypt-hashed at startup. Successful login receives a random 32-byte bearer token stored in a concurrent in-memory map for eight hours. It is simple for a local demo but sessions disappear on restart and it is not a complete production identity system.

**How is tampering detected?**
The API recomputes a SHA-256 digest from public ID, recipient, course, issue/expiry dates, and issuer. If it differs from `integrityHash`, status is `INTEGRITY CHECK FAILED`.

**What are the status outcomes?**
Not found for missing ID; then for existing records integrity failure takes precedence, followed by revoked, expired, and valid. Expiration is calculated when verifying, not stored as a scheduled status update.

**What does the audit chain add?**
Each event points to the prior event hash and hashes event details, providing a demo tamper-evidence pattern. It is not a secure immutable ledger: same-database administrators can alter it, the application does not validate the chain, and concurrent writes are not serialized.

**What happens when issuing a correction?**
The original is revoked with a reason and a new record is issued with `replacesPublicId`. This is two calls; failure in the second leaves the original revoked. That is a clear candidate for a transactional backend workflow.

**Why Spring Data JPA?**
It gives repository abstractions and ORM persistence for entity-backed CRUD operations. Be prepared to discuss tradeoffs: convenient mapping versus explicit SQL control, and why schema migrations and DTO boundaries matter as the app grows.

**What would you improve next?**
A credible order: extract certificate lifecycle logic into a service and add transaction boundaries; use response/request DTOs; add explicit schema migrations; persist/manage issuer identities and sessions with production-grade auth; verify and serialize audit chain writes; paginate list endpoints; add rate limiting/monitoring; add stronger automated tests; deploy with TLS and secrets management. Avoid saying you would add blockchain as the automatic first fix.

### Counterquestions to expect

- Who is allowed to issue certificates, and how do you know that issuer is legitimate?
- What happens if the database row and integrity hash are both changed?
- Why is the audit log trustworthy if it is in the same database?
- Does a QR code prove authenticity?
- What fields are included in the certificate digest, and which are omitted?
- What happens if audit persistence fails after certificate persistence?
- How would concurrent audit writes behave?
- Why are sessions lost after a backend restart?
- Can a verifier see private information? What should be excluded?
- How would you handle a very large certificate registry?
- How would you migrate the schema safely in production?
- What tests would you add for auth expiry, date boundaries, and partial failures?

### Honest explanation of limitations

A strong interview answer can acknowledge: “This is a portfolio demo focused on illustrating certificate lifecycle and tamper detection. It has a single configured issuer, process-local sessions, and same-database audit records. I understand those are not production guarantees. The next engineering step would be to move workflows into transactional services, strengthen identity/session management, verify audit integrity, and use controlled migrations and deployment security.”

## 11. Suggested self-study path

1. **HTTP and REST:** methods, status codes, JSON, bearer authorization, CORS.
2. **Spring Boot request handling:** annotations, dependency injection, `@RestController`, request records, `@Valid`, exceptions.
3. **Persistence:** JPA entities, primary keys, repositories, Hibernate schema behavior, transactions, migrations.
4. **Password security and sessions:** BCrypt, secure randomness, bearer tokens, expiration, session storage.
5. **Cryptographic integrity:** SHA-256, canonical serialization, hash versus HMAC versus digital signature.
6. **Audit design:** append-only records, chaining, ordering, concurrency, external anchoring, verification.
7. **Frontend integration:** React state/effects, fetch, localStorage, QR generation, UI error paths.
8. **Testing:** MockMvc integration tests, H2 differences from MySQL, boundary and failure tests.

For each area, answer three questions in your own words: what it does here, why the project needs it, and what would change in a production system.

## 12. Quick glossary

- **Bearer token:** a secret value presented by a client to prove a session; whoever possesses it can act as that session until expiry/revocation.
- **BCrypt:** password hashing algorithm designed to make guessing expensive; it is not encryption that can be reversed.
- **CORS:** browser policy that controls which web origins may call an API.
- **Entity:** Java object mapped to a database table by JPA.
- **Integrity hash/digest:** fixed-length result computed from data; matching detects unchanged input under the assumed trusted stored digest.
- **JPA/Hibernate:** Java persistence specification and a popular implementation that maps objects to relational tables.
- **Repository:** data access abstraction used to query and save entities.
- **Transaction:** a unit of database work that succeeds or rolls back together.
- **DTO:** a purpose-built request/response shape, separate from persistence entities.
- **Hash chain:** sequence where each event hash incorporates the previous event's hash.
- **Idempotency:** property where repeating a request produces no unintended additional effect; issuance/revocation here are not designed as fully idempotent operations.

## 13. Source map for follow-up reading

Read in this order:

1. `README.md` — stated product scope, run steps, demo flows, and trust limits.
2. `frontend/src/main.jsx` — UI workflows and exact API calls.
3. `CertController.java` — backend routes and certificate lifecycle logic.
4. `AuthService.java` — login and session model.
5. `Certificate.java` and `Audit.java` — persisted fields.
6. Repositories and `application.properties` — persistence and configuration.
7. `CertificateLifecycleTest.java` — behaviors the tests assert.

