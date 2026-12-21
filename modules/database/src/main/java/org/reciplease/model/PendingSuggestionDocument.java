package org.reciplease.model;

import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("pendingSuggestion")
@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PendingSuggestionDocument {

    @Id
    private String pendingId;

    private PendingSuggestion.Status status;
    private LocalDate expiration;
    private String measure;
    private Double amount;

    @LastModifiedDate
    private Instant updatedAt;

    public static PendingSuggestionDocument from(final PendingSuggestion suggestion) {
        return PendingSuggestionDocument.builder()
                .pendingId(suggestion.pendingId())
                .status(suggestion.status())
                .expiration(suggestion.expiration())
                .measure(suggestion.measure())
                .amount(suggestion.amount())
                .updatedAt(suggestion.updatedAt())
                .build();
    }

    public PendingSuggestion toModel() {
        return new PendingSuggestion(pendingId, status, expiration, measure, amount, updatedAt);
    }
}
