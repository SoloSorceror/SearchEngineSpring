import { useEffect, useState } from 'react';
import { ApiError, uploadDocument } from '../api/searchClient';

export default function UploadDocModal({ isOpen, onClose, onUploaded }) {
  const [title, setTitle] = useState('');
  const [information, setInformation] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    if (!isOpen) return undefined;
    function handleKeyDown(event) {
      if (event.key === 'Escape' && !submitting) {
        onClose();
      }
    }
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, submitting, onClose]);

  if (!isOpen) {
    return null;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setSubmitting(true);
    setErrorMessage('');
    setFieldErrors({});

    try {
      const created = await uploadDocument({ title, information });
      setTitle('');
      setInformation('');
      onUploaded(created);
      onClose();
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMessage(err.message);
        setFieldErrors(err.fieldErrors || {});
      } else {
        setErrorMessage(err.message || 'Failed to upload document');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="upload-modal-title"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !submitting) onClose();
      }}
    >
      <div className="modal-card">
        <div className="modal-header">
          <h2 id="upload-modal-title" className="modal-title">
            Upload Document
          </h2>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={onClose}
            disabled={submitting}
          >
            Close
          </button>
        </div>

        <form onSubmit={handleSubmit}>
          {errorMessage && (
            <div className="state-card state-card-error" style={{ padding: '0.65rem 0.9rem', marginBottom: '0.9rem', textAlign: 'left' }}>
              {errorMessage}
            </div>
          )}

          <div className="form-field">
            <label htmlFor="doc-title" className="form-label">
              Title
            </label>
            <input
              id="doc-title"
              type="text"
              className="form-control"
              maxLength={255}
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g., Java Concurrency Deep Dive"
              required
            />
            {fieldErrors.title && <p className="field-error">{fieldErrors.title}</p>}
          </div>

          <div className="form-field">
            <label htmlFor="doc-info" className="form-label">
              Information
            </label>
            <textarea
              id="doc-info"
              className="form-control"
              rows={5}
              value={information}
              onChange={(e) => setInformation(e.target.value)}
              placeholder="Enter document body text to index for BM25 search and Trie autocomplete..."
              required
            />
            {fieldErrors.information && <p className="field-error">{fieldErrors.information}</p>}
          </div>

          <div className="modal-actions">
            <button type="button" className="btn btn-secondary" onClick={onClose} disabled={submitting}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Uploading...' : 'Save & Index'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
