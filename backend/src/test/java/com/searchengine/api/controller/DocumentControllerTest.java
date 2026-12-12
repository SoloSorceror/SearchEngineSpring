package com.searchengine.api.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.persistence.DocumentEntity;
import com.searchengine.persistence.DocumentRepository;
import com.searchengine.service.CachedSearchResult;
import com.searchengine.sync.IndexVersionTracker;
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
class DocumentControllerTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private SearchIndexWriter searchIndexWriter;

    @Autowired
    private AutocompleteEngine autocompleteEngine;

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
    void createDocumentReturnsCreatedWithTelemetry() throws Exception {
        String payload = """
                {
                  "title": "  Spring Boot Search  ",
                  "information": "  BM25 ranking with Trie autocomplete  "
                }
                """;

        mockMvc.perform(post("/api/docs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(notNullValue()))
                .andExpect(jsonPath("$.title").value("Spring Boot Search"))
                .andExpect(jsonPath("$.information").value("BM25 ranking with Trie autocomplete"))
                .andExpect(jsonPath("$.createdAt").value(notNullValue()))
                .andExpect(jsonPath("$.meta.servedBy").value("engine-test"))
                .andExpect(jsonPath("$.meta.cacheStatus").value("NONE"))
                .andExpect(jsonPath("$.meta.indexVersion").value(1))
                .andExpect(jsonPath("$.meta.latencyMs").value(greaterThanOrEqualTo(0.0)));
    }

    @Test
    void createDocumentRejectsBlankFieldsWithFieldErrors() throws Exception {
        String invalidPayload = """
                {
                  "title": "   ",
                  "information": ""
                }
                """;

        mockMvc.perform(post("/api/docs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").value(containsString("blank")))
                .andExpect(jsonPath("$.fieldErrors.information").value(containsString("blank")));
    }

    @Test
    void createDocumentRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/docs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request body"));
    }

    @Test
    void getAllDocumentsReturnsPersistedList() throws Exception {
        documentRepository.save(new DocumentEntity("First Doc", "First body"));
        documentRepository.save(new DocumentEntity("Second Doc", "Second body"));

        mockMvc.perform(get("/api/docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.documents", hasSize(2)))
                .andExpect(jsonPath("$.documents[0].title").value("First Doc"))
                .andExpect(jsonPath("$.documents[1].title").value("Second Doc"))
                .andExpect(jsonPath("$.meta.servedBy").value("engine-test"));
    }

    @Test
    void getDocumentByIdReturnsDocumentOrNotFound() throws Exception {
        DocumentEntity saved = documentRepository.save(new DocumentEntity("Trie Guide", "Prefix lookup in O(L)"));

        mockMvc.perform(get("/api/docs/{id}", saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.title").value("Trie Guide"));

        mockMvc.perform(get("/api/docs/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("9999")));

        mockMvc.perform(get("/api/docs/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(containsString("abc")));
    }

    @Test
    void healthEndpointReportsInstanceAndDocumentCount() throws Exception {
        String payload = """
                {
                  "title": "Health Doc",
                  "information": "Ready"
                }
                """;
        mockMvc.perform(post("/api/docs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.servedBy").value("engine-test"))
                .andExpect(jsonPath("$.documentCount").value(1))
                .andExpect(jsonPath("$.indexedDocumentCount").value(1))
                .andExpect(jsonPath("$.indexVersion").value(1));
    }

    @Test
    void corsPreflightAllowsConfiguredFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/health")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
