package com.searchengine.sync;

import static org.assertj.core.api.Assertions.assertThat;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.InMemoryInvertedIndex;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BatchOnlyEventBusTest {

    @Test
    void publishDocumentAddedLeavesInMemoryIndexAndTrieUnchanged() {
        InMemoryInvertedIndex index = new InMemoryInvertedIndex(StandardTextAnalyzer.defaultAnalyzer());
        TrieAutocompleteEngine trie = new TrieAutocompleteEngine();
        BatchOnlyEventBus bus = new BatchOnlyEventBus();

        bus.publishDocumentAdded(new DocumentRecord(1L, "Kafka Sync", "Pending rolling restart", Instant.now()));

        assertThat(index.getDocumentCount()).isZero();
        assertThat(trie.getIndexedTermCount()).isZero();
    }
}
