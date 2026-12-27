package org.reciplease.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.reciplease.model.FoodCatalogEntry;
import org.reciplease.model.Measure;
import org.reciplease.model.PendingPantryItem;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.model.PendingSuggestion.Field;
import org.reciplease.repository.PantryRepository;
import org.reciplease.repository.PendingPantryRepository;
import org.reciplease.repository.PendingSuggestionRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PendingSuggestionService {
    private final PendingSuggestionRepository suggestionRepository;
    private final Optional<SuggestionJobPort> jobPort;
    private final FoodCatalogPort foodCatalog;
    private final PendingPantryRepository pendingPantryRepository;
    private final PantryRepository pantryRepository;

    public boolean request(final PendingPantryItem item) {
        if (jobPort.isEmpty() || isAlreadyRequested(item)) {
            return false;
        }
        final var barcode = scannedBarcode(item);
        final var productHint = productHint(barcode);
        final var fields = fieldsToRead(item, barcode, productHint);
        if (fields.isEmpty()) {
            return false;
        }
        final var pending = suggestionRepository.save(PendingSuggestion.pending(item.id(), fields));
        if (!submit(item, fields, productHint)) {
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
        update(
                pendingId,
                suggestion -> suggestion.withMeasure(
                        measure.map(Measure::getMeasureId).orElse(null), measure.isPresent() ? amount : null));
    }

    public void completeBarcode(final String pendingId, final String printedDigits) {
        final var barcode = BarcodeDigits.parse(printedDigits).orElse(null);
        suggestionRepository.findByPendingId(pendingId).ifPresent(existing -> {
            final var read = suggestionRepository.save(existing.withBarcode(barcode));
            if (read.awaiting().contains(Field.PRODUCT) && !requestProduct(pendingId, barcode)) {
                suggestionRepository.save(read.withoutField(Field.PRODUCT));
            }
        });
    }

    public void completeProduct(final String pendingId, final String name, final String brand) {
        update(pendingId, suggestion -> suggestion.withProduct(readText(name), readText(brand)));
    }

    private static String readText(final String answer) {
        final var trimmed = trimToNull(answer);
        return "null".equalsIgnoreCase(trimmed) ? null : trimmed;
    }

    public void fail(final String pendingId, final Field field) {
        if (field == Field.BARCODE) {
            completeBarcode(pendingId, null);
            return;
        }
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

    private EnumSet<Field> fieldsToRead(final PendingPantryItem item, final String barcode, final String productHint) {
        final var fields = EnumSet.noneOf(Field.class);
        if (isPresent(item.expirationImage())) {
            fields.add(Field.EXPIRATION);
        }
        if (isPresent(item.measureImage())) {
            fields.add(Field.MEASURE);
        }
        if (barcode == null && isPresent(item.barcodeImage())) {
            fields.add(Field.BARCODE);
            fields.add(Field.PRODUCT);
        } else if (!isInPantry(item.houseId(), barcode)
                && (productHint != null || !packImages(item).isEmpty())) {
            fields.add(Field.PRODUCT);
        }
        return fields;
    }

    private boolean submit(final PendingPantryItem item, final EnumSet<Field> fields, final String productHint) {
        final var port = jobPort.orElseThrow();
        try {
            if (!port.submit(item.id(), item.expirationImage(), item.measureImage(), productHint)) {
                return false;
            }
            if (fields.contains(Field.BARCODE)) {
                return port.submitBarcode(item.id(), item.barcodeImage());
            }
            return !fields.contains(Field.PRODUCT) || port.submitProduct(item.id(), packImages(item), productHint);
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private boolean requestProduct(final String pendingId, final String barcode) {
        final var item = pendingPantryRepository.findById(pendingId);
        if (jobPort.isEmpty() || item.isEmpty() || isInPantry(item.get().houseId(), barcode)) {
            return false;
        }
        try {
            return jobPort.get().submitProduct(pendingId, packImages(item.get()), productHint(barcode));
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private boolean isInPantry(final String houseId, final String barcode) {
        return barcode != null
                && !pantryRepository.findByBarcode(houseId, barcode).isEmpty();
    }

    private String productHint(final String barcode) {
        if (barcode == null) {
            return null;
        }
        try {
            return foodCatalog
                    .lookupByBarcode(barcode)
                    .map(PendingSuggestionService::describe)
                    .orElse(null);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private static String scannedBarcode(final PendingPantryItem item) {
        return trimToNull(item.barcode());
    }

    private static List<byte[]> packImages(final PendingPantryItem item) {
        return Stream.of(item.barcodeImage(), item.measureImage())
                .filter(PendingSuggestionService::isPresent)
                .toList();
    }

    private static String describe(final FoodCatalogEntry entry) {
        final var parts = new ArrayList<String>();
        if (entry.displayName() != null && !entry.displayName().isBlank()) {
            parts.add(
                    entry.brand() == null || entry.brand().isBlank()
                            ? entry.displayName()
                            : entry.displayName() + " (" + entry.brand() + ")");
        }
        if (entry.quantity() != null && !entry.quantity().isBlank()) {
            parts.add("pack size " + entry.quantity());
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private static String trimToNull(final String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean isPresent(final byte[] image) {
        return image != null && image.length > 0;
    }
}
