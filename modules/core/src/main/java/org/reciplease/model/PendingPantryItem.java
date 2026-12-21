package org.reciplease.model;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

/**
 * A shopping-trip capture awaiting digitisation into an {@link PantryItem}. Created during
 * the fast "add a whole shop" loop, which records the barcode as read live by the browser (and
 * optionally a photo of it, decoded later in the browser if the live read failed) plus photos
 * of the printed expiration date and the pack measure/size — every field is optional because each
 * capture step can be skipped. The item's existence is what marks it as pending; completing
 * it creates a real {@link PantryItem} and deletes this one.
 */
public record PendingPantryItem(
        String id,
        String createdBy,
        String houseId,
        byte[] barcodeImage,
        String barcode,
        byte[] expirationImage,
        byte[] measureImage,
        Instant createdAt,
        Instant updatedAt,
        String scanId)
        implements Audited, HouseScoped {

    public PendingPantryItem(
            final String id,
            final String createdBy,
            final String houseId,
            final byte[] barcodeImage,
            final byte[] expirationImage,
            final byte[] measureImage) {
        this(id, createdBy, houseId, barcodeImage, null, expirationImage, measureImage, null, null, null);
    }

    public PendingPantryItem(
            final String id,
            final String createdBy,
            final String houseId,
            final byte[] barcodeImage,
            final String barcode,
            final byte[] expirationImage,
            final byte[] measureImage,
            final Instant createdAt,
            final Instant updatedAt) {
        this(
                id,
                createdBy,
                houseId,
                barcodeImage,
                barcode,
                expirationImage,
                measureImage,
                createdAt,
                updatedAt,
                null);
    }

    public PendingPantryItem withId(final String id) {
        return new PendingPantryItem(
                id,
                createdBy,
                houseId,
                barcodeImage,
                barcode,
                expirationImage,
                measureImage,
                createdAt,
                updatedAt,
                scanId);
    }

    // The generated record equals()/hashCode() would compare the image fields by array identity
    // rather than content; override both so two items with equal image bytes are considered equal.
    @Override
    public boolean equals(final Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof PendingPantryItem other)) {
            return false;
        }
        return Objects.equals(id, other.id)
                && Objects.equals(createdBy, other.createdBy)
                && Objects.equals(houseId, other.houseId)
                && Arrays.equals(barcodeImage, other.barcodeImage)
                && Objects.equals(barcode, other.barcode)
                && Arrays.equals(expirationImage, other.expirationImage)
                && Arrays.equals(measureImage, other.measureImage)
                && Objects.equals(createdAt, other.createdAt)
                && Objects.equals(updatedAt, other.updatedAt)
                && Objects.equals(scanId, other.scanId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                id,
                createdBy,
                houseId,
                Arrays.hashCode(barcodeImage),
                barcode,
                Arrays.hashCode(expirationImage),
                Arrays.hashCode(measureImage),
                createdAt,
                updatedAt,
                scanId);
    }
}
