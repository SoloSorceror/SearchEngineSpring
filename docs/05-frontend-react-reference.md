# 05 — Frontend React + Vite Reference (`frontend/`)

The frontend is a clean, lightweight **React 19 + Vite 6** single-page application designed to run identically behind Vite's dev proxy (`:5173`) and behind Nginx (`:80`) with zero hardcoded backend hosts.

---

## 1. Tooling & Entry Files

### `frontend/package.json`
- Declares `"type": "module"`, scripts (`dev`, `build`, `preview`), runtime dependencies (`react`, `react-dom`), and dev dependencies (`@vitejs/plugin-react`, `vite`).

### `frontend/vite.config.js`
- Registers `@vitejs/plugin-react`, runs dev server on port `5173`, and configures `server.proxy['/api']` -> `http://localhost:8080` (`changeOrigin: true`).
- Because every fetch in `src/api/searchClient.js` uses relative `/api/...` paths, the exact same code works seamlessly behind Nginx in Docker (`http://localhost/api/...`).

### `frontend/index.html` & `frontend/src/main.jsx`
- `index.html` provides the `<div id="root"></div>` mount point and loads `/src/main.jsx`.
- `main.jsx` mounts `<App />` inside `<StrictMode>` and imports `index.css`.

### `frontend/src/index.css`
- Defines CSS custom properties (`--bg`, `--surface`, `--primary`, `--header-bg`), layout containers (`.topbar`, `.telemetry-bar`, `.search-form`, `.result-card`, `.modal-backdrop`), and color-coded status pills (`.badge-up`, `.badge-starting`, `.badge-offline`, `.badge-l1`, `.badge-l2`, `.badge-miss`, `.badge-none`).

---

## 2. API Client & Hooks

### `frontend/src/api/searchClient.js`
- `ApiError`: Custom `Error` subclass carrying HTTP `status` and backend `fieldErrors` map.
- `requestJson(path, options)`: Prepends `API_BASE` (`import.meta.env.VITE_API_BASE_URL ?? ''`), calls `fetch`, parses JSON when `content-type` includes `application/json`, and throws `ApiError` on `!response.ok`.
- `searchDocuments(query, limit = 10)` -> `GET /api/search?q=...&limit=...`.
- `fetchAutocomplete(prefix, limit = 5, signal)` -> `GET /api/autocomplete?prefix=...&limit=...` (accepts `AbortSignal`).
- `uploadDocument({ title, information })` -> `POST /api/docs`.
- `fetchHealth()` -> `GET /api/health`.

### `frontend/src/hooks/useDebounce.js`
- `useDebounce(value, delayMs = 200)`: Delays propagating rapid keystrokes for `200 ms`; clears pending timeout via `useEffect` cleanup so only the final pause triggers an API request.

---

## 3. React Components

### `frontend/src/App.jsx`
Top-level state orchestrator:
- **State:** `query`, `executedQuery`, `totalHits`, `results`, `loading`, `error`, `health`, `lastMeta`, `isUploadOpen`, `notice`.
- `refreshHealth()`: Calls `fetchHealth()` on mount and after uploads; falls back to `OFFLINE` state if unreachable.
- `handleTelemetry(meta)`: Updates `lastMeta` from autocomplete, search, and upload responses.
- `handleSearch(searchTerm)`: Calls `searchDocuments(searchTerm, 10)`, updates results/totalHits/telemetry, handles errors cleanly.
- `handleDocumentUploaded(createdDoc)`: Updates telemetry, shows confirmation notice banner (`Uploaded Doc #...`), refreshes health counts, and re-runs the active search query if one is displayed.

### `frontend/src/components/TelemetryBar.jsx`
- Helper `getStatusBadgeClass(status)` & `getCacheBadgeClass(cacheStatus)` map status strings to CSS pill classes.
- Displays live backend metadata: `Node` (`UP`/`STARTING`/`OFFLINE`), `Served By` (`engine-1` / `engine-2`), `Cache` (`L1_HIT` / `L2_HIT` / `MISS` / `NONE`), `Latency` (ms), `Docs Indexed` (`indexedDocumentCount / documentCount`), and `Index Version` (`v{n}`).

### `frontend/src/components/SearchBar.jsx`
- Uses `useDebounce(query, 200)` + `AbortController`:
  - Cancels any still-running `/api/autocomplete` request if the user types again or unmounts, silently ignoring `AbortError`.
  - Uses `skipNextAutocompleteRef` so clicking/selecting a suggestion fills the box and triggers search without immediately re-opening the dropdown.
- `handleOutsideClick` listener closes the dropdown on outside clicks.
- `submitQuery(value)`, `handleSelectSuggestion(suggestion)`, `handleFormSubmit(event)`, and `handleKeyDown(event)` provide full mouse + keyboard (`ArrowDown`, `ArrowUp`, `Enter`, `Escape`) navigation.

### `frontend/src/components/SearchResults.jsx`
- `escapeRegex(value)`: Escapes regex metacharacters in query words.
- `renderHighlightedSnippet(snippet, query)`: Splits snippet on a single capturing-group regex `new RegExp('(' + uniqueWords.join('|') + ')', 'gi')` so odd-indexed segments render as `<mark>` and even-indexed segments render as `<span>` — **zero `dangerouslySetInnerHTML`** (XSS-safe!).
- Renders loading, error, initial onboarding, empty-result, and ranked result cards (`title`, `Doc #id`, `BM25: score`, highlighted snippet).

### `frontend/src/components/UploadDocModal.jsx`
- Accessible modal (`role="dialog"`, `aria-modal="true"`) supporting backdrop click and `Escape` key dismissal (blocked while `submitting` is true).
- `handleSubmit(event)`: Calls `uploadDocument({ title, information })`; catches `ApiError` to display top-level message and per-field `fieldErrors.title` / `fieldErrors.information`; resets fields and invokes `onUploaded(created)` on `201 Created`.
