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
    @DisplayName("a signed done callback stores the date and measure that were read")
    void storesReading() throws Exception {
        var body = """
                {"status":"done","metadata":{"pendingId":"p1"},
                 "result":{"json":{"expiration":"2027-03-12","measure":{"amount":400,"unit":"g"}}}}""";

        callback(body, sign(body), 204);

        verify(suggestionService).complete("p1", LocalDate.of(2027, 3, 12), "g", 400d);
    }

    @Test
    @DisplayName("nulls and an unparseable date are stored as nothing read")
    void storesNothingRead() throws Exception {
        var body = """
                {"status":"done","metadata":{"pendingId":"p1"},
                 "result":{"json":{"expiration":"soon","measure":null}}}""";

        callback(body, sign(body), 204);

        verify(suggestionService).complete("p1", null, null, null);
    }

    @Test
    @DisplayName("a failed or cancelled job marks the suggestion failed")
    void failedJob() throws Exception {
        var body = "{\"status\":\"failed\",\"metadata\":{\"pendingId\":\"p1\"},\"result\":null}";

        callback(body, sign(body), 204);

        verify(suggestionService).fail("p1");
    }

    @Test
    @DisplayName("a missing or wrong signature is rejected and nothing is stored")
    void rejectsBadSignature() throws Exception {
        var body = "{\"status\":\"done\",\"metadata\":{\"pendingId\":\"p1\"}}";

        callback(body, "sha256=00", 401);
        callback(body, "", 401);

        verify(suggestionService, never()).complete(any(), any(), any(), any());
    }
}
