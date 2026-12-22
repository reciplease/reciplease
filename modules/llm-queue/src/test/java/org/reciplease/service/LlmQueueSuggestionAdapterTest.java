package org.reciplease.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class LlmQueueSuggestionAdapterTest {

    private MockRestServiceServer mockServer;
    private LlmQueueSuggestionAdapter adapter;

    @BeforeEach
    void setUp() {
        final var builder = RestClient.builder().baseUrl("http://queue:8300");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        adapter = new LlmQueueSuggestionAdapter(builder.build(), "tok", "https://app.example/api/llm/callback", "m");
    }

    @Test
    @DisplayName("submits one keyed job with both photos, the callback URL and the extraction schema")
    void submitsAJob() {
        final var expiration = new byte[] {1, 2};
        final var measure = new byte[] {3, 4};
        mockServer
                .expect(requestTo("http://queue:8300/v1/jobs"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer tok"))
                .andExpect(jsonPath("$.key").value("p1"))
                .andExpect(jsonPath("$.priority").value(10))
                .andExpect(jsonPath("$.callback_url").value("https://app.example/api/llm/callback"))
                .andExpect(jsonPath("$.metadata.pendingId").value("p1"))
                .andExpect(jsonPath("$.request.model").value("m"))
                .andExpect(jsonPath("$.request.images[0]").value(Base64.getEncoder().encodeToString(expiration)))
                .andExpect(jsonPath("$.request.images[1]").value(Base64.getEncoder().encodeToString(measure)))
                .andExpect(jsonPath("$.request.format.required[0]").value("expiration"))
                .andRespond(withSuccess("{\"id\":\"j\"}", MediaType.APPLICATION_JSON));

        assertThat(adapter.submit("p1", expiration, measure), is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("sends only the photos that exist")
    void sendsOnlyExistingPhotos() {
        mockServer
                .expect(requestTo("http://queue:8300/v1/jobs"))
                .andExpect(jsonPath("$.request.images.length()").value(1))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Image 1 shows the pack size")))
                .andRespond(withSuccess("{\"id\":\"j\"}", MediaType.APPLICATION_JSON));

        assertThat(adapter.submit("p1", null, new byte[] {3}), is(true));
        mockServer.verify();
    }

    @Test
    @DisplayName("is created by Spring only when the queue URL is configured")
    void isConditionalOnTheUrl() {
        final var runner = new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withUserConfiguration(LlmQueueSuggestionAdapter.class);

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
        mockServer.expect(requestTo("http://queue:8300/v1/jobs")).andRespond(withServerError());

        assertThat(adapter.submit("p1", new byte[] {1}, null), is(false));
    }
}
