package org.reciplease.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Value;
import org.reciplease.model.PendingSuggestion;

@Value
@AllArgsConstructor
@Builder(toBuilder = true)
@Schema(name = "PendingSuggestion")
public class PendingSuggestionDto {

    @Schema(requiredMode = REQUIRED)
    PendingSuggestion.Status status;

    LocalDate expiration;

    String measure;

    Double amount;

    Integer count;

    public static PendingSuggestionDto from(final PendingSuggestion suggestion) {
        return PendingSuggestionDto.builder()
                .status(suggestion.status())
                .expiration(suggestion.expiration())
                .measure(suggestion.measure())
                .amount(suggestion.amount())
                .count(suggestion.count())
                .build();
    }
}
