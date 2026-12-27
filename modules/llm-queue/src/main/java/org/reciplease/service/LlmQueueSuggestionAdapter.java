package org.reciplease.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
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
            + "date on a grocery product. Reply with that date as YYYY-MM-DD. If only a month and year are printed "
            + "(like 'JUN 2028'), use the last day of that month. If no year is printed, use the next occurrence of "
            + "that day and month on or after today. Use null if no date is legible.";
    private static final String MEASURE_PROMPT = "What net weight, volume or item count is printed on this pack? "
            + "Give the quantity as printed, for example '400g', '1.5 litres', '8 crumpets' or '226g (2x113g)'. "
            + "If no weight, volume or count is printed, the product is a single item: answer '1 item'.";

    private static final String BARCODE_PROMPT = "This is a photo of a product barcode. Reply with the number "
            + "printed under the bars: every digit, including any small ones at either side. Use null if the digits "
            + "are not legible.";
    private static final String PRODUCT_PROMPT = "Identify this grocery product from the photos of its packaging "
            + "and any details given below. name: what a recipe would call this ingredient, in lowercase, without "
            + "brand, pack size or marketing words, keeping the variety that matters when cooking (for example "
            + "'cherry tomatoes', 'semi-skimmed milk', 'smoked paprika'). brand: the brand or shop own-label as "
            + "written on the pack, for example 'Heinz' or 'Sainsbury's'. Use null for anything you cannot tell; "
            + "do not guess.";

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
    public boolean submit(
            final String pendingId, final byte[] expirationImage, final byte[] measureImage, final String productHint) {
        final var today = LocalDate.now(clock);
        return (!present(expirationImage)
                        || post(
                                pendingId,
                                "expiration",
                                withHint(EXPIRATION_PROMPT.formatted(today), productHint),
                                List.of(expirationImage),
                                expirationSchema()))
                && (!present(measureImage)
                        || post(
                                pendingId,
                                "measure",
                                withHint(MEASURE_PROMPT, productHint),
                                List.of(measureImage),
                                quantitySchema()));
    }

    @Override
    public boolean submitBarcode(final String pendingId, final byte[] barcodeImage) {
        return post(pendingId, "barcode", BARCODE_PROMPT, List.of(barcodeImage), barcodeSchema());
    }

    @Override
    public boolean submitProduct(final String pendingId, final List<byte[]> packImages, final String productHint) {
        final var prompt = productHint == null || productHint.isBlank()
                ? PRODUCT_PROMPT
                : PRODUCT_PROMPT + "\nA product database entry for its barcode says: " + productHint + ".";
        return post(pendingId, "product", prompt, packImages, productSchema());
    }

    private static String withHint(final String prompt, final String productHint) {
        if (productHint == null || productHint.isBlank()) {
            return prompt;
        }
        return prompt + "\nThe barcode identifies this product as: " + productHint
                + ". Use that only to help interpret the photo; the photo wins if they disagree.";
    }

    private boolean post(
            final String pendingId,
            final String field,
            final String prompt,
            final List<byte[]> images,
            final Map<String, Object> format) {
        final var job = Map.of(
                "key",
                pendingId + ":" + field + ":" + clock.millis(),
                "priority",
                PRIORITY,
                "max_attempts",
                MAX_ATTEMPTS,
                "callback_url",
                callbackUrl,
                "metadata",
                Map.of("pendingId", pendingId, "field", field),
                "request",
                Map.of(
                        "model",
                        model,
                        "prompt",
                        prompt,
                        "images",
                        images.stream().map(Base64.getEncoder()::encodeToString).toList(),
                        "format",
                        format,
                        "options",
                        Map.of("num_ctx", 8192),
                        "think",
                        false,
                        "keep_alive",
                        "10m",
                        "timeout",
                        300));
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

    static Map<String, Object> expirationSchema() {
        final var date = Map.of("type", "string", "pattern", "^\\d{4}-\\d{2}-\\d{2}$");
        return objectWith("expiration", Map.of("anyOf", List.of(date, Map.of("type", "null"))));
    }

    static Map<String, Object> barcodeSchema() {
        return objectWith("barcode", nullableString());
    }

    static Map<String, Object> productSchema() {
        return Map.of(
                "type",
                "object",
                "required",
                List.of("name", "brand"),
                "additionalProperties",
                false,
                "properties",
                Map.of("name", nullableString(), "brand", nullableString()));
    }

    private static Map<String, Object> nullableString() {
        return Map.of("anyOf", List.of(Map.of("type", "string"), Map.of("type", "null")));
    }

    static Map<String, Object> quantitySchema() {
        return objectWith("quantity", Map.of("type", "string"));
    }

    private static Map<String, Object> objectWith(final String property, final Map<String, Object> propertySchema) {
        return Map.of(
                "type",
                "object",
                "required",
                List.of(property),
                "additionalProperties",
                false,
                "properties",
                Map.of(property, propertySchema));
    }

    private static boolean present(final byte[] image) {
        return image != null && image.length > 0;
    }
}
