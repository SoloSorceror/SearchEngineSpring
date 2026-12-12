const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '';

export class ApiError extends Error {
  constructor(message, status, fieldErrors = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function requestJson(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, options);
  const contentType = response.headers.get('content-type') || '';
  const data = contentType.includes('application/json') ? await response.json() : null;

  if (!response.ok) {
    throw new ApiError(
      data?.message || `Request failed with status ${response.status}`,
      response.status,
      data?.fieldErrors || {}
    );
  }
  return data;
}

export function searchDocuments(query, limit = 10) {
  const params = new URLSearchParams({ q: query, limit: String(limit) });
  return requestJson(`/api/search?${params.toString()}`);
}

export function fetchAutocomplete(prefix, limit = 5, signal) {
  const params = new URLSearchParams({ prefix, limit: String(limit) });
  return requestJson(`/api/autocomplete?${params.toString()}`, { signal });
}

export function uploadDocument({ title, information }) {
  return requestJson('/api/docs', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ title, information }),
  });
}

export function fetchDocumentById(id) {
  return requestJson(`/api/docs/${id}`);
}

export function fetchHealth() {
  return requestJson('/api/health');
}
