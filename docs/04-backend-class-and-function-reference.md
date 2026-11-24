# 04 — Complete Backend Class & Function Reference (All 64 Java Files)

Every single class, interface, record, enum, and method in `backend/src/main` is documented below — organized by package, detailing **what data it receives, what it does internally, and what it returns or mutates**.

---

## 1. Root & Configuration (`com.searchengine` & `com.searchengine.config`)

### `SearchEngineApplication`
- **Role:** Spring Boot entry point (`@SpringBootApplication`, `@EnableConfigurationProperties({InstanceProperties.class, CacheProperties.class})`).
- `main(String[] args)`: Calls `SpringApplication.run(...)` to boot embedded Tomcat, Spring Data JPA, Redis auto-config, and application beans.

### `InstanceProperties` (`record InstanceProperties(String instanceId)`)
- **Role:** Binds `app.instance-id`.
- **Compact Constructor:** If `instanceId` is `null` or blank, defaults to `"engine-local"`.

### `CacheProperties` (`record CacheProperties(int l1MaxSize, long l1TtlSeconds, boolean l2Enabled, long l2TtlSeconds)`)
- **Role:** Binds `app.cache.*`.
- **Compact Constructor:** Defaults `l1MaxSize <= 0` -> `256`, `l1TtlSeconds <= 0` -> `60L`, `l2TtlSeconds <= 0` -> `300L`.

### `CorsConfig` (implements `WebMvcConfigurer`)
- `CorsConfig(String[] allowedOrigins)`: Injects `${app.cors.allowed-origins}` (defaults to `5173`, `3000`, `localhost`).
- `addCorsMappings(CorsRegistry registry)`: Allows `GET`, `POST`, `OPTIONS` and all headers on `/api/**` with `maxAge(3600)`.

### `SearchEngineConfig` (`@Configuration`)
Composition root wiring pure-Java core objects and pluggable adapters:
- `textAnalyzer()` -> `StandardTextAnalyzer.defaultAnalyzer()`.
- `inMemoryInvertedIndex(TextAnalyzer)` -> single `InMemoryInvertedIndex` bean (serves as both `SearchIndexReader` and `SearchIndexWriter`).
- `autocompleteEngine()` -> `new TrieAutocompleteEngine()`.
- `scoringStrategy()` -> `new Bm25Scorer()`.
- `snippetGenerator()` -> `new SnippetGenerator()`.
- `searchCacheManager(CacheProperties, ObjectProvider<StringRedisTemplate>, ObjectProvider<ObjectMapper>)` -> `TwoTierCacheManager<String, CachedSearchResult>` pairing `L1LruCache` with L2 via `createL2Cache(..., new TypeReference<CachedSearchResult>() {})`.
- `autocompleteCacheManager(...)` -> `TwoTierCacheManager<String, List<String>>` pairing `L1LruCache` with L2 via `createL2Cache(..., new TypeReference<List<String>>() {})`.
- `localIndexEventBus(...)` (`@ConditionalOnProperty(name="app.sync.provider", havingValue="local", matchIfMissing=true)`) -> `LocalIndexEventBus`.
- `batchOnlyEventBus()` (`@ConditionalOnProperty(name="app.sync.provider", havingValue="batch")`) -> `BatchOnlyEventBus`.
- `private createL2Cache(...)`: Returns `NoOpSearchCache` if `!l2Enabled` or `StringRedisTemplate` is absent; otherwise constructs `RedisL2Cache`.

---

## 2. Text Analysis Pipeline (`com.searchengine.analysis` — Pure Java)

### `TextTokenizer` (interface)
- `tokenize(String text)`: Splits raw input into raw token strings.

### `RegexTokenizer` (implements `TextTokenizer`)
- `tokenize(String text)`: Returns `List.of()` on null/blank; otherwise runs `Pattern("[a-zA-Z0-9]+")` matcher collecting contiguous alphanumeric sequences.

### `TokenFilter` (`@FunctionalInterface`)
- `apply(List<String> tokens)`: Transforms one token list into the next stage's token list.

### `LowercaseFilter` (implements `TokenFilter`)
- `apply(List<String> tokens)`: Returns `List.of()` if null/empty; lowercases every token with `Locale.ROOT`.

### `StopWordFilter` (implements `TokenFilter`)
- `StopWordFilter()` / `StopWordFilter(Set<String> stopWords)`: Uses `DEFAULT_STOP_WORDS` (33 common English words) or custom immutable set.
- `apply(List<String> tokens)`: Filters out any token present in `stopWords`.

### `SimpleStemmerFilter` (implements `TokenFilter`)
- `apply(List<String> tokens)`: Maps each token through `stem(token)`.
- `private stem(String token)`: Skips tokens with `length < 4` or all-digits (`isNumeric`), then applies guarded English rules: `-ies -> -y` (`len > 4`), `-ing` (`len > 5` + `candidate.len >= 3` + `containsVowel`), `-ed` (`len > 4`, `!endsWith("eed")` + vowel check), sibilant `-es` (`ches/shes/xes/zes/sses`), and regular `-s` (preserving `-ss`, `-us`, `-is`).
- `private isNumeric(String)`, `containsVowel(String)`, `endsWithAny(String, List<String>)`, `deduplicateTrailingConsonant(String)`: Helper guards preventing words like `spring`, `string`, `redis`, `class`, `speed`, `bus` from being mangled while reducing `running -> run` and `mapped -> map`.

### `TextAnalyzer` (interface)
- `analyze(String text)`: Produces normalized index/query terms.

### `StandardTextAnalyzer` (implements `TextAnalyzer`)
- `StandardTextAnalyzer(TextTokenizer, List<TokenFilter>)`: Stores tokenizer and immutable copy of filter chain.
- `defaultAnalyzer()`: Static factory building `RegexTokenizer -> LowercaseFilter -> StopWordFilter -> SimpleStemmerFilter`.
- `analyze(String text)`: Tokenizes then runs each `TokenFilter` in sequence, short-circuiting if `tokens.isEmpty()`.

---

## 3. Inverted Index (`com.searchengine.index` — Pure Java)

### `SearchField` (enum)
- Values: `TITLE`, `BODY`.

### `FieldIndex` (package-private helper)
Tracks postings and lengths for one `SearchField`:
- `indexDocument(long docId, List<String> tokens)`: Records `docLengths.put(docId, tokens.size())`, adds to `totalTokenCount`, and increments `postings.get(token).get(docId)` term frequency.
- `getMatchingDocIds(String term)`: Returns immutable copy of doc IDs containing `term` (`Set.of()` if absent).
- `getTermFrequency(String term, long docId)`: Returns $tf(t, D)$ or `0`.
- `getDocumentFrequency(String term)`: Returns $df(t)$ (`termPostings.size()`) or `0`.
- `getDocumentLength(long docId)`: Returns token count or `0`.
- `getAverageDocumentLength()`: Returns `0.0` if empty, else `(double) totalTokenCount / docLengths.size()` in $O(1)$.
- `clear()`: Empties `postings`, `docLengths`, and resets `totalTokenCount = 0L`.

### `SearchIndexReader` (interface — ISP Read Contract)
- `withReadLock(Function<SearchIndexReader, T> action)`
- `findCandidateDocIds(List<String> queryTerms)`
- `getDocument(Long docId)`
- `getDocumentCount()`
- `getTermFrequency(SearchField, String, Long)`
- `getDocumentFrequency(SearchField, String)`
- `getDocumentLength(SearchField, Long)`
- `getAverageDocumentLength(SearchField)`

### `SearchIndexWriter` (interface — ISP Write Contract)
- `indexDocument(DocumentRecord)`
- `indexAll(List<DocumentRecord>)`
- `clear()`

### `InMemoryInvertedIndex` (implements `SearchIndexReader`, `SearchIndexWriter`)
- `withReadLock(action)`: Acquires `rwLock.readLock()`, executes `action.apply(this)` against a consistent snapshot, unlocks in `finally`.
- `indexDocument(document)`: Validates non-null doc & ID, acquires `rwLock.writeLock()`, delegates to `indexDocumentUnlocked`.
- `indexAll(docs)`: Acquires `rwLock.writeLock()` **once** for the entire batch, validates and calls `indexDocumentUnlocked` per document.
- `clear()`: Under `writeLock`, clears `documents`, `titleIndex`, `bodyIndex`.
- `findCandidateDocIds(queryTerms)`: Under `readLock`, returns union of doc IDs matching any non-blank term in `titleIndex` or `bodyIndex`.
- `getDocument`, `getDocumentCount`, `getTermFrequency`, `getDocumentFrequency`, `getDocumentLength`, `getAverageDocumentLength`: Null-safe lookups guarded by `rwLock.readLock()`.
- `private indexDocumentUnlocked(document)`: **Idempotent** (`if (documents.containsKey(id)) return;`), runs `textAnalyzer.analyze` on `title` and `information`, stores `DocumentRecord` and populates `titleIndex` & `bodyIndex`.
- `private fieldFor(SearchField)`: Switch mapping `TITLE -> titleIndex`, `BODY -> bodyIndex`.

---

## 4. Ranking (`com.searchengine.ranking` — Pure Java)

### `ScoringStrategy` (interface)
- `score(Long docId, List<String> queryTerms, SearchIndexReader reader)`

### `Bm25Scorer` (implements `ScoringStrategy`)
- `Bm25Scorer()` / `Bm25Scorer(k1, b, titleBoost, bodyBoost)`: Defaults `k1=1.5`, `b=0.75`, `titleBoost=2.5`, `bodyBoost=1.0`; validates `k1 >= 0`, `0 <= b <= 1`, boosts `>= 0`.
- `score(docId, queryTerms, reader)`: Guards empty corpus/nulls, deduplicates terms via `deduplicate`, returns `(titleBoost * titleScore) + (bodyBoost * bodyScore)`.
- `private scoreField(field, docId, terms, reader)`: Guards `totalDocs == 0 || avgDocLen <= 0.0`; sums Lucene BM25 `idf * tfComponent` over terms where `tf > 0 && df > 0`.
- `private deduplicate(List<String>)`: Returns `LinkedHashSet` of non-blank terms so repeated query words don't inflate scores.

---

## 5. Trie Autocomplete (`com.searchengine.autocomplete` — Pure Java)

### `AutocompleteEngine` (interface)
- `indexDocument`, `indexAll`, `suggest`, `clear`, `getIndexedTermCount`.

### `TrieNode` (package-private)
- `getChild(char)`, `getOrCreateChild(char)`, `getChildren()`, `isEndOfTerm()`, `getTerm()`, `getFrequency()`.
- `markTerm(String normalizedTerm, long weight)`: Marks `endOfTerm = true`, stores `term`, increments `frequency += weight`, returns `true` iff newly terminal.

### `TrieAutocompleteEngine` (implements `AutocompleteEngine`)
- `indexDocument(doc)` & `indexAll(docs)`: Acquire `rwLock.writeLock()` and call `indexDocumentUnlocked`.
- `suggest(prefix, limit)`: Normalizes prefix; under `rwLock.readLock()`, calls `findTopK(normalized, limit)`. If empty and multi-word, splits on last space (`head` + `lastToken`) and runs fallback `findTopK(lastToken, limit)` prepending `head`.
- `clear()`: Under `writeLock`, resets `root`, `indexedDocIds`, and `termCount`.
- `getIndexedTermCount()`: Under `readLock`, returns `termCount`.
- `private indexDocumentUnlocked(doc)`: Idempotent (`indexedDocIds.add(id)`); inserts full normalized title (`+5`), title words (`+3`), and body words (`+1`).
- `private insertWords(phrase, weight)`: Splits on spaces, inserts words with `length >= 2` not in `StopWordFilter.DEFAULT_STOP_WORDS`.
- `private insertTerm(term, weight)`: Walks/creates `TrieNode`s and increments `termCount` when `markTerm` returns `true`.
- `private findTopK(prefix, limit)`: Calls `traverseToNode`, runs `collectSuggestions` with bounded `PriorityQueue` (`MIN_HEAP_ORDER`: `frequency ASC, term DESC`), sorts survivors with `MIN_HEAP_ORDER.reversed()`.
- `private traverseToNode(prefix)`, `collectSuggestions(node, limit, minHeap, visitedNodes)` (stops at `MAX_DFS_NODES = 10_000`), `normalizePhrase(raw)`.

---

## 6. Caching (`com.searchengine.cache` & `com.searchengine.cache.redis`)

### `CacheStatus` (enum)
- Values: `L1_HIT`, `L2_HIT`, `MISS`, `NONE`.

### `CacheLookupResult<V>` (`record CacheLookupResult<V>(Optional<V> value, CacheStatus status)`)
- Static factories: `l1Hit(V)`, `l2Hit(V)`, `miss()`.

### `SearchCache<K, V>` (interface)
- `get(K)`, `put(K, V)`, `put(K, V, Duration)`, `invalidate(K)`, `clear()`, `size()`.

### `CacheKeyBuilder` (final utility)
- `searchKey(indexVersion, query, limit)` -> `"search:v{v}:{normalized}:{limit}"`.
- `autocompleteKey(indexVersion, prefix, limit)` -> `"auto:v{v}:{normalized}:{limit}"`.
- `private normalize(raw)`: Trims, lowercases (`Locale.ROOT`), collapses whitespace to single space.

### `L1LruCache<K, V>` (implements `SearchCache<K, V>`)
- `L1LruCache(maxCapacity, defaultTtl)` / `L1LruCache(maxCapacity, defaultTtl, nanoTimeSource)`: Validates capacity/TTL, initializes sentinel `head <-> tail` DLL and `HashMap`.
- `get(key)`: Under `ReentrantLock`, returns `Optional.empty()` if null/absent; unlinks & removes if `isExpired`; otherwise calls `moveToFront` and returns `Optional.of(node.value)`.
- `put(key, value)` & `put(key, value, ttl)`: Non-positive TTL delegates to `invalidate`; under `lock`, updates existing node (`moveToFront` + resets TTL) or inserts at front and calls `evictLeastRecentlyUsed()` if `map.size() > maxCapacity`.
- `invalidate(key)`, `clear()`, `size()`: Thread-safe `ReentrantLock` operations.
- `private isExpired`, `addToFront`, `unlink`, `moveToFront`, `evictLeastRecentlyUsed`: $O(1)$ DLL pointer helpers.

### `NoOpSearchCache<K, V>` (implements `SearchCache<K, V>`)
- Null Object returning `Optional.empty()` and `0`, ignoring writes/invalidations.

### `TwoTierCacheManager<K, V>`
- `get(key)`: Checks `l1Cache` -> `l1Hit`; else checks `l2Cache` -> promotes into `l1Cache` and returns `l2Hit`; else returns `miss()`.
- `put(key, value)`: Writes to `l2Cache` and `l1Cache`.
- `invalidateLocal()`: Clears `l1Cache` only.
- `clearAll()`: Clears `l1Cache` and `l2Cache`.

### `RedisL2Cache<V>` (`com.searchengine.cache.redis`, implements `SearchCache<String, V>`)
- `get(key)`: Reads JSON string from `StringRedisTemplate`, deserializes via Jackson 3 `ObjectMapper` + `TypeReference<V>`. Catches any exception, logs warning, returns `Optional.empty()` (fail-open).
- `put(key, value)` / `put(key, value, ttl)`: Serializes to JSON and calls `opsForValue().set(key, json, ttl)` fail-open.
- `invalidate(key)`: Calls `redisTemplate.delete(key)` fail-open.
- `clear()`: Safe non-blocking no-op (logs debug; never runs `KEYS *` or `FLUSHDB`).
- `size()`: Returns `-1`.

---

## 7. Domain & Persistence (`com.searchengine.domain` & `com.searchengine.persistence`)

### `DocumentRecord` (`record DocumentRecord(Long id, String title, String information, Instant createdAt)`)
- Pure immutable domain model passed across services, indexes, and sync buses.

### `DocumentEntity` (`@Entity @Table(name = "documents")`)
- Fields: `id` (`GenerationType.IDENTITY`), `title` (`length = 255`), `information` (`TEXT`), `createdAt` (`updatable = false`).
- `onCreate()` (`@PrePersist`): Sets `createdAt = Instant.now()` if null.
- `getId()`, `getTitle()`, `getInformation()`, `getCreatedAt()`: Accessors.
- `toDomain()`: Maps JPA entity to `DocumentRecord`.

### `DocumentRepository` (interface extends `JpaRepository<DocumentEntity, Long>`)
- Inherits `save`, `findById`, `findAll(Sort)`, `count`, `deleteAll`.

---

## 8. Application Services (`com.searchengine.service`)

### `DocumentNotFoundException` (extends `RuntimeException`)
- Constructor `DocumentNotFoundException(Long id)` -> `"Document not found with id: " + id`.

### `DocumentService` & `DefaultDocumentService` (`@Service`)
- `createDocument(title, information)` (`@Transactional`): Trims strings, saves `DocumentEntity`, returns `toDomain()`.
- `getDocumentById(id)` (`@Transactional(readOnly = true)`): Finds by ID or throws `DocumentNotFoundException`.
- `getAllDocuments()` (`@Transactional(readOnly = true)`): Returns all docs sorted by `id ASC`.
- `countDocuments()` (`@Transactional(readOnly = true)`): Delegates to `documentRepository.count()`.

### `DocumentIngestionService` (`@Service`)
- `ingestDocument(title, information)`: Calls `documentService.createDocument` (commits DB tx first), then calls `indexEventBus.publishDocumentAdded(saved)`, returns `saved`.

### `SnippetGenerator`
- `generate(String text, String rawQuery)`: Normalizes whitespace; if `<= 160` chars returns full text; otherwise centers a ~160-char window around `findFirstMatchIndex`, snaps cleanly to spaces, adds `"..."` ellipses.
- `private findFirstMatchIndex(text, rawQuery)`: Scans query words (`[a-zA-Z0-9]{2,}`) for earliest case-insensitive match.

### `SearchService`, `SearchExecutionResult`, `CachedSearchResult`, `DefaultSearchService` (`@Service`)
- `search(String query, int limit)`: Checks `searchCacheManager`; on `MISS`, analyzes query, runs `executeSearchSnapshot` inside `indexReader.withReadLock(...)`, writes to cache, returns `SearchExecutionResult`.
- `private executeSearchSnapshot(reader, rawQuery, queryTerms, limit)`: Fetches candidates, scores via `ScoringStrategy`, filters `> 0.0`, sorts `score DESC, docId ASC`, builds `SearchResultItem` list up to `limit` while preserving full `totalHits`.
- `private toResultItem(reader, entry, rawQuery)` & `roundScore(double)`: Formats snippet and rounds BM25 score to 4 decimals.

### `AutocompleteService`, `AutocompleteExecutionResult`, `DefaultAutocompleteService` (`@Service`)
- `suggest(String prefix, int limit)`: Checks `autocompleteCacheManager`; on `MISS`, calls `autocompleteEngine.suggest(prefix, limit)`, caches immutable copy, returns `AutocompleteExecutionResult`.

---

## 9. Synchronization & Startup (`com.searchengine.sync`)

### `IndexEventBus` (interface)
- `publishDocumentAdded(DocumentRecord document)`

### `LocalIndexEventBus` (implements `IndexEventBus`)
- `publishDocumentAdded(document)`: Indexes into `indexWriter` & `autocompleteEngine`, then calls `invalidateLocal()` on both `TwoTierCacheManager`s.

### `BatchOnlyEventBus` (implements `IndexEventBus`)
- `publishDocumentAdded(document)`: Logs queued status for next rolling restart without touching RAM.

### `StartupIndexLoader` (`@Component`)
- `onApplicationReady()` (`@EventListener(ApplicationReadyEvent.class)`): Calls `rebuildIndex()`.
- `rebuildIndex()`: Fetches all docs from DB, clears index/Trie/local L1 caches, re-indexes batches, sets `volatile boolean ready = true`, logs summary.
- `isReady()`: Returns readiness flag for `HealthController`.

---

## 10. REST API Layer (`com.searchengine.api.*`)

### Controllers (`com.searchengine.api.controller`)
- **`DocumentController`** (`/api/docs`):
  - `createDocument(@Valid CreateDocumentRequest)` -> `POST /api/docs` (`201 Created`).
  - `getAllDocuments()` -> `GET /api/docs` (`200 OK`).
  - `getDocumentById(@PathVariable Long id)` -> `GET /api/docs/{id}` (`200 OK` / `404`).
  - `private buildMeta(long startNanos)`: Builds `ResponseMeta` with `CACHE_NONE`.
- **`SearchController`** (`/api/search`, `@Validated`):
  - `search(@RequestParam @NotBlank String q, @RequestParam(defaultValue="10") @Min(1) @Max(50) int limit)` -> `GET /api/search`.
- **`AutocompleteController`** (`/api/autocomplete`, `@Validated`):
  - `autocomplete(@RequestParam @NotBlank String prefix, @RequestParam(defaultValue="5") @Min(1) @Max(20) int limit)` -> `GET /api/autocomplete`.
- **`HealthController`** (`/api/health`):
  - `health()`: Returns `200 UP` if `startupIndexLoader.isReady()`, else `503 STARTING`, including `servedBy`, `documentCount`, `indexedDocumentCount`, `indexVersion`.

### DTOs (`com.searchengine.api.dto`)
- `CreateDocumentRequest`, `ResponseMeta` (includes static `of(servedBy, cacheStatus, indexVersion, startNanos)`), `DocumentResponse` (includes static `from(doc, meta)`), `DocumentListResponse`, `SearchResultItem`, `SearchResponse`, `AutocompleteResponse`, `HealthResponse`, `ApiErrorResponse`.

### Exception Handling (`com.searchengine.api.exception.GlobalExceptionHandler`)
`@RestControllerAdvice` mapping exceptions cleanly via `private buildResponse(HttpStatus, message, fieldErrors)`:
- `handleValidation(MethodArgumentNotValidException)` -> `400` + `fieldErrors`
- `handleMethodValidation(HandlerMethodValidationException)` -> `400` + `fieldErrors`
- `handleConstraintViolation(ConstraintViolationException)` -> `400` + `fieldErrors`
- `handleTypeMismatch(MethodArgumentTypeMismatchException)` -> `400`
- `handleMissingParam(MissingServletRequestParameterException)` -> `400`
- `handleMalformedJson(HttpMessageNotReadableException)` -> `400`
- `handleNotFound(DocumentNotFoundException)` -> `404`
- `handleGeneric(Exception)` -> `500` (logs stack trace internally, returns safe generic message)

---

## 11. Build & Runtime Config (`backend/pom.xml` & `application.yml`)

- **`pom.xml`:** Targets `spring-boot-starter-parent:4.1.3` and `<java.version>25</java.version>`, pulling `webmvc`, `data-jpa`, `validation`, `data-redis`, `postgresql`, `springdoc-openapi-starter-webmvc-ui:3.2.1`, and `h2` + Spring Boot test starters.
- **`application.yml`:** Configures graceful shutdown (`20s` timeout), `open-in-view: false`, PostgreSQL & Redis env-var overrides, `app.instance-id`, `app.sync.provider`, `app.cache.*`, and `app.cors.allowed-origins`.
