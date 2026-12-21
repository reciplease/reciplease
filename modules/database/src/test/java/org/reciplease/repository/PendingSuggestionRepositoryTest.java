package org.reciplease.repository;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.reciplease.configuration.MongoAuditingConfig;
import org.reciplease.model.PendingSuggestion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;

@DataMongoTest
@Import({PendingSuggestionRepositoryImpl.class, MongoAuditingConfig.class})
class PendingSuggestionRepositoryTest {

    @Autowired
    private PendingSuggestionRepository repository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanDatabase() {
        mongoTemplate.getCollectionNames().forEach(mongoTemplate::dropCollection);
    }

    @Test
    void shouldSaveAndReadAReadySuggestion() {
        repository.save(PendingSuggestion.pending("p1").ready(LocalDate.of(2027, 3, 12), "g", 400d));

        var found = repository.findByPendingId("p1").orElseThrow();

        assertThat(found.status(), is(PendingSuggestion.Status.READY));
        assertThat(found.expiration(), is(LocalDate.of(2027, 3, 12)));
        assertThat(found.measure(), is("g"));
        assertThat(found.amount(), is(400d));
        assertThat(found.updatedAt(), is(notNullValue()));
    }

    @Test
    void shouldFindSeveralByPendingId() {
        repository.save(PendingSuggestion.pending("p1"));
        repository.save(PendingSuggestion.pending("p2"));
        repository.save(PendingSuggestion.pending("p3"));

        var found = repository.findAllByPendingIds(List.of("p1", "p3", "missing"));

        assertThat(found.stream().map(PendingSuggestion::pendingId).toList(), containsInAnyOrder("p1", "p3"));
    }

    @Test
    void shouldDeleteByPendingId() {
        repository.save(PendingSuggestion.pending("p1"));

        repository.deleteByPendingId("p1");

        assertThat(repository.findByPendingId("p1"), is(Optional.empty()));
    }
}
