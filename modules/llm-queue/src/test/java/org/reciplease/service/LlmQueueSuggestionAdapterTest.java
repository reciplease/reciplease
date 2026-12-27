package org.reciplease.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class LlmQueueSuggestionAdapterTest {

    private static final String JOBS = "http://queue:8300/v1/jobs";

    private MockRestServiceServer mockServer;
    private LlmQueueSuggestionAdapter adapter;

    @BeforeEach
    void setUp() {
        final var builder = RestClient.builder().baseUrl("http://queue:8300");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        final var clock = Clock.fixed(Instant.parse("2026-12-22T09:00:00Z"), ZoneOffset.UTC);
        adapter = new LlmQueueSuggestionAdapter(
                builder.build(), "tok", "https://app.example/api/llm/callback", "m", clock);
    }

    @Test
    @DisplayName("submits one job per photo, each keyed by item and field, with its own photo and schema")
    void submitsOneJobPerPhoto() {
        final var expiration = new byte[] {1, 2};
        final var measure = new byte[] {3, 4};
        mockServer
                .expect(requestTo(JOBS))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer tok"))
                .andExpect(jsonPath("$.key").value(startsWith("p1:expiration:")))
                .andExpect(jsonPath("$.priority").value(10))
                .andExpect(jsonPath("$.callback_url").value("https://app.example/api/llm/callback"))
                .andExpect(jsonPath("$.metadata.pendingId").value("p1"))
                .andExpect(jsonPath("$.metadata.field").value("expiration"))
                .andExpect(jsonPath("$.request.model").value("m"))
                .andExpect(jsonPath("$.request.images.length()").value(1))
                .andExpect(jsonPath("$.request.images[0]")
                        .value(Base64.getEncoder().encodeToString(expiration)))
                .andExpect(jsonPath("$.request.format.required[0]").value("expiration"))
                .andExpect(content().string(containsString("Today is 2026-12-22")))
                .andRespond(withSuccess("{\"id\":\"j1\"}", MediaType.APPLICATION_JSON));
        mockServer
                .expect(requestTo(JOBS))
                .andExpect(jsonPath("$.key").value(startsWith("p1:measure:")))
                .andExpect(jsonPath("$.metadata.field").value("measure"))
                .andExpect(jsonPath("$.request.images[0]")
                        .value(Base64.getEncoder().encodeToString(measure)))
                .andExpect(jsonPath("$.request.format.required[0]").value("quantity"))
                .andExpect(content().string(containsString("226g (2x113g)")))
                .andRespond(withSuccess("{\"id\":\"j2\"}", MediaType.APPLICATION_JSON));

        assertThat(adapter.submit("p1", expiration, measure, null), is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("sends only the photos that exist")
    void sendsOnlyExistingPhotos() {
        mockServer
                .expect(requestTo(JOBS))
                .andExpect(jsonPath("$.key").value(startsWith("p1:measure:")))
                .andRespond(withSuccess("{\"id\":\"j\"}", MediaType.APPLICATION_JSON));

        assertThat(adapter.submit("p1", null, new byte[] {3}, null), is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("includes what the barcode says about the product in the prompt")
    void includesProductHint() {
        mockServer
                .expect(requestTo(JOBS))
                .andExpect(content().string(containsString("Heinz Mayo Ketchup, pack size 425 g")))
                .andRespond(withSuccess("{\"id\":\"j\"}", MediaType.APPLICATION_JSON));

        assertThat(adapter.submit("p1", new byte[] {1}, null, "Heinz Mayo Ketchup, pack size 425 g"), is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("asks for the digits under a barcode")
    void submitsBarcodeJob() {
        mockServer
                .expect(requestTo(JOBS))
                .andExpect(jsonPath("$.key").value(startsWith("p1:barcode:")))
                .andExpect(jsonPath("$.metadata.field").value("barcode"))
                .andExpect(jsonPath("$.request.images.length()").value(1))
                .andExpect(jsonPath("$.request.format.required[0]").value("barcode"))
                .andRespond(withSuccess("{\"id\":\"j\"}", MediaType.APPLICATION_JSON));

        assertThat(adapter.submitBarcode("p1", new byte[] {1}), is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("asks for a name and brand from every pack photo and the catalogue entry")
    void submitsProductJob() {
        mockServer
                .expect(requestTo(JOBS))
                .andExpect(jsonPath("$.key").value(startsWith("p1:product:")))
                .andExpect(jsonPath("$.metadata.field").value("product"))
                .andExpect(jsonPath("$.request.images.length()").value(2))
                .andExpect(jsonPath("$.request.format.required[0]").value("name"))
                .andExpect(jsonPath("$.request.format.required[1]").value("brand"))
                .andExpect(content().string(containsString("Tomato Ketchup (Heinz)")))
                .andRespond(withSuccess("{\"id\":\"j\"}", MediaType.APPLICATION_JSON));

        assertThat(
                adapter.submitProduct("p1", List.of(new byte[] {1}, new byte[] {2}), "Tomato Ketchup (Heinz)"),
                is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("is created by Spring only when the queue URL is configured")
    void isConditionalOnTheUrl() {
        final var runner = new ApplicationContextRunner().withUserConfiguration(LlmQueueSuggestionAdapter.class);

        runner.run(context -> assertThat(context.containsBean("llmQueueSuggestionAdapter"), is(false)));
        runner.withPropertyValues(
                        "reciplease.llm-queue.url=http://queue:8300",
                        "reciplease.llm-queue.token=tok",
                        "reciplease.llm-queue.callback-url=https://app.example/cb")
                .run(context -> assertThat(context.containsBean("llmQueueSuggestionAdapter"), is(true)));
    }

    @Test
    @DisplayName("reports false when the queue is unavailable")
    void reportsFailure() {
        mockServer.expect(requestTo(JOBS)).andRespond(withServerError());

        assertThat(adapter.submit("p1", new byte[] {1}, null, null), is(false));
    }
}
