package com.searchengine.persistence;

import com.searchengine.domain.DocumentRecord;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * JPA entity persisting search documents in PostgreSQL as the system source of truth.
 */
@Entity
@Table(name = "documents")
public class DocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String information;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DocumentEntity() {
        // Required by JPA
    }

    public DocumentEntity(String title, String information) {
        this.title = title;
        this.information = information;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getInformation() {
        return information;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Converts this JPA entity into a pure domain record so persistence internals never leak to callers.
     */
    public DocumentRecord toDomain() {
        return new DocumentRecord(id, title, information, createdAt);
    }
}
