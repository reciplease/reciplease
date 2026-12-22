package org.reciplease.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.reciplease.model.Measure;
import org.reciplease.model.PendingPantryItem;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.repository.PendingSuggestionRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PendingSuggestionService {
    private final PendingSuggestionRepository suggestionRepository;
    private final Optional<SuggestionJobPort> jobPort;

    public boolean request(final PendingPantryItem item) {
        if (jobPort.isEmpty() || !hasPhotos(item) || isAlreadyRequested(item)) {
            return false;
        }
        final var pending = suggestionRepository.save(PendingSuggestion.pending(item.id()));
        if (!submit(item)) {
            suggestionRepository.save(pending.failed());
            return false;
        }
        return true;
    }

    private boolean isAlreadyRequested(final PendingPantryItem item) {
        return suggestionRepository
                .findByPendingId(item.id())
                .filter(existing -> existing.status() != PendingSuggestion.Status.FAILED)
                .isPresent();
    }

    public void complete(final String pendingId, final LocalDate expiration, final String unit, final Double amount) {
        suggestionRepository.findByPendingId(pendingId).ifPresent(existing -> {
            final var measure = Measure.fromId(unit)
                    .filter(m -> amount != null && amount > 0)
                    .map(Measure::getMeasureId);
            suggestionRepository.save(existing.ready(
                    expiration, measure.orElse(null), measure.isPresent() ? amount : null));
        });
    }

    public void fail(final String pendingId) {
        suggestionRepository.findByPendingId(pendingId).ifPresent(existing -> suggestionRepository.save(existing.failed()));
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

    private boolean submit(final PendingPantryItem item) {
        try {
            return jobPort.orElseThrow().submit(item.id(), item.expirationImage(), item.measureImage());
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private static boolean hasPhotos(final PendingPantryItem item) {
        return isPresent(item.expirationImage()) || isPresent(item.measureImage());
    }

    private static boolean isPresent(final byte[] image) {
        return image != null && image.length > 0;
    }
}
