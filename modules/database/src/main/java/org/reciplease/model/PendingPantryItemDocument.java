package org.reciplease.model;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("pendingPantry")
@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PendingPantryItemDocument {

    @Id
    private String id;

    private String houseId;
    private String scanId;
    private byte[] barcodeImage;
    private String barcode;

    private byte[] expirationImage;
    private byte[] measureImage;

    @CreatedBy
    private String createdBy;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public static PendingPantryItemDocument from(final PendingPantryItem item) {
        return PendingPantryItemDocument.builder()
                .id(item.id())
                .houseId(item.houseId())
                .scanId(item.scanId())
                .barcodeImage(item.barcodeImage())
                .barcode(item.barcode())
                .expirationImage(item.expirationImage())
                .measureImage(item.measureImage())
                .createdBy(item.createdBy())
                .createdAt(item.createdAt())
                .updatedAt(item.updatedAt())
                .build();
    }

    public PendingPantryItem toModel() {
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
}
