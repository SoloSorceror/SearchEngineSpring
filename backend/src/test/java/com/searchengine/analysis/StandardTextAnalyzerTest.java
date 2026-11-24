package com.searchengine.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class StandardTextAnalyzerTest {

    private final TextAnalyzer analyzer = StandardTextAnalyzer.defaultAnalyzer();

    @Test
    void stripsPunctuationLowercasesAndFiltersStopWords() {
        List<String> tokens = analyzer.analyze("The Quick, Brown Foxes in a Java-25 Engine!");

        assertThat(tokens).containsExactly("quick", "brown", "fox", "java", "25", "engine");
    }

    @Test
    void stemsInflectedWordsWhilePreservingTechnicalTerms() {
        List<String> tokens = analyzer.analyze(
                "Running queries indexing searches databases spring string redis class speed mapped locked bus"
        );

        assertThat(tokens).containsExactly(
                "run",
                "query",
                "index",
                "search",
                "database",
                "spring",
                "string",
                "redis",
                "class",
                "speed",
                "map",
                "lock",
                "bus"
        );
    }

    @Test
    void returnsEmptyListForNullBlankOrStopWordOnlyInput() {
        assertThat(analyzer.analyze(null)).isEmpty();
        assertThat(analyzer.analyze("   \t\n  ")).isEmpty();
        assertThat(analyzer.analyze("the and of in to with")).isEmpty();
    }
}
