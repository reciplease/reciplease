package org.reciplease.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.model.PendingSuggestionDocument;
import org.reciplease.repository.mongo.PendingSuggestionMongoRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PendingSuggestionRepositoryImpl implements PendingSuggestionRepository {
    private final PendingSuggestionMongoRepository mongoRepository;

    @Override
    public Optional<PendingSuggestion> findByPendingId(final String pendingId) {
        return mongoRepository.findById(pendingId).map(PendingSuggestionDocument::toModel);
    }

    @Override
    public List<PendingSuggestion> findAllByPendingIds(final Collection<String> pendingIds) {
        return mongoRepository.findAllById(pendingIds).stream()
                .map(PendingSuggestionDocument::toModel)
                .toList();
    }

    @Override
    public PendingSuggestion save(final PendingSuggestion suggestion) {
        return mongoRepository.save(PendingSuggestionDocument.from(suggestion)).toModel();
    }

    @Override
    public void deleteByPendingId(final String pendingId) {
        mongoRepository.deleteById(pendingId);
    }
}
