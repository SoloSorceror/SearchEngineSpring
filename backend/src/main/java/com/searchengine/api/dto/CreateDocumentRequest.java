package com.searchengine.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for creating a new document.
 *
 * @param title       document title (required, max 255 characters)
 * @param information document body content (required, max 50,000 characters)
 */
public record CreateDocumentRequest(
        @NotBlank(message = "Title must not be blank")
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,

        @NotBlank(message = "Information must not be blank")
        @Size(max = 50000, message = "Information must not exceed 50000 characters")
        String information
) {
}
