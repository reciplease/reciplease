package org.reciplease.repository.mongo;

import org.reciplease.model.PendingSuggestionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PendingSuggestionMongoRepository extends MongoRepository<PendingSuggestionDocument, String> {}
