import { useEffect, useRef, useState } from 'react';
import { fetchAutocomplete } from '../api/searchClient';
import { useDebounce } from '../hooks/useDebounce';

export default function SearchBar({ query, onQueryChange, onSearch, onTelemetry, loading }) {
  const [suggestions, setSuggestions] = useState([]);
  const [isOpen, setIsOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);

  const containerRef = useRef(null);
  const skipNextAutocompleteRef = useRef(false);
  const debouncedQuery = useDebounce(query, 200);

  useEffect(() => {
    const trimmed = debouncedQuery.trim();
    if (skipNextAutocompleteRef.current) {
      skipNextAutocompleteRef.current = false;
      return undefined;
    }

    if (!trimmed) {
      setSuggestions([]);
      setIsOpen(false);
      setActiveIndex(-1);
      return undefined;
    }

    const controller = new AbortController();

    fetchAutocomplete(trimmed, 5, controller.signal)
      .then((data) => {
        const nextSuggestions = data?.suggestions || [];
        setSuggestions(nextSuggestions);
        setIsOpen(nextSuggestions.length > 0);
        setActiveIndex(-1);
        if (data?.meta && onTelemetry) {
          onTelemetry(data.meta);
        }
      })
      .catch((err) => {
        if (err.name !== 'AbortError') {
          setSuggestions([]);
          setIsOpen(false);
        }
      });

    return () => controller.abort();
  }, [debouncedQuery, onTelemetry]);

  useEffect(() => {
    function handleOutsideClick(event) {
      if (containerRef.current && !containerRef.current.contains(event.target)) {
        setIsOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  function submitQuery(value) {
    const trimmed = value.trim();
    if (!trimmed) return;
    setIsOpen(false);
    setActiveIndex(-1);
    onSearch(trimmed);
  }

  function handleSelectSuggestion(suggestion) {
    skipNextAutocompleteRef.current = true;
    onQueryChange(suggestion);
    submitQuery(suggestion);
  }

  function handleFormSubmit(event) {
    event.preventDefault();
    if (isOpen && activeIndex >= 0 && suggestions[activeIndex]) {
      handleSelectSuggestion(suggestions[activeIndex]);
      return;
    }
    submitQuery(query);
  }

  function handleKeyDown(event) {
    if (!isOpen || suggestions.length === 0) {
      return;
    }
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setActiveIndex((prev) => (prev + 1) % suggestions.length);
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      setActiveIndex((prev) => (prev <= 0 ? suggestions.length - 1 : prev - 1));
    } else if (event.key === 'Escape') {
      setIsOpen(false);
      setActiveIndex(-1);
    }
  }

  return (
    <div className="search-container" ref={containerRef}>
      <form className="search-form" onSubmit={handleFormSubmit} role="search">
        <input
          type="text"
          className="search-input"
          value={query}
          onChange={(e) => onQueryChange(e.target.value)}
          onFocus={() => suggestions.length > 0 && setIsOpen(true)}
          onKeyDown={handleKeyDown}
          placeholder="Search documents (e.g., java concurrency, redis caching)..."
          aria-label="Search query"
          aria-autocomplete="list"
          aria-expanded={isOpen}
        />
        <button type="submit" className="btn btn-primary" disabled={loading || !query.trim()}>
          {loading ? 'Searching...' : 'Search'}
        </button>
      </form>

      {isOpen && suggestions.length > 0 && (
        <ul className="autocomplete-list" role="listbox" aria-label="Autocomplete suggestions">
          {suggestions.map((item, idx) => (
            <li
              key={item}
              role="option"
              aria-selected={idx === activeIndex}
              className={`autocomplete-item ${idx === activeIndex ? 'active' : ''}`}
              onMouseDown={() => handleSelectSuggestion(item)}
            >
              <span>{item}</span>
              <span className="autocomplete-hint">Trie suggestion</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
