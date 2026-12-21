package org.reciplease.model;

import java.time.Instant;
import java.time.LocalDate;

public record PendingSuggestion(
        String pendingId,
        Status status,
        LocalDate expiration,
        String measure,
        Double amount,
        Instant updatedAt) {

    public enum Status {
        PENDING,
        READY,
        FAILED
    }

    public static PendingSuggestion pending(final String pendingId) {
        return new PendingSuggestion(pendingId, Status.PENDING, null, null, null, null);
    }

    public PendingSuggestion failed() {
        return new PendingSuggestion(pendingId, Status.FAILED, null, null, null, updatedAt);
    }

    public PendingSuggestion ready(final LocalDate expiration, final String measure, final Double amount) {
        return new PendingSuggestion(pendingId, Status.READY, expiration, measure, amount, updatedAt);
    }
}
