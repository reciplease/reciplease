package org.reciplease.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import lombok.RequiredArgsConstructor;
import org.reciplease.model.FoodCatalogEntry;
import org.reciplease.model.Measure;
import org.reciplease.model.PendingPantryItem;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.model.PendingSuggestion.Field;
import org.reciplease.repository.PendingSuggestionRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PendingSuggestionService {
    private final PendingSuggestionRepository suggestionRepository;
    private final Optional<SuggestionJobPort> jobPort;
    private final FoodCatalogPort foodCatalog;

    public boolean request(final PendingPantryItem item) {
        final var fields = photographedFields(item);
        if (jobPort.isEmpty() || fields.isEmpty() || isAlreadyRequested(item)) {
            return false;
        }
        final var pending = suggestionRepository.save(PendingSuggestion.pending(item.id(), fields));
        if (!submit(item)) {
            suggestionRepository.save(pending.failed());
            return false;
        }
        return true;
    }

    public void completeExpiration(final String pendingId, final LocalDate expiration) {
        update(pendingId, suggestion -> suggestion.withExpiration(expiration));
    }

    public void completeQuantity(final String pendingId, final String printedQuantity) {
        final var quantity = QuantityParser.parse(printedQuantity);
        completeMeasure(
                pendingId,
                quantity.map(q -> q.measure().getMeasureId()).orElse(null),
                quantity.map(QuantityParser.Quantity::amount).orElse(null));
    }

    public void completeMeasure(final String pendingId, final String unit, final Double amount) {
        final var measure = Measure.fromId(unit).filter(m -> amount != null && amount > 0);
        update(pendingId, suggestion -> suggestion.withMeasure(
                measure.map(Measure::getMeasureId).orElse(null), measure.isPresent() ? amount : null));
    }

    public void fail(final String pendingId, final Field field) {
        update(pendingId, suggestion -> suggestion.withoutField(field));
    }

    public List<PendingSuggestion> findAll(final Collection<String> pendingIds) {
        return suggestionRepository.findAllByPendingIds(pendingIds);
    }

    public Optional<PendingSuggestion> find(final String pendingId) {
        return suggestionRepository.findByPendingId(pendingId);
    }

    public void discard(final String pendingId) {
        suggestionRepository.deleteByPendingId(pendingId);
    }

    private void update(final String pendingId, final UnaryOperator<PendingSuggestion> change) {
        suggestionRepository
                .findByPendingId(pendingId)
                .ifPresent(existing -> suggestionRepository.save(change.apply(existing)));
    }

    private boolean isAlreadyRequested(final PendingPantryItem item) {
        return suggestionRepository
                .findByPendingId(item.id())
                .filter(existing -> existing.status() != PendingSuggestion.Status.FAILED)
                .isPresent();
    }

    private boolean submit(final PendingPantryItem item) {
        try {
            return jobPort.orElseThrow()
                    .submit(item.id(), item.expirationImage(), item.measureImage(), productHint(item));
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private String productHint(final PendingPantryItem item) {
        if (item.barcode() == null || item.barcode().isBlank()) {
            return null;
        }
        try {
            return foodCatalog
                    .lookupByBarcode(item.barcode().trim())
                    .map(PendingSuggestionService::describe)
                    .orElse(null);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private static String describe(final FoodCatalogEntry entry) {
        final var parts = new ArrayList<String>();
        if (entry.displayName() != null && !entry.displayName().isBlank()) {
            parts.add(entry.brand() == null || entry.brand().isBlank()
                    ? entry.displayName()
                    : entry.displayName() + " (" + entry.brand() + ")");
        }
        if (entry.quantity() != null && !entry.quantity().isBlank()) {
            parts.add("pack size " + entry.quantity());
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private static EnumSet<Field> photographedFields(final PendingPantryItem item) {
        final var fields = EnumSet.noneOf(Field.class);
        if (isPresent(item.expirationImage())) {
            fields.add(Field.EXPIRATION);
        }
        if (isPresent(item.measureImage())) {
            fields.add(Field.MEASURE);
        }
        return fields;
    }

    private static boolean isPresent(final byte[] image) {
        return image != null && image.length > 0;
    }
}
