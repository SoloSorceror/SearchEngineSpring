package com.searchengine.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.searchengine.domain.DocumentRecord;
import com.searchengine.persistence.DocumentEntity;
import com.searchengine.persistence.DocumentRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DefaultDocumentServiceTest {

    @Mock
    private DocumentRepository documentRepository;

    private DefaultDocumentService documentService;

    @BeforeEach
    void setUp() {
        documentService = new DefaultDocumentService(documentRepository);
    }

    @Test
    void createDocumentTrimsInputsAndMapsToDomainRecord() {
        DocumentEntity savedEntity = new DocumentEntity("Java Concurrency", "ReadWriteLock notes");
        ReflectionTestUtils.setField(savedEntity, "id", 1L);
        when(documentRepository.save(any(DocumentEntity.class))).thenReturn(savedEntity);

        DocumentRecord result = documentService.createDocument("  Java Concurrency  ", "  ReadWriteLock notes  ");

        ArgumentCaptor<DocumentEntity> captor = ArgumentCaptor.forClass(DocumentEntity.class);
        verify(documentRepository).save(captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("Java Concurrency");
        assertThat(captor.getValue().getInformation()).isEqualTo("ReadWriteLock notes");

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.title()).isEqualTo("Java Concurrency");
        assertThat(result.information()).isEqualTo("ReadWriteLock notes");
    }

    @Test
    void getDocumentByIdReturnsRecordWhenPresent() {
        DocumentEntity entity = new DocumentEntity("BM25 Ranking", "IDF and term saturation");
        ReflectionTestUtils.setField(entity, "id", 7L);
        when(documentRepository.findById(7L)).thenReturn(Optional.of(entity));

        DocumentRecord result = documentService.getDocumentById(7L);

        assertThat(result.id()).isEqualTo(7L);
        assertThat(result.title()).isEqualTo("BM25 Ranking");
    }

    @Test
    void getDocumentByIdThrowsWhenMissing() {
        when(documentRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> documentService.getDocumentById(999L))
                .isInstanceOf(DocumentNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    void getAllDocumentsReturnsOrderedMappedRecords() {
        DocumentEntity first = new DocumentEntity("Doc One", "Body one");
        ReflectionTestUtils.setField(first, "id", 1L);
        DocumentEntity second = new DocumentEntity("Doc Two", "Body two");
        ReflectionTestUtils.setField(second, "id", 2L);
        when(documentRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))).thenReturn(List.of(first, second));

        List<DocumentRecord> results = documentService.getAllDocuments();

        assertThat(results).hasSize(2);
        assertThat(results).extracting(DocumentRecord::id).containsExactly(1L, 2L);
    }

    @Test
    void countDocumentsDelegatesToRepository() {
        when(documentRepository.count()).thenReturn(42L);

        assertThat(documentService.countDocuments()).isEqualTo(42L);
    }
}
