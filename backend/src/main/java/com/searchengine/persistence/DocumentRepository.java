package com.searchengine.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link DocumentEntity}.
 */
public interface DocumentRepository extends JpaRepository<DocumentEntity, Long> {
}
