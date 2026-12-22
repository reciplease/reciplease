package org.reciplease.controller;

import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.reciplease.configuration.CurrentHouse;
import org.reciplease.configuration.HouseAccess;
import org.reciplease.configuration.HouseMember;
import org.reciplease.configuration.HouseOwner;
import org.reciplease.dto.BulkCreatePendingPantryRequest;
import org.reciplease.dto.PantryItemDto;
import org.reciplease.dto.PantryItemRequest;
import org.reciplease.dto.PendingPantryItemDto;
import org.reciplease.dto.PendingPantryItemRequest;
import org.reciplease.dto.PendingPantryReceiptDto;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.service.PendingPantryService;
import org.reciplease.service.PendingSuggestionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The shopping-trip capture backlog: barcode + photos captured in the fast "add a whole shop"
 * loop, digitised later via {@link #complete}. The literal {@code pending} segment takes
 * precedence over {@link PantryController}'s {@code api/pantry/{uuid}} mapping, so the two
 * controllers don't clash.
 */
@RestController
@RequestMapping("api/pantry/pending")
@Validated
@Tag(name = "Pantry")
@RequiredArgsConstructor
public class PendingPantryController {

    final PendingPantryService pendingPantryService;
    final PendingSuggestionService suggestionService;
    final HouseAccess houseAccess;

    @PostMapping
    @HouseOwner
    @Operation(operationId = "createPendingPantryItem")
    public ResponseEntity<PendingPantryItemDto> create(
            @CurrentHouse final String houseId, @Valid @RequestBody final PendingPantryItemRequest itemRequest) {
        final var savedItem = pendingPantryService.save(itemRequest.toEntity(houseId));
        suggestionService.request(savedItem);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(PendingPantryItemDto.from(savedItem, suggestionService.find(savedItem.id()).orElse(null)));
    }

    @PostMapping("bulk")
    @HouseOwner
    @Operation(operationId = "createPendingPantryItems")
    public ResponseEntity<List<PendingPantryReceiptDto>> createAll(
            @CurrentHouse final String houseId, @Valid @RequestBody final BulkCreatePendingPantryRequest request) {
        final var missingScanId = request.getItems().stream()
                .anyMatch(item -> item.getScanId() == null || item.getScanId().isBlank());
        if (missingScanId) {
            return ResponseEntity.badRequest().build();
        }
        final var receipts = request.getItems().stream()
                .map(item -> pendingPantryService.save(item.toEntity(houseId)))
                .peek(suggestionService::request)
                .map(PendingPantryReceiptDto::from)
                .collect(toList());
        return ResponseEntity.ok(receipts);
    }

    @PostMapping("suggestions")
    @HouseOwner
    @Operation(operationId = "requestPendingPantrySuggestions")
    public ResponseEntity<Map<String, Integer>> requestSuggestions(
            @CurrentHouse final String houseId, @RequestParam(defaultValue = "false") final boolean refresh) {
        final var requested = (int) pendingPantryService.findAll(houseId).stream()
                .peek(item -> {
                    if (refresh) {
                        suggestionService.discard(item.id());
                    }
                })
                .filter(suggestionService::request)
                .count();
        return ResponseEntity.ok(Map.of("requested", requested));
    }

    @GetMapping
    @HouseMember
    @Operation(operationId = "findAllPendingPantryItems")
    public ResponseEntity<List<PendingPantryItemDto>> findAll(@CurrentHouse final String houseId) {
        final var pending = pendingPantryService.findAll(houseId);
        final Map<String, PendingSuggestion> suggestions = suggestionService
                .findAll(pending.stream().map(item -> item.id()).toList())
                .stream()
                .collect(toMap(PendingSuggestion::pendingId, suggestion -> suggestion));
        final List<PendingPantryItemDto> items = pending.stream()
                .map(item -> PendingPantryItemDto.from(item, suggestions.get(item.id())))
                .collect(toList());

        return ResponseEntity.ok(items);
    }

    @GetMapping("{uuid}")
    @HouseMember
    @Operation(operationId = "findPendingPantryItem")
    public ResponseEntity<PendingPantryItemDto> findById(@PathVariable final String uuid) {
        final Optional<PendingPantryItemDto> foundItem = pendingPantryService
                .findById(uuid)
                .filter(houseAccess::belongsToHeaderHouse)
                .map(item -> PendingPantryItemDto.from(item, suggestionService.find(item.id()).orElse(null)));

        return ResponseEntity.of(foundItem);
    }

    @DeleteMapping("{uuid}")
    @HouseOwner
    @Operation(operationId = "discardPendingPantryItem")
    public ResponseEntity<Void> deleteById(@PathVariable final String uuid) {
        final var existing = pendingPantryService.findById(uuid);
        if (existing.isEmpty() || !houseAccess.belongsToHeaderHouse(existing.get())) {
            return ResponseEntity.notFound().build();
        }

        pendingPantryService.deleteById(uuid);
        suggestionService.discard(uuid);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("{uuid}/complete")
    @HouseOwner
    @Operation(operationId = "completePendingPantryItem")
    public ResponseEntity<PantryItemDto> complete(
            @CurrentHouse final String houseId,
            @PathVariable final String uuid,
            @RequestParam(defaultValue = "1") @Min(1) @Max(PendingSuggestionService.MAX_COUNT) final int count,
            @Valid @RequestBody final PantryItemRequest itemRequest) {
        final var existing = pendingPantryService.findById(uuid);
        if (existing.isEmpty() || !houseAccess.belongsToHeaderHouse(existing.get())) {
            return ResponseEntity.notFound().build();
        }

        final var savedItem = pendingPantryService.complete(uuid, itemRequest.toEntity(houseId), count);
        suggestionService.discard(uuid);
        return ResponseEntity.status(HttpStatus.CREATED).body(PantryItemDto.from(savedItem));
    }
}
