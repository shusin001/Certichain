# CertiChain Frontend Guide

## How to use this guide

This report explains the frontend as it exists in the repository and connects its UI actions to the backend API. It is intended as a study aid for describing the project in interviews. The frontend is a compact portfolio demo, not a production credential-management portal. The implementation is concentrated in one React file, so the report describes functional sections rather than a larger component directory that does not exist.

## 1. Short project description

The frontend is a React single-page interface for the CertiChain local certificate demo. It provides an issuer login screen, certificate issuance form, registry with search and lifecycle actions, QR/link sharing, audit history, and a public verification view. It communicates with the Spring Boot backend through JSON `fetch` requests. Certificate status, persistence, authorization decisions, hashing, and audit writes are backend responsibilities; the frontend presents the results and gathers input.

### 30-second interview pitch

> “The frontend is a React and Vite single-page app for CertiChain. It has two main experiences: an issuer workspace for signing in and managing certificate records, and a public verification page reached through a shareable URL or QR code. It calls a Spring Boot REST API with `fetch`, stores the issuer's bearer token in local storage, and renders the API's lifecycle and verification results. The UI also handles basic searching, prompts for revocation/correction details, and generates QR images in the browser. It is intentionally a compact demo, so the current UI is in one main JSX file and does not use a routing or data-fetching library.”

Use “I built” only if that describes your contribution; otherwise say “The frontend implements.”

## 2. User groups and frontend responsibilities

### Issuer

The issuer signs in with the one demo account configured for the backend. Once authenticated, they can issue a certificate, search the local registry, copy/open verification links, revoke a record, create a corrected replacement, and inspect recent audit events.

### Public verifier

A verifier can open `/verify/{publicId}` without signing in, or navigate to the verification form and enter an ID. The page displays the backend's returned status and the certificate's public details.

### What the frontend does not decide

The frontend does not independently decide that a credential is authentic. It asks the backend to verify the record. It does not calculate or validate the integrity hash, manage the audit chain, store certificate records, or establish that the configured issuer is a real organization. The QR code only encodes the URL.

## 3. Technology stack

| Technology | Where | Role |
|---|---|---|
| React | `frontend/src/main.jsx` | UI composition and component state. |
| JavaScript ES modules | Frontend | Browser-side workflow and API integration. |
| Vite | `frontend/package.json`, `index.html` | Local development server and frontend bundling. Dev server binds to `0.0.0.0`, allowing LAN access. |
| `fetch` | `main.jsx` | HTTP/JSON communication with the backend. No Axios or query cache is used. |
| `qrcode` | `main.jsx` | Converts a verification URL to a data URL image in the browser. |
| `lucide-react` | `main.jsx` | Icons for actions, branding, and status context. |
| CSS | `frontend/src/style.css` | Styling, responsive layout, typography, colors, and mobile breakpoints. |
| Browser `localStorage` | `main.jsx` | Persists the bearer token between page loads in that browser. |
| Browser History API | `main.jsx` | `pushState` changes the URL when leaving the verification screen. |

Package versions for React, Vite, the React plugin, and Lucide are declared as `latest`, while `qrcode` is pinned to a compatible major/minor range. The lockfile records the concrete resolved versions for a given install. Exact versions can change when dependencies are refreshed.

## 4. File and component map

- `frontend/index.html`: Vite HTML shell containing the `root` mount point and module entry script.
- `frontend/src/main.jsx`: Imports React and libraries, derives the API base URL, defines the QR helper, owns the app state and handlers, renders all views, and mounts the React root.
- `frontend/src/style.css`: Visual system and responsive layout. It imports DM Sans and Playfair Display from Google Fonts, then styles global elements, panels, forms, registry rows, audit history, verification view, and mobile breakpoints.
- `frontend/package.json`: Scripts (`dev`, `build`) and runtime dependencies.

There are no separate page files, CSS modules, router configuration, frontend API client module, or frontend test files in this repository. `App` and `QR` are the two named React components.

## 5. State and rendering model

`App` uses React `useState` for:

| State | Purpose |
|---|---|
| `token` | Current issuer bearer token, initialized from `localStorage.token`. |
| `rows` | Certificate records loaded for the registry. |
| `auditRows` | Audit records shown in the history section. |
| `query` | Client-side registry search text. |
| `view` | Chooses home/workspace or public verification view. Initial value depends on whether pathname contains `/verify/`. |
| `result` | Last public verification response. |
| `error` | Error text rendered in the UI. |
| `notice` | Success message after actions. |

`useEffect` has `token` as a dependency. When a token exists, it loads certificates and audit events. It also reads a verification ID from the current pathname and calls `verify` if one is present. The QR helper uses its own state for the generated image URL and regenerates the image when its `value` prop changes.

The app is not using a router: it inspects `location.pathname` on initial render, uses anchors for opening certificate links, and calls `history.pushState` in the verification “Home” action. `pushState` does not itself trigger a React render or a `popstate` handler; the click handler separately calls `setView`.

## 6. API configuration and request helper

The API base URL is selected as:

1. `VITE_API_BASE_URL`, if set at Vite build/dev time; otherwise
2. current page protocol + hostname + port `8080` + `/api`.

A trailing slash is removed. This supports local and LAN browser access when the frontend and backend are reachable on the expected ports. The backend CORS config must permit the frontend origin.

The `request(path, opts)` helper:

1. Calls `fetch(API + path, ...)`.
2. Merges default JSON headers, the current bearer token if present, and caller-supplied headers.
3. Parses the response as JSON.
4. On 401 or 403 for non-login routes, clears the stored token and React token state.
5. Throws an `Error` with the backend `message` when the response is not successful; otherwise returns parsed JSON.

This is intentionally small. It has no timeout, retry, cancellation, schema validation, or centralized loading state. Because it immediately calls `r.json()`, a non-JSON error response or empty body can throw a parsing error before the more useful status message is shown.

## 7. Page and interaction flows

### A. Login

1. The issuer enters a username in a field labeled “Email” and a password.
2. The form prevents normal browser submission and sends `POST /login` with `{username, password}`.
3. If successful, it writes the returned token to `localStorage.token` and updates React token state.
4. The token-dependent effect loads the registry and audit history.

Despite the “Email” label, the backend expects the configured username string; it does not implement email validation. The actual authentication logic is entirely on the backend.

### B. Registry load and search

After login, `load()` requests `/certificates` and `/audit`. The registry search filters the already-loaded `rows` array in the browser by a lowercase concatenation of recipient, course, and public ID. It does not issue a server search request. The UI renders every returned record, so large datasets would need backend pagination and search.

The list shows course, recipient, public ID, stored status, optional revocation reason, replacement relationship, action controls, and a QR code. The “Recent certificates” title is used, but the backend's `findAll()` has no explicit ordering, so the UI should not promise a specific recency order.

### C. Issue a certificate

1. Issuer enters recipient, course, issue date, and optional expiry.
2. Browser form constraints require recipient, course, and issue date.
3. The handler converts `FormData` to an object and sends it to `POST /certificates`.
4. On success it displays the returned public ID in a notice, resets the form, and reloads registry and audit data.

The frontend provides basic required-field checks; backend validation and date-order checks remain authoritative. Date inputs are sent in their browser form string representation. Empty optional values may be serialized as empty strings, so client/server parsing behavior should be considered when changing this flow.

### D. Share a record

The share URL is constructed from the current page origin: `${location.origin}/verify/${publicId}`. The copy icon writes that URL to the clipboard. The open icon opens `/verify/{publicId}` in a new tab. The QR component calls `QRCode.toDataURL` with a width of 90 pixels and margin of 1, then renders the resulting data URL as an image with descriptive alternative text.

The QR image is generated locally in the browser; no QR API service is called. A user still needs a reachable frontend and backend for the encoded URL to produce a live result.

### E. Verify publicly

1. A direct `/verify/{id}` URL initializes `view` as verification and the `useEffect` reads the ID.
2. `verify(id)` sends `GET /verify/{encodedId}` without requiring login.
3. The UI displays status, local-formatted verification time, course, recipient, issuer, and issue date when the response contains a certificate ID.
4. A `NOT FOUND` result has no `id`, so the status is shown but certificate detail fields are omitted.
5. The user can enter an ID in the verification form and submit it to the same handler.

The frontend colors only `VALID` green; every other result is red. It displays no expiry date even though the API returns one. It also shows the backend-provided status string directly. The small explanatory text notes that QR is a locator and that results reflect the local demo database.

### F. Revoke

The UI opens a browser `prompt()` for a revocation reason. If the user cancels or enters an empty string, it returns without an API request. Otherwise it sends `POST /certificates/{publicId}/revoke` with `{reason}`. On success it shows a notice and reloads the data. The revoke/correct controls are hidden for records whose stored status is already `REVOKED`.

### G. Correct and replace

This flow is deliberately sequential:

1. Prompt for correction reason.
2. Revoke the original by calling the revoke endpoint.
3. Prompt for replacement recipient and course.
4. Create a new certificate with today's UTC date, original expiry, and `replacesPublicId` set to the old public ID.
5. Display a notice and reload.

If the user cancels either replacement prompt or the create request fails, the original has already been revoked. The code catches the error, shows it, and reloads. This reflects the backend's two-request non-atomic lifecycle. `new Date().toISOString().slice(0,10)` uses the UTC calendar date, which can differ from the user's local date near midnight.

### H. Sign out

The sign-out handler calls `localStorage.clear()` and sets `token` to an empty string. This clears every localStorage key for this origin, not just the CertiChain token. There is no backend logout endpoint; clearing this browser copy does not remove the token from the backend session map, though the token expires after eight hours or disappears when the backend restarts.

## 8. Visual design and responsive behavior

The visual language uses a muted green palette, neutral page background, cards, small uppercase eyebrow labels, and a serif accent in the hero headline. CSS includes:

- Centered content with a maximum width of 1100px.
- Two-column issuer workspace on wider screens: issue form and registry.
- Single-column layout below 750px.
- Smaller page padding, hero typography, seal, registry rows, and search input at mobile sizes.
- An additional audit layout change below 600px.
- Focus outlines on inputs and a status color distinction.

The stylesheet imports Google Fonts at runtime. The UI can fall back to system sans-serif/serif fonts if that external font request is unavailable, but those imported fonts are not bundled locally.

## 9. Error handling and UX edge cases

- Login, create, revoke, correction, and verify handlers catch errors and place a message in shared `error` state.
- The registry `load()` catches errors silently. If loading fails, the user may see an empty/stale registry without an explanation.
- `error` and `notice` are not consistently cleared at the start of every new action, so old messages can remain visible.
- Clipboard write is not awaited and has no success/failure feedback; clipboard permissions may prevent copying.
- `QRCode.toDataURL` has no rejection handler, so QR generation failure is not surfaced in the UI.
- The verification route has no dedicated loading flag beyond the “Checking certificate…” fallback, and a prior `result` is not always cleared before a new manual lookup. Depending on prior page state, old result content could remain while a subsequent request is pending or fails.
- Native `prompt()` dialogs are simple but interruptive and not styled/accessibility-integrated with the app.
- There are no explicit disabled/loading states to prevent duplicate submissions.
- `localStorage` initialization assumes a browser environment; server-side rendering is not configured or intended.
- The new-tab verification anchor sets `target="_blank"` without a `rel` attribute.

These are code-review observations and useful areas for a follow-up iteration, not claims that the demo's primary flow is absent.

## 10. Frontend security and privacy notes

- A bearer token in `localStorage` is accessible to JavaScript running on the same origin. Production apps often consider secure, HttpOnly cookie sessions or carefully hardened token handling, depending on their architecture and CSRF/XSS model.
- Frontend validation is for user experience; the backend must remain authoritative.
- Public verification fields are rendered as text through React, which escapes text values by default. The app does not use `dangerouslySetInnerHTML`.
- Clipboard, URL, and QR data carry the public ID; the QR does not embed recipient/course data.
- The demo UI explicitly labels itself as a demo and tells verifiers that issuer claims are not externally confirmed.
- Google Fonts are requested from an external host; the README's offline QR statement concerns QR generation after package install, not necessarily all external font loading.

## 11. Testing and maintainability

The repository includes backend tests but no frontend unit, component, or browser automation tests. The UI is sufficiently compact for a demo, but because `main.jsx` combines routing decisions, API transport, forms, workflows, rendering, and URL handling, changes can become harder to isolate as features grow.

Reasonable next frontend steps would be:

1. Split the app into named components such as `LoginForm`, `CertificateForm`, `CertificateList`, `AuditHistory`, and `VerificationPage`.
2. Move API transport and URL configuration to a small client module.
3. Add explicit loading/error states and consistent message clearing.
4. Use a router if more routes/deep links are added; use a query library only if caching/retry/synchronization needs justify it.
5. Replace prompts with accessible dialogs/forms and add copy feedback.
6. Avoid clearing unrelated local storage and consider a deliberate session strategy.
7. Add frontend tests for login, issue, revoke/replacement cancellation, public verification, and error states.
8. Add API pagination/search before the dataset grows.

## 12. Recruiter and technical interview preparation

### Likely questions with answer guidance

**How is the frontend structured?**
A small React SPA mounted through Vite. Most functionality lives in `main.jsx`; `App` owns state and page flow, `QR` renders URL QR codes, and `style.css` provides responsive presentation.

**How does it communicate with the backend?**
A shared `request` helper uses browser `fetch`, JSON headers, and an optional bearer token. The API base comes from `VITE_API_BASE_URL` or the current hostname on port 8080.

**How does the user stay signed in?**
The returned bearer token is saved in `localStorage` and restored into React state on reload. An API 401/403 clears it. This is a demo convenience with XSS exposure and no server logout.

**How does QR verification work?**
The UI builds a URL containing the certificate's public ID and the `qrcode` package turns the URL into an image data URL. Scanning opens the app's public verification route, which requests the backend. The QR itself is only a locator.

**Where does search run?**
In the browser against the currently loaded registry array; there is no server-side search endpoint or pagination.

**How does correction work?**
The UI first revokes the old certificate, then prompts for replacement details and creates a new linked record. Since those are separate calls, replacement failure leaves the original revoked.

**Why is there no Redux/router/query library?**
The current UI has a small number of views and little shared state, so local React state and direct fetch calls keep the demo small. If the product grew, route handling, API state, and component responsibilities would become good candidates for dedicated libraries/modules.

**What would you improve?**
Mention loading and error feedback, form/dialog accessibility, component separation, frontend tests, safe session strategy, pagination, and atomic backend correction workflow. Tie improvements to the scale and deployment target rather than adding libraries without a need.

### Counterquestions to prepare for

- Does the frontend determine if a certificate is valid?
- What data is inside the QR code?
- What happens when the backend token expires?
- What happens if loading audit history fails?
- Why does the “Email” field accept a username?
- What is the risk of storing a bearer token in localStorage?
- Why can the replacement workflow leave a revoked original without a replacement?
- How would the UI behave with thousands of rows?
- How does the UI handle a timezone boundary when creating a replacement?
- What accessibility improvements would you make to the prompt-based actions?
- Why use a QR library locally rather than a third-party API?

## 13. Suggested self-study path

1. Learn React function components, props, `useState`, and `useEffect`.
2. Trace one form submission: browser event → `FormData` → `fetch` → JSON response → state update → rerender.
3. Learn browser storage, URL paths, origins, History API, clipboard, and CORS.
4. Study bearer tokens and frontend session risks, especially localStorage and XSS.
5. Learn CSS grid/flexbox and media queries used for responsive layouts.
6. Explore QR encoding and the difference between encoding a URL and proving data authenticity.
7. Read the backend report alongside this one to understand which rules belong in the UI and which must be enforced server-side.
8. Add a small component test or browser flow test only after you can explain the current behavior.

For each topic, practice saying what this app does today, what the tradeoff is, and how you would change it for a larger or production system.

## 14. Quick glossary

- **SPA:** Single-page application; client-side code changes the visible view without a full page navigation for every interaction.
- **Vite:** Frontend development server and build tool.
- **State:** Data React uses to decide what to render; updating state schedules a rerender.
- **Effect:** React hook for synchronizing a component with external systems such as a URL or network request.
- **Origin:** Combination of scheme, hostname, and port; browser CORS checks are based on origins.
- **Bearer token:** Credential whose possession grants access to protected API routes.
- **Local storage:** Browser key-value storage that persists across reloads for an origin and is readable by page JavaScript.
- **Data URL:** Text representation of data, used here to render an in-memory generated QR image.
- **Responsive design:** Layout adapting to viewport sizes through CSS rules such as media queries.
- **Client-side filtering:** Filtering the already-loaded data in the browser rather than asking the server for each query.

## 15. Reading order

1. `frontend/index.html` — app mount point.
2. `frontend/package.json` — toolchain and dependencies.
3. `frontend/src/main.jsx` — imports, API URL, QR helper, app state, handlers, and rendered views.
4. `frontend/src/style.css` — visual and responsive layout.
5. `README.md` — run instructions and relationship between frontend and backend.
6. `docs/BACKEND_PROJECT_REPORT.md` — server-side behavior paired with each UI flow.
