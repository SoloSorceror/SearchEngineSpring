package com.searchengine.service;

import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.api.dto.SearchResultItem;
import com.searchengine.cache.CacheKeyBuilder;
import com.searchengine.cache.CacheLookupResult;
import com.searchengine.cache.CacheStatus;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.index.SearchIndexReader;
import com.searchengine.ranking.ScoringStrategy;
import com.searchengine.sync.IndexVersionTracker;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Executes full-text searches with two-tier (L1 + L2) caching and snapshot-consistent read locking.
 */
@Service
public class DefaultSearchService implements SearchService {

    private final TextAnalyzer textAnalyzer;
    private final SearchIndexReader indexReader;
    private final ScoringStrategy scoringStrategy;
    private final SnippetGenerator snippetGenerator;
    private final TwoTierCacheManager<String, CachedSearchResult> searchCacheManager;
    private final IndexVersionTracker indexVersionTracker;

    public DefaultSearchService(
            TextAnalyzer textAnalyzer,
            SearchIndexReader indexReader,
            ScoringStrategy scoringStrategy,
            SnippetGenerator snippetGenerator,
            @Qualifier("searchCacheManager") TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            IndexVersionTracker indexVersionTracker
    ) {
        this.textAnalyzer = textAnalyzer;
        this.indexReader = indexReader;
        this.scoringStrategy = scoringStrategy;
        this.snippetGenerator = snippetGenerator;
        this.searchCacheManager = searchCacheManager;
        this.indexVersionTracker = indexVersionTracker;
    }

    @Override
    public SearchExecutionResult search(String query, int limit) {
        long indexVersion = indexVersionTracker.currentVersion();
        if (query == null || query.isBlank() || limit <= 0) {
            return new SearchExecutionResult(0, List.of(), CacheStatus.NONE, indexVersion);
        }

        String cacheKey = CacheKeyBuilder.searchKey(indexVersion, query, limit);
        CacheLookupResult<CachedSearchResult> lookup = searchCacheManager.get(cacheKey);
        if (lookup.value().isPresent()) {
            CachedSearchResult hit = lookup.value().get();
            return new SearchExecutionResult(hit.totalHits(), hit.results(), lookup.status(), indexVersion);
        }

        List<String> queryTerms = textAnalyzer.analyze(query);
        if (queryTerms.isEmpty()) {
            return new SearchExecutionResult(0, List.of(), CacheStatus.MISS, indexVersion);
        }

        // Hold a single readLock snapshot across candidate lookup, BM25 scoring, and doc retrieval
        CachedSearchResult computed = indexReader.withReadLock(
                reader -> executeSearchSnapshot(reader, query, queryTerms, limit)
        );
        searchCacheManager.put(cacheKey, computed);
        return new SearchExecutionResult(computed.totalHits(), computed.results(), CacheStatus.MISS, indexVersion);
    }

    private CachedSearchResult executeSearchSnapshot(
            SearchIndexReader reader,
            String rawQuery,
            List<String> queryTerms,
            int limit
    ) {
        Set<Long> candidateIds = reader.findCandidateDocIds(queryTerms);
        if (candidateIds.isEmpty()) {
            return new CachedSearchResult(0, List.of());
        }

        List<ScoredDoc> ranked = candidateIds.stream()
                .map(docId -> new ScoredDoc(docId, scoringStrategy.score(docId, queryTerms, reader)))
                .filter(entry -> entry.score() > 0.0)
                .sorted(Comparator.comparingDouble(ScoredDoc::score).reversed()
                        .thenComparingLong(ScoredDoc::docId))
                .toList();

        int totalHits = ranked.size();
        List<SearchResultItem> items = ranked.stream()
                .limit(limit)
                .map(entry -> toResultItem(reader, entry, rawQuery))
                .flatMap(Optional::stream)
                .toList();

        return new CachedSearchResult(totalHits, items);
    }

    private Optional<SearchResultItem> toResultItem(SearchIndexReader reader, ScoredDoc entry, String rawQuery) {
        return reader.getDocument(entry.docId())
                .map(doc -> new SearchResultItem(
                        doc.id(),
                        doc.title(),
                        snippetGenerator.generate(doc.information(), rawQuery),
                        roundScore(entry.score())
                ));
    }

    private double roundScore(double score) {
        return Math.round(score * 10000.0) / 10000.0;
    }

    private record ScoredDoc(long docId, double score) {
    }
}
