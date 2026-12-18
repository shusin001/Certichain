# CertiChain

A local certificate issuing and verification demo. All issuer identities and records are fictional. It does not verify claims from Besant Technologies, colleges, DigiLocker, or any external organization.

## Requirements

Java 17+ and Maven, Node 20+, and MySQL 8.4. Create database/user (if not already present):

```sql
CREATE DATABASE certichain CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'certichain_app'@'localhost' IDENTIFIED BY 'choose-a-local-password';
GRANT ALL PRIVILEGES ON certichain.* TO 'certichain_app'@'localhost';
```

Set `DB_PASSWORD` in your shell. Optional `DB_URL` and `DB_USER` override defaults. Never put real credentials in source control. Hibernate creates tables on first run; `backend/src/main/resources/db/migration` is reserved for future Flyway migrations.

## Run locally

Terminal 1:

```sh
cd backend
read -s "DB_PASSWORD?Enter your MySQL password: " && export DB_PASSWORD
read "DEMO_ISSUER_USERNAME?Choose a local demo issuer username: " && export DEMO_ISSUER_USERNAME
read -s "DEMO_ISSUER_PASSWORD?Choose a local demo issuer password: " && export DEMO_ISSUER_PASSWORD
mvn spring-boot:run
```

Terminal 2:

```sh
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The app has no built-in demo username or password: set `DEMO_ISSUER_USERNAME` and `DEMO_ISSUER_PASSWORD` in the same shell that starts the backend, using the prompts above. The backend BCrypt-hashes the configured password at startup. Login JSON fields are exactly `username` and `password`. Login returns a random in-memory bearer token that expires after eight hours; restarting the backend invalidates sessions. If a certificate request returns 403 after a restart, sign out or reload the page to discard the old token and sign in again.
For another device on your LAN, open `http://<backend-host-LAN-IP>:5173` (for example `http://192.168.1.102:5173`). The frontend derives its API host from the page hostname and uses port 8080. To override it, set `VITE_API_BASE_URL` before starting Vite, for example `VITE_API_BASE_URL=http://192.168.1.102:8080/api npm run dev`. The backend allows Vite localhost, loopback, and private LAN IPv4 origins on port 5173.

## Demo flow

Sign in, issue a certificate, copy/open its verification link, and scan the displayed QR. Public verification needs no account. Return to issuer registry to revoke it with a reason, then refresh verification to see `REVOKED`. Issuance, revocation, and verification events are recorded in the audit table. Reset demo data by deleting rows from `audit_events` and `certificates` in schema `certichain`.

## API examples

```sh
curl -X POST localhost:8080/api/login -H 'Content-Type: application/json' -d '{"username":"YOUR_CONFIGURED_USERNAME","password":"YOUR_CONFIGURED_PASSWORD"}'
curl localhost:8080/api/verify/CC-YOURID
curl -H 'Authorization: Bearer YOUR_RETURNED_TOKEN' localhost:8080/api/certificates
```

Routes: `POST /api/login`, `GET/POST /api/certificates`, `POST /api/certificates/{id}/revoke`, `GET /api/verify/{id}`, `GET /api/audit`.

## Architecture

```mermaid
flowchart LR
 UI[React UI] -->|JSON / REST| C[Spring controllers]
 C --> S[Application services and validation]
 S --> R[Spring Data repositories]
 R --> DB[(Local MySQL)]
 UI -->|public link or QR locator| V[Public verification]
 V --> C
```

```mermaid
sequenceDiagram
 Issuer->>UI: Sign in and issue
 UI->>API: POST certificate
 API->>MySQL: Persist certificate + issuance event
 API-->>Holder: Public ID and verification URL
 Employer->>API: Verify via URL / ID / QR
 API->>MySQL: Check stored hash and current status; append event
 Issuer->>API: Revoke with reason
 API->>MySQL: Update status + append event
```

## Trust limits

Issuer confirmation is the source of the claim. SHA-256 detects changes by comparison with its stored value; it does not prove that the original claim was true. The hash-linked audit entries are lightweight tamper evidence, not independent issuer validation. QR codes are locators only. No personal data is published to a blockchain. Public response minimizes data to certificate details needed for verification.

## Limitations

Issuer passwords are configured through environment variables and BCrypt-hashed in memory; bearer sessions are random, process-local, expire after eight hours, and are invalidated on restart. The app has no registration, rate limiting, or production identity lifecycle. QR images are generated in the browser using the installed `qrcode` dependency and work offline after dependencies are installed. SHA-256 detects a mismatch against the stored digest; it does not prove the initial certificate claim was true. The audit hash chain is demo tamper evidence, not independent validation.

## Tests

Run backend tests with `cd backend && mvn test`. The focused lifecycle/auth tests use local test dependencies and do not require MySQL. Build with `cd backend && mvn -DskipTests package`.
