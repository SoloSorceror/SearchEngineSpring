function escapeRegex(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function renderHighlightedSnippet(snippet, query) {
  if (!snippet) return null;
  const rawWords = (query || '').toLowerCase().match(/[a-z0-9]{2,}/g);
  if (!rawWords || rawWords.length === 0) {
    return snippet;
  }

  const uniqueWords = [...new Set(rawWords)].map(escapeRegex);
  const pattern = new RegExp(`(${uniqueWords.join('|')})`, 'gi');
  const parts = snippet.split(pattern);

  return parts.map((part, index) =>
    index % 2 === 1 ? <mark key={index}>{part}</mark> : <span key={index}>{part}</span>
  );
}

export default function SearchResults({ executedQuery, totalHits, results, loading, error, onSelectDoc }) {
  if (error) {
    return (
      <div className="state-card state-card-error" role="alert">
        <strong>Search Error:</strong> {error}
      </div>
    );
  }

  if (loading) {
    return <div className="state-card">Searching index with BM25...</div>;
  }

  if (!executedQuery) {
    return (
      <div className="state-card">
        Type a query above to test <strong>Trie autocomplete</strong> and <strong>BM25 ranking</strong>, or upload a new document to index it live.
      </div>
    );
  }

  if (results.length === 0) {
    return (
      <div className="state-card">
        No matching documents found for <strong>"{executedQuery}"</strong>. Try another keyword or upload a document.
      </div>
    );
  }

  return (
    <section aria-label="Search results">
      <p className="results-summary">
        Found <strong>{totalHits}</strong> {totalHits === 1 ? 'result' : 'results'} for{' '}
        <strong>"{executedQuery}"</strong>
      </p>

      <div className="results-list">
        {results.map((item) => (
          <article
            key={item.id}
            className="result-card result-card-clickable"
            role="button"
            tabIndex={0}
            onClick={() => onSelectDoc && onSelectDoc(item.id)}
            onKeyDown={(e) => {
              if ((e.key === 'Enter' || e.key === ' ') && onSelectDoc) {
                e.preventDefault();
                onSelectDoc(item.id);
              }
            }}
          >
            <div className="result-header">
              <h2 className="result-title">{item.title}</h2>
              <div className="result-badges">
                <span className="doc-id-pill">Doc #{item.id}</span>
                <span className="score-pill">BM25: {item.score.toFixed(4)}</span>
              </div>
            </div>
            <p className="result-snippet">{renderHighlightedSnippet(item.snippet, executedQuery)}</p>
            <span className="result-open-hint">Click to read full document →</span>
          </article>
        ))}
      </div>
    </section>
  );
}
