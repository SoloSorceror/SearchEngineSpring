# 02 — Core Search & Autocomplete Algorithms (From Scratch)

---

## 1. Text Analysis Pipeline (`com.searchengine.analysis`)

**Golden Rule of Search Engines:** *Index time and query time MUST pass through the exact same analyzer.* Otherwise, a document indexed with `"run"` would never match a query for `"Running"`.

```text
Input:  "The Quick, Running Foxes in Java-25!"
  1. RegexTokenizer      -> ["The", "Quick", "Running", "Foxes", "in", "Java", "25"]
  2. LowercaseFilter     -> ["the", "quick", "running", "foxes", "in", "java", "25"]
  3. StopWordFilter      -> ["quick", "running", "foxes", "java", "25"]
  4. SimpleStemmerFilter -> ["quick", "run", "fox", "java", "25"]
```

### How `SimpleStemmerFilter` Avoids Mangling Technical Words
Instead of blindly chopping suffixes, `SimpleStemmerFilter` enforces strict length, vowel, and double-consonant guards:
1. **Short / Numeric Guard:** Tokens of length `< 4` or all-digits (`"25"`, `"api"`, `"is"`) pass untouched.
2. **Rule 1 (`-ies` -> `-y`, `len > 4`):** `"queries"` -> `"query"`.
3. **Rule 2 (`-ing`, `len > 5`):** Extracts `candidate = token[0..len-3]`. Only stems if `candidate.length() >= 3` AND `containsVowel(candidate)`.
   - `"spring"` -> candidate `"spr"` has **no vowel** -> stays **`"spring"`**!
   - `"string"` -> candidate `"str"` has **no vowel** -> stays **`"string"`**!
   - `"running"` -> candidate `"runn"` has `'u'`, doubled `'n'` in `{b,d,g,l,m,n,p,r,t}` -> **`"run"`**!
   - `"indexing"` -> candidate `"index"` -> **`"index"`**!
4. **Rule 3 (`-ed`, `len > 4` and `!endsWith("eed")`):** Extracts `candidate`, checks `len >= 3 && containsVowel`, deduplicates trailing doubled consonant.
   - `"speed"` -> ends with `"eed"` -> stays **`"speed"`**!
   - `"mapped"` -> `"mapp"` -> **`"map"`**!
5. **Rule 4 (Sibilant `-es`):** Suffixes `{"ches", "shes", "xes", "zes", "sses"}` strip `"es"` (`"searches"` -> `"search"`, `"classes"` -> `"class"`).
6. **Rule 5 (Regular plural `-s`):** Strips trailing `"s"` only if NOT ending in `"ss"`, `"us"`, or `"is"` (`"databases"` -> `"database"`, while `"redis"`, `"class"`, and `"bus"` stay untouched!).

---

## 2. Field-Weighted Inverted Index (`com.searchengine.index`)

Instead of scanning every document linearly ($O(N)$ per query), we maintain **two independent `FieldIndex` structures** (`TITLE` and `BODY`) inside `InMemoryInvertedIndex`:

```text
TITLE FieldIndex:
  postings: {
    "java":        { doc 1 -> tf=1, doc 3 -> tf=1 }
    "concurrenc":  { doc 1 -> tf=1 }
  }
  docLengths:      { doc 1 -> 2, doc 2 -> 2, doc 3 -> 2 }
  totalTokenCount: 6  ==>  avgdl(TITLE) = 6 / 3 = 2.0  (O(1)!)

BODY FieldIndex:
  postings: { ... }
  docLengths:      { doc 1 -> 12, ... }
  totalTokenCount: ... ==> avgdl(BODY) in O(1)
```

### Why Separate `TITLE` and `BODY` Indexes?
A keyword appearing in a short 3-word `TITLE` is a far stronger relevance signal than appearing once inside a 500-word `BODY`. Keeping separate `FieldIndex` stats (`tf`, `df`, `docLen`, `avgdl`) allows BM25 to normalize title lengths against title lengths and body lengths against body lengths, then combine them with field boosts (`2.5 * title + 1.0 * body`).

---

## 3. Okapi BM25 Ranking Formula & Worked Example (`Bm25Scorer`)

Given deduplicated analyzed query terms $Q = \{t_1, \dots, t_k\}$ and document $D$:

$$\text{Score}(D, Q) = w_{\text{title}} \cdot \text{BM25}_{\text{title}}(D, Q) + w_{\text{body}} \cdot \text{BM25}_{\text{body}}(D, Q)$$

where defaults are $k_1 = 1.5$, $b = 0.75$, $w_{\text{title}} = 2.5$, $w_{\text{body}} = 1.0$, and for each field:

$$\text{BM25}_{\text{field}}(D, Q) = \sum_{t \in Q} \text{IDF}(t) \cdot \frac{tf(t, D) \cdot (k_1 + 1)}{tf(t, D) + k_1 \cdot \left(1 - b + b \cdot \frac{|D|_{\text{field}}}{\text{avgdl}_{\text{field}}}\right)}$$

$$\text{IDF}(t) = \ln\left(\frac{N - df(t) + 0.5}{df(t) + 0.5} + 1\right)$$

### Why Each Term in BM25 Exists
1. **IDF (`Inverse Document Frequency`):** Rare words (small $df(t)$) get much higher weight than ubiquitous words. The `+ 1` inside $\ln(\dots + 1)$ (the Lucene BM25 variant) guarantees IDF stays **strictly positive** even if $N = 1$ and $df = 1$.
2. **TF Saturation ($k_1 = 1.5$):** Unlike raw TF-IDF where repeating `"java"` 100 times gives 100x the score, $\frac{tf \cdot (k_1 + 1)}{tf + k_1 \cdot \dots}$ plateaus asymptotically at $(k_1 + 1) = 2.5$ — preventing keyword-spamming!
3. **Length Normalization ($b = 0.75$):** If document $D$ is longer than $\text{avgdl}$, the denominator increases, slightly penalizing bloated documents relative to concise, focused ones.

### Worked Numerical Example
Suppose $N = 3$ documents, query = `"redis"`, and in `BODY` ($\text{avgdl} = 4.0$):
- Term `"redis"` appears in only **1 doc** (Doc #2: $tf = 1$, $|D|_{\text{body}} = 4$), and does NOT appear in any title.
1. $\text{IDF}(\text{"redis"}) = \ln\left(\frac{3 - 1 + 0.5}{1 + 0.5} + 1\right) = \ln(1.6667 + 1) = \ln(2.6667) \approx 0.9808$
2. Length norm $= 1 - 0.75 + 0.75 \cdot \frac{4}{4.0} = 1.0$
3. TF component $= \frac{1 \cdot (1.5 + 1)}{1 + 1.5 \cdot 1.0} = \frac{2.5}{2.5} = 1.0$
4. $\text{Score}(\text{Doc 2}) = 2.5 \cdot (0) + 1.0 \cdot (0.9808 \cdot 1.0) = \mathbf{0.9808}$.

---

## 4. Hybrid Trie Autocomplete (`TrieAutocompleteEngine`)

### Why Autocomplete Does NOT Use Stemming
If a user types `"cach"` or `"index"`, they want real completions like **`"caching"`** and **`"indexing"`**, not stems like `"cach"`. So `TrieAutocompleteEngine` normalizes text to lowercase alphanumeric words (`length >= 2`, skipping `StopWordFilter.DEFAULT_STOP_WORDS`) **without stemming**.

### Hybrid Weighting & Tree Structure
When a document is indexed:
- Full normalized `title` phrase -> **+5** weight (e.g., `"java concurrency deep dive"`)
- Each non-stop-word token in `title` -> **+3** weight (`"java"`, `"concurrency"`, `"deep"`, `"dive"`)
- Each non-stop-word token in `information` -> **+1** weight

If a word appears across multiple documents, weights **accumulate** on its terminal `TrieNode` (`frequency += weight`).

```text
(root)
 └── 'j' ── 'a' ── 'v' ── 'a' [end=true, term="java", freq=6]
                            ├── ' ' ── 'c' ... "java concurrency" [freq=5]
                            └── 's' ── 'c' ... "javascript" [freq=1]
```

### Bounded Min-Heap Top-K Retrieval (`findTopK`)
1. Walk `root` character by character along the normalized prefix in **$O(L)$** time ($L$ = prefix length). If any character is missing, return `List.of()`.
2. Run DFS over that prefix node's subtree (capped at `MAX_DFS_NODES = 10_000` so huge dictionaries never stall on a 1-letter query).
3. Maintain a **Min-Heap (`PriorityQueue`) of size `limit`**:
   ```java
   MIN_HEAP_ORDER = Comparator
       .comparingLong(SuggestionEntry::frequency)
       .thenComparing(SuggestionEntry::term, Comparator.reverseOrder());
   ```
   Why `Comparator.reverseOrder()` on `term` inside the min-heap?
   Because the **top of the min-heap is the entry we EVICT** when `heap.size() > limit`! On a frequency tie, `"zeta"` should be evicted before `"alpha"`, so `"zeta"` must compare as *smaller* (worse) in the min-heap.
4. Once DFS finishes, sort the `<= limit` survivors with `MIN_HEAP_ORDER.reversed()` -> **`frequency DESC, term ASC`**!

### Smart Multi-Word Fallback
If the user types `"spring boot con"`:
1. `findTopK("spring boot con", limit)` checks if any full document title starts with `"spring boot con"`.
2. If empty, it splits at the last space: `head = "spring boot "`, `lastToken = "con"`.
3. It runs `findTopK("con", limit)` -> `["concurrency"]`, and maps each to `head + match` -> **`["spring boot concurrency"]`**!
