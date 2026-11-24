package com.searchengine.service;

import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.api.dto.SearchResultItem;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexReader;
import com.searchengine.ranking.ScoringStrategy;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Executes full-text searches using the configured analyzer, inverted index, and scoring strategy.
 */
@Service
public class DefaultSearchService implements SearchService {

    private final TextAnalyzer textAnalyzer;
    private final SearchIndexReader indexReader;
    private final ScoringStrategy scoringStrategy;
    private final SnippetGenerator snippetGenerator;

    public DefaultSearchService(
            TextAnalyzer textAnalyzer,
            SearchIndexReader indexReader,
            ScoringStrategy scoringStrategy,
            SnippetGenerator snippetGenerator
    ) {
        this.textAnalyzer = textAnalyzer;
        this.indexReader = indexReader;
        this.scoringStrategy = scoringStrategy;
        this.snippetGenerator = snippetGenerator;
    }

    @Override
    public SearchExecutionResult search(String query, int limit) {
        if (query == null || query.isBlank() || limit <= 0) {
            return new SearchExecutionResult(0, List.of());
        }

        List<String> queryTerms = textAnalyzer.analyze(query);
        if (queryTerms.isEmpty()) {
            return new SearchExecutionResult(0, List.of());
        }

        Set<Long> candidateIds = indexReader.findCandidateDocIds(queryTerms);
        if (candidateIds.isEmpty()) {
            return new SearchExecutionResult(0, List.of());
        }

        List<ScoredDoc> ranked = candidateIds.stream()
                .map(docId -> new ScoredDoc(docId, scoringStrategy.score(docId, queryTerms, indexReader)))
                .filter(entry -> entry.score() > 0.0)
                .sorted(Comparator.comparingDouble(ScoredDoc::score).reversed()
                        .thenComparingLong(ScoredDoc::docId))
                .toList();

        int totalHits = ranked.size();
        List<SearchResultItem> items = ranked.stream()
                .limit(limit)
                .map(entry -> toResultItem(entry, query))
                .flatMap(Optional::stream)
                .toList();

        return new SearchExecutionResult(totalHits, items);
    }

    private Optional<SearchResultItem> toResultItem(ScoredDoc entry, String rawQuery) {
        return indexReader.getDocument(entry.docId())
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
