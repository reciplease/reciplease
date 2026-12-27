package org.reciplease.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.reciplease.model.PendingSuggestion.Field;
import org.reciplease.service.PendingSuggestionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LlmCallbackController.class)
@TestPropertySource(properties = "reciplease.llm-queue.token=secret")
class LlmCallbackControllerTest {

    @MockitoBean
    PendingSuggestionService suggestionService;

    @Autowired
    MockMvc mockMvc;

    private static String sign(final String body) throws Exception {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    private void callback(final String body, final String signature, final int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/llm/callback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-LLMQ-Signature", signature)
                        .content(body))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    @DisplayName("a signed expiration callback stores the date that was read")
    void storesExpiration() throws Exception {
        var body = """
                {"status":"done","metadata":{"pendingId":"p1","field":"expiration"},
                 "result":{"json":{"expiration":"2027-03-12"}}}""";

        callback(body, sign(body), 204);

        verify(suggestionService).completeExpiration("p1", LocalDate.of(2027, 3, 12));
    }

    @Test
    @DisplayName("a signed measure callback stores the unit and amount")
    void storesMeasure() throws Exception {
        var body = """
                {"status":"done","metadata":{"pendingId":"p1","field":"measure"},
                 "result":{"json":{"quantity":"485g"}}}""";

        callback(body, sign(body), 204);

        verify(suggestionService).completeQuantity("p1", "485g");
    }

    @Test
    @DisplayName("signed barcode and product callbacks store the digits, name and brand")
    void storesBarcodeAndProduct() throws Exception {
        var barcode = """
                {"status":"done","metadata":{"pendingId":"p1","field":"barcode"},
                 "result":{"json":{"barcode":"5000157024671"}}}""";
        var product = """
                {"status":"done","metadata":{"pendingId":"p1","field":"product"},
                 "result":{"json":{"name":"tomato ketchup","brand":null}}}""";

        callback(barcode, sign(barcode), 204);
        callback(product, sign(product), 204);

        verify(suggestionService).completeBarcode("p1", "5000157024671");
        verify(suggestionService).completeProduct("p1", "tomato ketchup", null);
    }

    @Test
    @DisplayName("nulls and an unparseable date are stored as nothing read")
    void storesNothingRead() throws Exception {
        var date = """
                {"status":"done","metadata":{"pendingId":"p1","field":"expiration"},
                 "result":{"json":{"expiration":"soon"}}}""";
        var measure = """
                {"status":"done","metadata":{"pendingId":"p1","field":"measure"},
                 "result":{"json":{"quantity":""}}}""";

        callback(date, sign(date), 204);
        callback(measure, sign(measure), 204);

        verify(suggestionService).completeExpiration("p1", null);
        verify(suggestionService).completeQuantity("p1", "");
    }

    @Test
    @DisplayName("a failed or cancelled job stops that field being awaited")
    void failedJob() throws Exception {
        var body = "{\"status\":\"failed\",\"metadata\":{\"pendingId\":\"p1\",\"field\":\"measure\"},\"result\":null}";

        callback(body, sign(body), 204);

        verify(suggestionService).fail("p1", Field.MEASURE);
    }

    @Test
    @DisplayName("a callback without a known field is a bad request")
    void unknownField() throws Exception {
        var body = "{\"status\":\"done\",\"metadata\":{\"pendingId\":\"p1\"}}";

        callback(body, sign(body), 400);
    }

    @Test
    @DisplayName("a missing or wrong signature is rejected and nothing is stored")
    void rejectsBadSignature() throws Exception {
        var body = "{\"status\":\"done\",\"metadata\":{\"pendingId\":\"p1\",\"field\":\"measure\"}}";

        callback(body, "sha256=00", 401);
        callback(body, "", 401);

        verify(suggestionService, never()).completeQuantity(any(), any());
    }
}
