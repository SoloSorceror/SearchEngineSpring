package com.searchengine.service;

import com.searchengine.domain.DocumentRecord;
import com.searchengine.persistence.DocumentEntity;
import com.searchengine.persistence.DocumentRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default JPA-backed implementation of {@link DocumentService}.
 */
@Service
public class DefaultDocumentService implements DocumentService {

    private final DocumentRepository documentRepository;

    public DefaultDocumentService(DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    @Override
    @Transactional
    public DocumentRecord createDocument(String title, String information) {
        String normalizedTitle = title == null ? "" : title.trim();
        String normalizedInfo = information == null ? "" : information.trim();

        DocumentEntity saved = documentRepository.save(new DocumentEntity(normalizedTitle, normalizedInfo));
        return saved.toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRecord getDocumentById(Long id) {
        return documentRepository.findById(id)
                .map(DocumentEntity::toDomain)
                .orElseThrow(() -> new DocumentNotFoundException(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentRecord> getAllDocuments() {
        return documentRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(DocumentEntity::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countDocuments() {
        return documentRepository.count();
    }
}
