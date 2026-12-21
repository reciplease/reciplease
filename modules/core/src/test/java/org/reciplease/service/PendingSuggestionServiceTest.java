package org.reciplease.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.reciplease.model.PendingPantryItem;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.repository.PendingSuggestionRepository;

@ExtendWith(MockitoExtension.class)
class PendingSuggestionServiceTest {

    private static final byte[] PHOTO = {1, 2, 3};

    @Mock
    PendingSuggestionRepository repository;

    @Mock
    SuggestionJobPort jobPort;

    PendingSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new PendingSuggestionService(repository, Optional.of(jobPort));
    }

    private static PendingPantryItem item(final byte[] expiration, final byte[] measure) {
        return new PendingPantryItem("p1", null, "house-1", null, expiration, measure);
    }

    @Test
    @DisplayName("request stores a pending suggestion and submits the photos")
    void requestSubmits() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(jobPort.submit("p1", PHOTO, null)).thenReturn(true);

        service.request(item(PHOTO, null));

        verify(repository).save(PendingSuggestion.pending("p1"));
        verify(jobPort).submit("p1", PHOTO, null);
    }

    @Test
    @DisplayName("request marks the suggestion failed when the queue rejects the job or throws")
    void requestFailsWhenQueueUnavailable() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(jobPort.submit("p1", PHOTO, PHOTO)).thenThrow(new IllegalStateException("down"));

        service.request(item(PHOTO, PHOTO));

        var saved = ArgumentCaptor.forClass(PendingSuggestion.class);
        verify(repository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(1).status(), is(PendingSuggestion.Status.FAILED));
    }

    @Test
    @DisplayName("request does nothing without photos, when one already exists, or when no queue is configured")
    void requestSkips() {
        service.request(item(null, new byte[0]));
        when(repository.findByPendingId("p1")).thenReturn(Optional.of(PendingSuggestion.pending("p1")));
        service.request(item(PHOTO, null));
        new PendingSuggestionService(repository, Optional.empty()).request(item(PHOTO, null));

        verify(jobPort, never()).submit(any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("complete stores what was read, dropping an unknown unit or a non-positive amount")
    void completeStoresReading() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.of(PendingSuggestion.pending("p1")));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        service.complete("p1", LocalDate.of(2027, 3, 12), "kg", 1.5);
        service.complete("p1", null, "bushel", 2d);
        service.complete("p1", null, "g", 0d);

        var saved = ArgumentCaptor.forClass(PendingSuggestion.class);
        verify(repository, org.mockito.Mockito.times(3)).save(saved.capture());
        var first = saved.getAllValues().get(0);
        assertThat(first.status(), is(PendingSuggestion.Status.READY));
        assertThat(first.expiration(), is(LocalDate.of(2027, 3, 12)));
        assertThat(first.measure(), is("kg"));
        assertThat(first.amount(), is(1.5));
        assertThat(saved.getAllValues().get(1).measure(), is((String) null));
        assertThat(saved.getAllValues().get(2).amount(), is((Double) null));
    }

    @Test
    @DisplayName("complete and fail ignore a pending item that no longer exists")
    void ignoresUnknownPending() {
        when(repository.findByPendingId("gone")).thenReturn(Optional.empty());

        service.complete("gone", null, "g", 1d);
        service.fail("gone");

        verify(repository, never()).save(any());
    }
}
