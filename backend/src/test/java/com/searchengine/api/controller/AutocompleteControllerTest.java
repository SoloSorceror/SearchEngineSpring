package com.searchengine.api.controller;

import static org.hamcrest.Matchers.contains;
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
class AutocompleteControllerTest {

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
    void autocompleteReturnsRankedSuggestionsAfterDocumentUpload() throws Exception {
        uploadDoc("Java Concurrency Deep Dive", "Threads and locks");
        uploadDoc("Backend Notes", "JavaScript and Java tips");

        mockMvc.perform(get("/api/autocomplete").param("prefix", "  jav  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prefix").value("jav"))
                .andExpect(jsonPath("$.suggestions", contains("java concurrency deep dive", "java", "javascript")))
                .andExpect(jsonPath("$.meta.servedBy").value("engine-test"))
                .andExpect(jsonPath("$.meta.cacheStatus").value("MISS"));
    }

    @Test
    void autocompleteRespectsLimitAndReturnsEmptyForUnknownPrefix() throws Exception {
        uploadDoc("Kafka Streams", "Kubernetes and Kustomize workflows");

        mockMvc.perform(get("/api/autocomplete").param("prefix", "k").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions", hasSize(2)));

        mockMvc.perform(get("/api/autocomplete").param("prefix", "unknownterm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions", hasSize(0)));
    }

    @Test
    void autocompleteRejectsMissingBlankOrInvalidLimit() throws Exception {
        mockMvc.perform(get("/api/autocomplete"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/autocomplete").param("prefix", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/autocomplete").param("prefix", "java").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/autocomplete").param("prefix", "java").param("limit", "21"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void startupIndexLoaderPopulatesTrieFromDatabase() throws Exception {
        documentRepository.save(new DocumentEntity("Nginx Load Balancer", "Distributes requests"));

        mockMvc.perform(get("/api/autocomplete").param("prefix", "ngi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions", hasSize(0)));

        startupIndexLoader.rebuildIndex();

        mockMvc.perform(get("/api/autocomplete").param("prefix", "ngi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions", contains("nginx load balancer", "nginx")));
    }

    @Test
    void autocompleteUsesL1CacheOnRepeatAndInvalidatesOnNewDocument() throws Exception {
        uploadDoc("Java Concurrency", "Threads");

        mockMvc.perform(get("/api/autocomplete").param("prefix", "jav"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.cacheStatus").value("MISS"))
                .andExpect(jsonPath("$.suggestions", contains("java concurrency", "java")));

        mockMvc.perform(get("/api/autocomplete").param("prefix", "  JAV "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.cacheStatus").value("L1_HIT"));

        uploadDoc("Java Streams", "Pipelines");

        mockMvc.perform(get("/api/autocomplete").param("prefix", "jav"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.cacheStatus").value("MISS"))
                .andExpect(jsonPath("$.suggestions", contains("java", "java concurrency", "java streams")));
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
