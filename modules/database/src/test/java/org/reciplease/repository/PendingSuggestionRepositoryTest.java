package org.reciplease.repository;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.reciplease.configuration.MongoAuditingConfig;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.model.PendingSuggestion.Field;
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
        repository.save(PendingSuggestion.pending("p1", Set.of(Field.EXPIRATION, Field.MEASURE))
                .withExpiration(LocalDate.of(2027, 3, 12))
                .withMeasure("g", 400d));

        var found = repository.findByPendingId("p1").orElseThrow();

        assertThat(found.status(), is(PendingSuggestion.Status.READY));
        assertThat(found.awaiting(), is(Set.<Field>of()));
        assertThat(found.expiration(), is(LocalDate.of(2027, 3, 12)));
        assertThat(found.measure(), is("g"));
        assertThat(found.amount(), is(400d));
        assertThat(found.updatedAt(), is(notNullValue()));
    }

    @Test
    void shouldKeepTheReadBarcodeNameAndBrand() {
        repository.save(PendingSuggestion.pending("p1", Set.of(Field.BARCODE, Field.PRODUCT))
                .withBarcode("5000157024671")
                .withProduct("tomato ketchup", "Heinz"));

        var found = repository.findByPendingId("p1").orElseThrow();

        assertThat(found.barcode(), is("5000157024671"));
        assertThat(found.name(), is("tomato ketchup"));
        assertThat(found.brand(), is("Heinz"));
        assertThat(found.status(), is(PendingSuggestion.Status.READY));
    }

    @Test
    void shouldFindSeveralByPendingId() {
        repository.save(PendingSuggestion.pending("p1", Set.of()));
        repository.save(PendingSuggestion.pending("p2", Set.of()));
        repository.save(PendingSuggestion.pending("p3", Set.of()));

        var found = repository.findAllByPendingIds(List.of("p1", "p3", "missing"));

        assertThat(found.stream().map(PendingSuggestion::pendingId).toList(), containsInAnyOrder("p1", "p3"));
    }

    @Test
    void shouldDeleteByPendingId() {
        repository.save(PendingSuggestion.pending("p1", Set.of()));

        repository.deleteByPendingId("p1");

        assertThat(repository.findByPendingId("p1"), is(Optional.empty()));
    }
}
