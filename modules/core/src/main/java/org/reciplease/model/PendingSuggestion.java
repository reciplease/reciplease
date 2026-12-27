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
        String barcode,
        String name,
        String brand,
        Set<Field> awaiting,
        Instant updatedAt) {

    public enum Status {
        PENDING,
        READY,
        FAILED
    }

    public enum Field {
        EXPIRATION,
        MEASURE,
        BARCODE,
        PRODUCT
    }

    public PendingSuggestion {
        awaiting = awaiting == null ? Set.of() : Set.copyOf(awaiting);
    }

    public static PendingSuggestion pending(final String pendingId, final Set<Field> awaiting) {
        return new PendingSuggestion(pendingId, Status.PENDING, null, null, null, null, null, null, awaiting, null);
    }

    public PendingSuggestion failed() {
        return new PendingSuggestion(
                pendingId, Status.FAILED, expiration, measure, amount, barcode, name, brand, Set.of(), updatedAt);
    }

    public PendingSuggestion withExpiration(final LocalDate read) {
        return new PendingSuggestion(
                        pendingId, status, read, measure, amount, barcode, name, brand, awaiting, updatedAt)
                .withoutField(Field.EXPIRATION);
    }

    public PendingSuggestion withMeasure(final String readMeasure, final Double readAmount) {
        return new PendingSuggestion(
                        pendingId,
                        status,
                        expiration,
                        readMeasure,
                        readAmount,
                        barcode,
                        name,
                        brand,
                        awaiting,
                        updatedAt)
                .withoutField(Field.MEASURE);
    }

    public PendingSuggestion withBarcode(final String readBarcode) {
        return new PendingSuggestion(
                        pendingId, status, expiration, measure, amount, readBarcode, name, brand, awaiting, updatedAt)
                .withoutField(Field.BARCODE);
    }

    public PendingSuggestion withProduct(final String readName, final String readBrand) {
        return new PendingSuggestion(
                        pendingId,
                        status,
                        expiration,
                        measure,
                        amount,
                        barcode,
                        readName,
                        readBrand,
                        awaiting,
                        updatedAt)
                .withoutField(Field.PRODUCT);
    }

    public PendingSuggestion withoutField(final Field field) {
        final var remaining = EnumSet.noneOf(Field.class);
        remaining.addAll(awaiting);
        remaining.remove(field);
        final var newStatus = remaining.isEmpty() ? Status.READY : Status.PENDING;
        return new PendingSuggestion(
                pendingId, newStatus, expiration, measure, amount, barcode, name, brand, remaining, updatedAt);
    }
}
