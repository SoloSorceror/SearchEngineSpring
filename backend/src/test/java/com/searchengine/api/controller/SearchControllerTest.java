package com.searchengine.api.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.persistence.DocumentEntity;
import com.searchengine.persistence.DocumentRepository;
import com.searchengine.service.CachedSearchResult;
import com.searchengine.sync.IndexVersionTracker;
import com.searchengine.sync.StartupIndexLoader;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
class SearchControllerTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private SearchIndexWriter searchIndexWriter;

    @Autowired
    private AutocompleteEngine autocompleteEngine;

    @Autowired
    private StartupIndexLoader startupIndexLoader;

    @Autowired
    @Qualifier("searchCacheManager")
    private TwoTierCacheManager<String, CachedSearchResult> searchCacheManager;

    @Autowired
    @Qualifier("autocompleteCacheManager")
    private TwoTierCacheManager<String, List<String>> autocompleteCacheManager;

    @Autowired
    private IndexVersionTracker indexVersionTracker;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
        documentRepository.deleteAll();
        searchIndexWriter.clear();
        autocompleteEngine.clear();
        searchCacheManager.invalidateLocal();
        autocompleteCacheManager.invalidateLocal();
        indexVersionTracker.reset();
    }

    @Test
    void searchReturnsBm25RankedResultsWithTitleBoostAndSnippets() throws Exception {
        uploadDoc("Python Guide", "Python scripting for quick automation");
        uploadDoc("Backend Architecture", "Using Java concurrency locks safely in multi-threaded web servers");
        uploadDoc("Java Concurrency Deep Dive", "ReentrantReadWriteLock enables parallel readers with atomic writers");

        mockMvc.perform(get("/api/search").param("q", "java concurrency"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query").value("java concurrency"))
                .andExpect(jsonPath("$.totalHits").value(2))
                .andExpect(jsonPath("$.results", hasSize(2)))
                .andExpect(jsonPath("$.results[0].title").value("Java Concurrency Deep Dive"))
                .andExpect(jsonPath("$.results[0].score").value(greaterThan(0.0)))
                .andExpect(jsonPath("$.results[0].snippet").value(containsString("ReentrantReadWriteLock")))
                .andExpect(jsonPath("$.results[1].title").value("Backend Architecture"))
                .andExpect(jsonPath("$.meta.servedBy").value("engine-test"))
                .andExpect(jsonPath("$.meta.cacheStatus").value("MISS"));
    }

    @Test
    void searchRespectsLimitWhileReportingTotalHits() throws Exception {
        uploadDoc("Java Streams", "Functional pipelines in Java");
        uploadDoc("Java Records", "Immutable data carriers in Java");
        uploadDoc("Java Virtual Threads", "Lightweight concurrency in Java");

        mockMvc.perform(get("/api/search").param("q", "java").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(3))
                .andExpect(jsonPath("$.results", hasSize(2)));
    }

    @Test
    void searchReturnsEmptyResultForUnmatchedOrStopWordOnlyQueries() throws Exception {
        uploadDoc("Redis Caching", "Distributed L2 cache");

        mockMvc.perform(get("/api/search").param("q", "kubernetes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(0))
                .andExpect(jsonPath("$.results", hasSize(0)));

        mockMvc.perform(get("/api/search").param("q", "the and of"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(0))
                .andExpect(jsonPath("$.results", hasSize(0)));
    }

    @Test
    void searchRejectsMissingBlankOrOutOfRangeParameters() throws Exception {
        mockMvc.perform(get("/api/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/search").param("q", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/search").param("q", "java").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/search").param("q", "java").param("limit", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void startupIndexLoaderRebuildsSearchableIndexFromDatabase() throws Exception {
        documentRepository.save(new DocumentEntity("Nginx Load Balancer", "Distributes traffic across engine nodes"));

        // Verify index is initially empty because we wrote directly to JPA repository
        mockMvc.perform(get("/api/search").param("q", "nginx"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(0));

        startupIndexLoader.rebuildIndex();

        mockMvc.perform(get("/api/search").param("q", "nginx"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(1))
                .andExpect(jsonPath("$.results[0].title").value("Nginx Load Balancer"));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentCount").value(1))
                .andExpect(jsonPath("$.indexedDocumentCount").value(1));
    }

    @Test
    void searchUsesL1CacheOnNormalizedRepeatAndInvalidatesOnNewDocument() throws Exception {
        uploadDoc("Java Concurrency", "Locks and threads");

        mockMvc.perform(get("/api/search").param("q", "java concurrency"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(1))
                .andExpect(jsonPath("$.meta.cacheStatus").value("MISS"))
                .andExpect(jsonPath("$.meta.indexVersion").value(1));

        mockMvc.perform(get("/api/search").param("q", "  JAVA   Concurrency "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(1))
                .andExpect(jsonPath("$.meta.cacheStatus").value("L1_HIT"))
                .andExpect(jsonPath("$.meta.indexVersion").value(1));

        uploadDoc("Java Concurrency Patterns", "ReadWriteLock guide");

        mockMvc.perform(get("/api/search").param("q", "java concurrency"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(2))
                .andExpect(jsonPath("$.meta.cacheStatus").value("MISS"))
                .andExpect(jsonPath("$.meta.indexVersion").value(2));
    }

    private void uploadDoc(String title, String information) throws Exception {
        String payload = """
                {
                  "title": "%s",
                  "information": "%s"
                }
                """.formatted(title, information);

        mockMvc.perform(post("/api/docs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());
    }
}
