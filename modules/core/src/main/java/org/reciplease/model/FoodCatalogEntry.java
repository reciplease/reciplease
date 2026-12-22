package org.reciplease.model;

/**
 * A candidate food returned by a {@link org.reciplease.service.FoodCatalogPort} search or
 * barcode lookup. {@code sourceId} is an opaque identifier the catalog adapter that produced
 * this entry understands — core never interprets it, it's only threaded back through on log.
 * {@code quantity} is the pack size as the catalog prints it (e.g. "485 g"), when it has one.
 */
public record FoodCatalogEntry(
        String sourceId, String displayName, String brand, Nutrients nutrients, String quantity) {

    public FoodCatalogEntry(
            final String sourceId, final String displayName, final String brand, final Nutrients nutrients) {
        this(sourceId, displayName, brand, nutrients, null);
    }
}
