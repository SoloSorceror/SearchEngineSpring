import { useEffect } from 'react';

export default function DocumentModal({ doc, loading, error, onClose }) {
  const isOpen = Boolean(doc || loading || error);

  useEffect(() => {
    if (!isOpen) return undefined;
    function handleKeyDown(event) {
      if (event.key === 'Escape') {
        onClose();
      }
    }
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen) {
    return null;
  }

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="doc-viewer-title"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="modal-card modal-card-wide">
        <div className="modal-header">
          <h2 id="doc-viewer-title" className="modal-title">
            {loading ? 'Loading document...' : doc?.title || 'Document'}
          </h2>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Close
          </button>
        </div>

        {error && (
          <div className="state-card state-card-error" role="alert">
            {error}
          </div>
        )}

        {loading && !error && <div className="state-card">Fetching full document from PostgreSQL...</div>}

        {!loading && !error && doc && (
          <>
            <div className="doc-modal-meta">
              <span className="doc-id-pill">Doc #{doc.id}</span>
              {doc.createdAt && (
                <span className="doc-meta-date">
                  Indexed: {new Date(doc.createdAt).toLocaleString()}
                </span>
              )}
            </div>
            <div className="doc-modal-body">{doc.information}</div>
          </>
        )}
      </div>
    </div>
  );
}
