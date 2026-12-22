package org.reciplease.service;

import java.util.ArrayList;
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

    private final RestClient restClient;
    private final String token;
    private final String callbackUrl;
    private final String model;

    @Autowired
    public LlmQueueSuggestionAdapter(
            @Value("${reciplease.llm-queue.url}") final String url,
            @Value("${reciplease.llm-queue.token}") final String token,
            @Value("${reciplease.llm-queue.callback-url}") final String callbackUrl,
            @Value("${reciplease.llm-queue.model:qwen4:35b-a3b-nvfp4}") final String model) {
        this(RestClient.builder().baseUrl(url).build(), token, callbackUrl, model);
    }

    LlmQueueSuggestionAdapter(
            final RestClient restClient, final String token, final String callbackUrl, final String model) {
        this.restClient = restClient;
        this.token = token;
        this.callbackUrl = callbackUrl;
        this.model = model;
    }

    @Override
    public boolean submit(final String pendingId, final byte[] expirationImage, final byte[] measureImage) {
        final var images = new ArrayList<String>();
        final var prompt = new StringBuilder(
                "You are reading photos of a single grocery product. Reply with JSON only and never guess.\n");
        if (present(expirationImage)) {
            images.add(encode(expirationImage));
            prompt.append("Image %d shows the printed best before or use by date.\n".formatted(images.size()));
        }
        if (present(measureImage)) {
            images.add(encode(measureImage));
            prompt.append("Image %d shows the pack size or weight.\n".formatted(images.size()));
        }
        prompt.append("expiration: the date as YYYY-MM-DD (the last day of the month when only a month and year "
                + "are printed), or null if no date is legible.\n"
                + "measure: the amount printed for the whole pack and its unit, or null if not legible.");
        final var job = Map.of(
                "key", pendingId,
                "priority", PRIORITY,
                "max_attempts", MAX_ATTEMPTS,
                "callback_url", callbackUrl,
                "metadata", Map.of("pendingId", pendingId),
                "request",
                Map.of(
                        "model", model,
                        "prompt", prompt.toString(),
                        "images", images,
                        "format", schema(),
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

    static Map<String, Object> schema() {
        final List<String> units = Measure.all().stream().map(Measure::getMeasureId).toList();
        final var measure = Map.of(
                "type", "object",
                "required", List.of("amount", "unit"),
                "additionalProperties", false,
                "properties",
                        Map.of(
                                "amount", Map.of("type", "number"),
                                "unit", Map.of("enum", units)));
        final var date = Map.of("type", "string", "pattern", "^\\d{4}-\\d{2}-\\d{2}$");
        final var nullType = Map.of("type", "null");
        return Map.of(
                "type", "object",
                "required", List.of("expiration", "measure"),
                "additionalProperties", false,
                "properties",
                        Map.of(
                                "expiration", Map.of("anyOf", List.of(date, nullType)),
                                "measure", Map.of("anyOf", List.of(measure, nullType))));
    }

    private static boolean present(final byte[] image) {
        return image != null && image.length > 0;
    }

    private static String encode(final byte[] image) {
        return Base64.getEncoder().encodeToString(image);
    }
}
