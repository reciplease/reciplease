package org.reciplease.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

public record PendingSuggestion(
        String pendingId,
        Status status,
        LocalDate expiration,
        String measure,
        Double amount,
        Integer count,
        Set<Field> awaiting,
        Instant updatedAt) {

    public enum Status {
        PENDING,
        READY,
        FAILED
    }

    public enum Field {
        EXPIRATION,
        MEASURE
    }

    public PendingSuggestion {
        awaiting = awaiting == null ? Set.of() : Set.copyOf(awaiting);
    }

    public static PendingSuggestion pending(final String pendingId, final Set<Field> awaiting) {
        return new PendingSuggestion(pendingId, Status.PENDING, null, null, null, null, awaiting, null);
    }

    public PendingSuggestion failed() {
        return new PendingSuggestion(pendingId, Status.FAILED, expiration, measure, amount, count, Set.of(), updatedAt);
    }

    public PendingSuggestion withExpiration(final LocalDate read) {
        return settle(Field.EXPIRATION, read, measure, amount, count);
    }

    public PendingSuggestion withMeasure(final String readMeasure, final Double readAmount, final Integer readCount) {
        return settle(Field.MEASURE, expiration, readMeasure, readAmount, readCount);
    }

    public PendingSuggestion withoutField(final Field field) {
        return settle(field, expiration, measure, amount, count);
    }

    private PendingSuggestion settle(
            final Field field,
            final LocalDate newExpiration,
            final String newMeasure,
            final Double newAmount,
            final Integer newCount) {
        final var remaining = EnumSet.noneOf(Field.class);
        remaining.addAll(awaiting);
        remaining.remove(field);
        final var status = remaining.isEmpty() ? Status.READY : Status.PENDING;
        return new PendingSuggestion(
                pendingId, status, newExpiration, newMeasure, newAmount, newCount, remaining, updatedAt);
    }
}
