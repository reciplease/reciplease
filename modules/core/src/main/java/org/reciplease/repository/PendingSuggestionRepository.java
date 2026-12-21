package org.reciplease.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.reciplease.model.PendingSuggestion;

public interface PendingSuggestionRepository {
    Optional<PendingSuggestion> findByPendingId(String pendingId);

    List<PendingSuggestion> findAllByPendingIds(Collection<String> pendingIds);

    PendingSuggestion save(PendingSuggestion suggestion);

    void deleteByPendingId(String pendingId);
}
