package org.reciplease.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.reciplease.model.FoodCatalogEntry;
import org.reciplease.model.PantryItem;
import org.reciplease.model.PendingPantryItem;
import org.reciplease.model.PendingSuggestion;
import org.reciplease.model.PendingSuggestion.Field;
import org.reciplease.model.PendingSuggestion.Status;
import org.reciplease.repository.PantryRepository;
import org.reciplease.repository.PendingPantryRepository;
import org.reciplease.repository.PendingSuggestionRepository;

@ExtendWith(MockitoExtension.class)
class PendingSuggestionServiceTest {

    private static final byte[] PHOTO = {1, 2, 3};

    @Mock
    PendingSuggestionRepository repository;

    @Mock
    SuggestionJobPort jobPort;

    @Mock
    FoodCatalogPort foodCatalog;

    @Mock
    PendingPantryRepository pendingRepository;

    @Mock
    PantryRepository pantryRepository;

    PendingSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new PendingSuggestionService(
                repository, Optional.of(jobPort), foodCatalog, pendingRepository, pantryRepository);
    }

    private static final String BARCODE = "5000157024671";

    private static PendingPantryItem scanned(final String barcode, final byte[] barcodeImage, final byte[] measure) {
        return new PendingPantryItem("p1", null, "house-1", barcodeImage, barcode, null, measure, null, null, null);
    }

    private void stubNewRequest() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(jobPort.submit(any(), any(), any(), any())).thenReturn(true);
    }

    @Test
    @DisplayName("an unscanned barcode photo is read first, with the name and brand still to come")
    void asksForBarcodeThenProduct() {
        stubNewRequest();
        when(jobPort.submitBarcode("p1", PHOTO)).thenReturn(true);

        service.request(scanned(null, PHOTO, null));

        verify(repository).save(PendingSuggestion.pending("p1", Set.of(Field.BARCODE, Field.PRODUCT)));
        verify(jobPort, never()).submitProduct(any(), any(), any());
    }

    @Test
    @DisplayName("a live-scanned barcode goes straight to picking the name and brand, with the catalogue entry")
    void asksForProductWithHint() {
        stubNewRequest();
        when(foodCatalog.lookupByBarcode(BARCODE))
                .thenReturn(Optional.of(new FoodCatalogEntry(BARCODE, "Tomato Ketchup", "Heinz", null, "460 g")));
        when(jobPort.submitProduct("p1", List.of(), "Tomato Ketchup (Heinz), pack size 460 g"))
                .thenReturn(true);

        service.request(scanned(BARCODE, null, null));

        verify(repository).save(PendingSuggestion.pending("p1", Set.of(Field.PRODUCT)));
        verify(jobPort).submitProduct("p1", List.of(), "Tomato Ketchup (Heinz), pack size 460 g");
    }

    @Test
    @DisplayName("a barcode already in the pantry is not renamed by the model")
    void keepsPantryName() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(pantryRepository.findByBarcode("house-1", BARCODE)).thenReturn(List.of(mock(PantryItem.class)));

        service.request(scanned(BARCODE, null, null));

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("a read barcode is stored and then used to pick the name and brand")
    void readBarcodeStartsProductJob() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.BARCODE, Field.PRODUCT)));
        when(pendingRepository.findById("p1")).thenReturn(Optional.of(scanned(null, PHOTO, null)));
        when(foodCatalog.lookupByBarcode(BARCODE))
                .thenReturn(Optional.of(new FoodCatalogEntry(BARCODE, "Tomato Ketchup", null, null)));
        when(jobPort.submitProduct("p1", List.of(PHOTO), "Tomato Ketchup")).thenReturn(true);

        service.completeBarcode("p1", "5 000157 024671");

        var saved = savedSuggestion();
        assertThat(saved.barcode(), is(BARCODE));
        assertThat(saved.status(), is(Status.PENDING));
        assertThat(saved.awaiting(), is(Set.of(Field.PRODUCT)));
        verify(jobPort).submitProduct("p1", List.of(PHOTO), "Tomato Ketchup");
    }

    @Test
    @DisplayName("a barcode that could not be read still lets the photos name the product")
    void failedBarcodeStillNamesProduct() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.BARCODE, Field.PRODUCT)));
        when(pendingRepository.findById("p1")).thenReturn(Optional.of(scanned(null, PHOTO, null)));
        when(jobPort.submitProduct("p1", List.of(PHOTO), null)).thenReturn(true);

        service.fail("p1", Field.BARCODE);

        verify(jobPort).submitProduct("p1", List.of(PHOTO), null);
    }

    @Test
    @DisplayName("if the name job cannot be queued the suggestion stops waiting for it")
    void unqueuedProductJobDoesNotBlock() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.BARCODE, Field.PRODUCT)));
        when(pendingRepository.findById("p1")).thenReturn(Optional.of(scanned(null, PHOTO, null)));
        when(jobPort.submitProduct("p1", List.of(PHOTO), null)).thenReturn(false);

        service.completeBarcode("p1", null);

        var saved = ArgumentCaptor.forClass(PendingSuggestion.class);
        verify(repository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(1).status(), is(Status.READY));
    }

    @Test
    @DisplayName("the word null, which the model sometimes writes instead of a null, is nothing")
    void ignoresSpelledOutNull() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.PRODUCT)));

        service.completeProduct("p1", "bananas", "null");

        assertThat(savedSuggestion().brand(), is((String) null));
    }

    @Test
    @DisplayName("the picked name and brand are stored, blanks counting as nothing")
    void storesNameAndBrand() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.PRODUCT)));

        service.completeProduct("p1", " tomato ketchup ", "  ");

        var saved = savedSuggestion();
        assertThat(saved.status(), is(Status.READY));
        assertThat(saved.name(), is("tomato ketchup"));
        assertThat(saved.brand(), is((String) null));
    }

    private static PendingPantryItem item(final byte[] expiration, final byte[] measure) {
        return new PendingPantryItem("p1", null, "house-1", null, expiration, measure);
    }

    private void stubExisting(final PendingSuggestion suggestion) {
        when(repository.findByPendingId("p1")).thenReturn(Optional.of(suggestion));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    private PendingSuggestion savedSuggestion() {
        var saved = ArgumentCaptor.forClass(PendingSuggestion.class);
        verify(repository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    @DisplayName("request records which photos it is waiting on and submits them")
    void requestSubmits() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(jobPort.submit("p1", PHOTO, null, null)).thenReturn(true);

        service.request(item(PHOTO, null));

        verify(repository).save(PendingSuggestion.pending("p1", Set.of(Field.EXPIRATION)));
        verify(jobPort).submit("p1", PHOTO, null, null);
    }

    @Test
    @DisplayName("request tells the model what the barcode says the product is")
    void requestPassesProductHint() {
        var withBarcode =
                new PendingPantryItem("p1", null, "house-1", null, "5000157143365", PHOTO, null, null, null, null);
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(foodCatalog.lookupByBarcode("5000157143365"))
                .thenReturn(Optional.of(
                        new FoodCatalogEntry("5000157143365", "Mayo Ketchup Sauce", "Heinz", null, "425 g")));
        when(jobPort.submit("p1", PHOTO, null, "Mayo Ketchup Sauce (Heinz), pack size 425 g"))
                .thenReturn(true);
        when(jobPort.submitProduct("p1", List.of(), "Mayo Ketchup Sauce (Heinz), pack size 425 g"))
                .thenReturn(true);

        service.request(withBarcode);

        verify(jobPort).submit("p1", PHOTO, null, "Mayo Ketchup Sauce (Heinz), pack size 425 g");
    }

    @Test
    @DisplayName("request marks the suggestion failed when the queue rejects the job or throws")
    void requestFailsWhenQueueUnavailable() {
        when(repository.findByPendingId("p1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(jobPort.submit("p1", PHOTO, PHOTO, null)).thenThrow(new IllegalStateException("down"));

        service.request(item(PHOTO, PHOTO));

        var saved = ArgumentCaptor.forClass(PendingSuggestion.class);
        verify(repository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(1).status(), is(Status.FAILED));
    }

    @Test
    @DisplayName("request retries a failed suggestion but skips photoless items, live suggestions and no queue")
    void requestSkips() {
        service.request(item(null, new byte[0]));
        when(repository.findByPendingId("p1"))
                .thenReturn(Optional.of(PendingSuggestion.pending("p1", Set.of(Field.MEASURE))));
        service.request(item(PHOTO, null));
        new PendingSuggestionService(repository, Optional.empty(), foodCatalog, pendingRepository, pantryRepository)
                .request(item(PHOTO, null));

        verify(jobPort, never()).submit(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("a suggestion is ready only once every photographed field has been answered")
    void readyWhenAllFieldsAnswered() {
        var both = PendingSuggestion.pending("p1", Set.of(Field.EXPIRATION, Field.MEASURE));
        stubExisting(both);

        service.completeExpiration("p1", LocalDate.of(2027, 3, 12));

        var afterFirst = savedSuggestion();
        assertThat(afterFirst.status(), is(Status.PENDING));
        assertThat(afterFirst.expiration(), is(LocalDate.of(2027, 3, 12)));
        assertThat(afterFirst.awaiting(), is(Set.of(Field.MEASURE)));
    }

    @Test
    @DisplayName("the last answer makes it ready; an unknown unit or non-positive amount is dropped")
    void lastAnswerCompletes() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.MEASURE)).withExpiration(null));
        service.completeMeasure("p1", "kg", 1.5);

        var ready = savedSuggestion();
        assertThat(ready.status(), is(Status.READY));
        assertThat(ready.measure(), is("kg"));
        assertThat(ready.amount(), is(1.5));
    }

    @Test
    @DisplayName("'1 item', as the model answers when no quantity is printed, is stored as one item")
    void singleItem() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.MEASURE)));
        service.completeQuantity("p1", "1 item");

        var ready = savedSuggestion();
        assertThat(ready.measure(), is("item"));
        assertThat(ready.amount(), is(1d));
    }

    @Test
    @DisplayName("an unrecognised unit is stored as nothing read")
    void unknownUnitDropped() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.MEASURE)));
        service.completeMeasure("p1", "bushel", 2d);

        var ready = savedSuggestion();
        assertThat(ready.status(), is(Status.READY));
        assertThat(ready.measure(), is((String) null));
        assertThat(ready.amount(), is((Double) null));
    }

    @Test
    @DisplayName("a printed quantity is parsed into a measure and amount; unreadable text stores nothing")
    void quantityIsParsed() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.MEASURE)));
        service.completeQuantity("p1", "226g (2x113g)");

        var ready = savedSuggestion();
        assertThat(ready.measure(), is("item"));
        assertThat(ready.amount(), is(2d));
    }

    @Test
    @DisplayName("a failed field stops being awaited without blocking the other")
    void failedFieldDoesNotBlock() {
        stubExisting(PendingSuggestion.pending("p1", Set.of(Field.MEASURE)));
        service.fail("p1", Field.MEASURE);

        assertThat(savedSuggestion().status(), is(Status.READY));
    }

    @Test
    @DisplayName("answers for a pending item that no longer exists are ignored")
    void ignoresUnknownPending() {
        when(repository.findByPendingId("gone")).thenReturn(Optional.empty());

        service.completeExpiration("gone", null);
        service.completeMeasure("gone", "g", 1d);
        service.fail("gone", Field.MEASURE);

        verify(repository, never()).save(any());
    }
}
