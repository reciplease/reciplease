package org.reciplease.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.reciplease.model.Measure;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
@ConditionalOnProperty("reciplease.llm-queue.url")
public class LlmQueueSuggestionAdapter implements SuggestionJobPort {

    private static final int PRIORITY = 10;
    private static final int MAX_ATTEMPTS = 3;
    private static final String EXPIRATION_PROMPT = "Today is %s. This is a photo of the printed best before or use by "
            + "date on a grocery product. Reply with that date as YYYY-MM-DD. If no year is printed, use the next "
            + "occurrence of that day and month on or after today. Use null if no date is legible.";
    private static final String MEASURE_PROMPT = "This is a photo of a grocery pack. Read the size of ONE item and how "
            + "many items the pack holds. Examples: '400g' is amount 400, unit g, count 1; '226g (2x113g)' is "
            + "amount 113, unit g, count 2; '1.5 litres' is amount 1.5, unit l, count 1; '8 crumpets' is amount 8, "
            + "unit item, count 1. count is 1 unless the pack states several separate items. Use null if no quantity "
            + "is visible.";

    private final RestClient restClient;
    private final String token;
    private final String callbackUrl;
    private final String model;
    private final Clock clock;

    @Autowired
    public LlmQueueSuggestionAdapter(
            @Value("${reciplease.llm-queue.url}") final String url,
            @Value("${reciplease.llm-queue.token}") final String token,
            @Value("${reciplease.llm-queue.callback-url}") final String callbackUrl,
            @Value("${reciplease.llm-queue.model:qwen4:35b-a3b-nvfp4}") final String model) {
        this(RestClient.builder().baseUrl(url).build(), token, callbackUrl, model, Clock.systemDefaultZone());
    }

    LlmQueueSuggestionAdapter(
            final RestClient restClient,
            final String token,
            final String callbackUrl,
            final String model,
            final Clock clock) {
        this.restClient = restClient;
        this.token = token;
        this.callbackUrl = callbackUrl;
        this.model = model;
        this.clock = clock;
    }

    @Override
    public boolean submit(final String pendingId, final byte[] expirationImage, final byte[] measureImage) {
        final var today = LocalDate.now(clock);
        return (!present(expirationImage)
                        || post(
                                pendingId,
                                "expiration",
                                EXPIRATION_PROMPT.formatted(today),
                                expirationImage,
                                dateSchema()))
                && (!present(measureImage)
                        || post(pendingId, "measure", MEASURE_PROMPT, measureImage, measureSchema()));
    }

    private boolean post(
            final String pendingId,
            final String field,
            final String prompt,
            final byte[] image,
            final Map<String, Object> fieldSchema) {
        final var job = Map.of(
                "key", pendingId + ":" + field,
                "priority", PRIORITY,
                "max_attempts", MAX_ATTEMPTS,
                "callback_url", callbackUrl,
                "metadata", Map.of("pendingId", pendingId, "field", field),
                "request",
                Map.of(
                        "model", model,
                        "prompt", prompt,
                        "images", List.of(Base64.getEncoder().encodeToString(image)),
                        "format", schema(field, fieldSchema),
                        "options", Map.of("num_ctx", 8192),
                        "think", false,
                        "keep_alive", "10m",
                        "timeout", 300));
        try {
            restClient
                    .post()
                    .uri("/v1/jobs")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .body(job)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (final RestClientException e) {
            return false;
        }
    }

    static Map<String, Object> schema(final String field, final Map<String, Object> fieldSchema) {
        return Map.of(
                "type", "object",
                "required", List.of(field),
                "additionalProperties", false,
                "properties", Map.of(field, Map.of("anyOf", List.of(fieldSchema, Map.of("type", "null")))));
    }

    static Map<String, Object> dateSchema() {
        return Map.of("type", "string", "pattern", "^\\d{4}-\\d{2}-\\d{2}$");
    }

    static Map<String, Object> measureSchema() {
        final List<String> units = Measure.all().stream().map(Measure::getMeasureId).toList();
        return Map.of(
                "type", "object",
                "required", List.of("amount", "unit", "count"),
                "additionalProperties", false,
                "properties",
                        Map.of(
                                "amount", Map.of("type", "number"),
                                "unit", Map.of("enum", units),
                                "count", Map.of("type", "integer", "minimum", 1)));
    }

    private static boolean present(final byte[] image) {
        return image != null && image.length > 0;
    }
}
