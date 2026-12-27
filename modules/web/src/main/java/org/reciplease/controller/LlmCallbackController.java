package org.reciplease.controller;

import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.reciplease.model.PendingSuggestion.Field;
import org.reciplease.service.PendingSuggestionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("api/llm")
@Hidden
public class LlmCallbackController {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String SIGNATURE_PREFIX = "sha256=";

    private final PendingSuggestionService suggestionService;
    private final ObjectMapper objectMapper;
    private final String token;

    public LlmCallbackController(
            final PendingSuggestionService suggestionService,
            final ObjectMapper objectMapper,
            @Value("${reciplease.llm-queue.token:}") final String token) {
        this.suggestionService = suggestionService;
        this.objectMapper = objectMapper;
        this.token = token;
    }

    @PostMapping("callback")
    public ResponseEntity<Void> callback(
            @RequestHeader(value = "X-LLMQ-Signature", defaultValue = "") final String signature,
            @RequestBody final byte[] body) {
        if (token.isBlank()) {
            return ResponseEntity.status(503).build();
        }
        if (!validSignature(signature, body)) {
            return ResponseEntity.status(401).build();
        }
        final var job = objectMapper.readTree(body);
        final var pendingId = job.path("metadata").path("pendingId").asString(null);
        final var field = parseField(job.path("metadata").path("field").asString(""));
        if (pendingId == null || field == null) {
            return ResponseEntity.badRequest().build();
        }
        final var extracted = job.path("result").path("json");
        if (!"done".equals(job.path("status").asString("")) || !extracted.isObject()) {
            suggestionService.fail(pendingId, field);
            return ResponseEntity.noContent().build();
        }
        switch (field) {
            case EXPIRATION -> suggestionService.completeExpiration(pendingId, parseDate(extracted.path("expiration")));
            case MEASURE ->
                suggestionService.completeQuantity(
                        pendingId, extracted.path("quantity").asString(""));
            case BARCODE -> suggestionService.completeBarcode(pendingId, text(extracted.path("barcode")));
            case PRODUCT ->
                suggestionService.completeProduct(
                        pendingId, text(extracted.path("name")), text(extracted.path("brand")));
        }
        return ResponseEntity.noContent().build();
    }

    private static String text(final JsonNode node) {
        return node.isString() ? node.asString() : null;
    }

    private boolean validSignature(final String signature, final byte[] body) {
        if (!signature.startsWith(SIGNATURE_PREFIX)) {
            return false;
        }
        final var expected = hmac(body);
        final var presented = signature.substring(SIGNATURE_PREFIX.length());
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), presented.getBytes(StandardCharsets.UTF_8));
    }

    private String hmac(final byte[] body) {
        try {
            final var mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(token.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (final NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field parseField(final String name) {
        for (final var field : Field.values()) {
            if (field.name().equalsIgnoreCase(name)) {
                return field;
            }
        }
        return null;
    }

    private static LocalDate parseDate(final JsonNode node) {
        if (!node.isString()) {
            return null;
        }
        try {
            return LocalDate.parse(node.asString());
        } catch (final DateTimeParseException e) {
            return null;
        }
    }
}
