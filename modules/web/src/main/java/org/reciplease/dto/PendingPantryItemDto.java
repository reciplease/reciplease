package org.reciplease.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Value;
import org.reciplease.model.PendingPantryItem;
import org.reciplease.model.PendingSuggestion;

@Value
@AllArgsConstructor
@Builder(toBuilder = true)
@Schema(name = "PendingPantryItem")
public class PendingPantryItemDto {

    @Schema(accessMode = Schema.AccessMode.READ_ONLY, requiredMode = REQUIRED)
    String uuid;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY, requiredMode = REQUIRED)
    String houseId;

    @Size(max = 64)
    String scanId;

    byte[] barcodeImage;

    String barcode;

    byte[] expirationImage;
    byte[] measureImage;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY)
    PendingSuggestionDto suggestion;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY, requiredMode = REQUIRED)
    Instant updatedAt;

    public static PendingPantryItemDto from(final PendingPantryItem item) {
        return from(item, null);
    }

    public static PendingPantryItemDto from(final PendingPantryItem item, final PendingSuggestion suggestion) {
        return PendingPantryItemDto.builder()
                .uuid(item.id())
                .houseId(item.houseId())
                .scanId(item.scanId())
                .barcodeImage(item.barcodeImage())
                .barcode(item.barcode())
                .expirationImage(item.expirationImage())
                .measureImage(item.measureImage())
                .suggestion(suggestion == null ? null : PendingSuggestionDto.from(suggestion))
                .updatedAt(item.updatedAt())
                .build();
    }
}
