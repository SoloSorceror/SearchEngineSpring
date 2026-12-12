import { useCallback, useEffect, useState } from 'react';
import { fetchDocumentById, fetchHealth, searchDocuments } from './api/searchClient';
import DocumentModal from './components/DocumentModal';
import SearchBar from './components/SearchBar';
import SearchResults from './components/SearchResults';
import TelemetryBar from './components/TelemetryBar';
import UploadDocModal from './components/UploadDocModal';

export default function App() {
  const [query, setQuery] = useState('');
  const [executedQuery, setExecutedQuery] = useState('');
  const [totalHits, setTotalHits] = useState(0);
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [health, setHealth] = useState(null);
  const [lastMeta, setLastMeta] = useState(null);
  const [isUploadOpen, setIsUploadOpen] = useState(false);
  const [notice, setNotice] = useState('');

  const [selectedDoc, setSelectedDoc] = useState(null);
  const [docLoading, setDocLoading] = useState(false);
  const [docError, setDocError] = useState('');

  const refreshHealth = useCallback(async () => {
    try {
      const data = await fetchHealth();
      setHealth(data);
    } catch {
      setHealth({ status: 'OFFLINE', documentCount: 0, indexedDocumentCount: 0, indexVersion: 0 });
    }
  }, []);

  useEffect(() => {
    refreshHealth();
  }, [refreshHealth]);

  const handleTelemetry = useCallback((meta) => {
    if (meta) {
      setLastMeta(meta);
    }
  }, []);

  const handleSearch = useCallback(async (searchTerm) => {
    setLoading(true);
    setError('');
    setExecutedQuery(searchTerm);

    try {
      const data = await searchDocuments(searchTerm, 10);
      setTotalHits(data.totalHits ?? 0);
      setResults(data.results || []);
      if (data.meta) {
        setLastMeta(data.meta);
      }
    } catch (err) {
      setError(err.message || 'Search request failed');
      setResults([]);
      setTotalHits(0);
    } finally {
      setLoading(false);
    }
  }, []);

  const handleSelectDoc = useCallback(async (docId) => {
    setDocLoading(true);
    setDocError('');
    setSelectedDoc(null);
    try {
      const data = await fetchDocumentById(docId);
      setSelectedDoc(data);
      if (data?.meta) {
        setLastMeta(data.meta);
      }
    } catch (err) {
      setDocError(err.message || 'Failed to load document');
    } finally {
      setDocLoading(false);
    }
  }, []);

  const handleCloseDocModal = useCallback(() => {
    setSelectedDoc(null);
    setDocError('');
    setDocLoading(false);
  }, []);

  const handleDocumentUploaded = useCallback(
    (createdDoc) => {
      if (createdDoc?.meta) {
        setLastMeta(createdDoc.meta);
      }
      setNotice(`Uploaded Doc #${createdDoc.id}: "${createdDoc.title}"`);
      refreshHealth();
      if (executedQuery) {
        handleSearch(executedQuery);
      }
    },
    [executedQuery, handleSearch, refreshHealth]
  );

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <div>
            <h1 className="brand-title">Distributed Search Engine</h1>
            <p className="brand-subtitle">BM25 Ranking · Hybrid Trie Autocomplete · Two-Tier Caching</p>
          </div>
          <button type="button" className="btn btn-primary" onClick={() => setIsUploadOpen(true)}>
            + Upload Document
          </button>
        </div>
      </header>

      <TelemetryBar health={health} lastMeta={lastMeta} />

      <main className="main-content">
        {notice && (
          <div className="notice-banner" role="status">
            <span>{notice}</span>
            <button
              type="button"
              className="notice-close"
              aria-label="Dismiss notification"
              onClick={() => setNotice('')}
            >
              ×
            </button>
          </div>
        )}

        <SearchBar
          query={query}
          onQueryChange={setQuery}
          onSearch={handleSearch}
          onTelemetry={handleTelemetry}
          loading={loading}
        />

        <SearchResults
          executedQuery={executedQuery}
          totalHits={totalHits}
          results={results}
          loading={loading}
          error={error}
          onSelectDoc={handleSelectDoc}
        />
      </main>

      <UploadDocModal
        isOpen={isUploadOpen}
        onClose={() => setIsUploadOpen(false)}
        onUploaded={handleDocumentUploaded}
      />

      <DocumentModal
        doc={selectedDoc}
        loading={docLoading}
        error={docError}
        onClose={handleCloseDocModal}
      />
    </div>
  );
}
