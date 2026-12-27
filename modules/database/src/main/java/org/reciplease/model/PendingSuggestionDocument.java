package org.reciplease.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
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
    private String barcode;
    private String name;
    private String brand;
    private Set<PendingSuggestion.Field> awaiting;

    @LastModifiedDate
    private Instant updatedAt;

    public static PendingSuggestionDocument from(final PendingSuggestion suggestion) {
        return PendingSuggestionDocument.builder()
                .pendingId(suggestion.pendingId())
                .status(suggestion.status())
                .expiration(suggestion.expiration())
                .measure(suggestion.measure())
                .amount(suggestion.amount())
                .barcode(suggestion.barcode())
                .name(suggestion.name())
                .brand(suggestion.brand())
                .awaiting(suggestion.awaiting())
                .updatedAt(suggestion.updatedAt())
                .build();
    }

    public PendingSuggestion toModel() {
        return new PendingSuggestion(
                pendingId, status, expiration, measure, amount, barcode, name, brand, awaiting, updatedAt);
    }
}
