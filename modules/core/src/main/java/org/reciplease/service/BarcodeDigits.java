package org.reciplease.service;

import java.util.Optional;
import java.util.Set;

public final class BarcodeDigits {

    private static final Set<Integer> GTIN_LENGTHS = Set.of(8, 12, 13);

    private BarcodeDigits() {}

    public static Optional<String> parse(final String read) {
        return Optional.ofNullable(read)
                .map(value -> value.replaceAll("\\s", ""))
                .filter(value -> value.matches("\\d+"))
                .filter(value -> GTIN_LENGTHS.contains(value.length()))
                .filter(BarcodeDigits::hasValidCheckDigit);
    }

    private static boolean hasValidCheckDigit(final String digits) {
        var sum = 0;
        for (var fromRight = 0; fromRight < digits.length(); fromRight++) {
            final var digit = digits.charAt(digits.length() - 1 - fromRight) - '0';
            sum += fromRight % 2 == 0 ? digit : digit * 3;
        }
        return sum % 10 == 0;
    }
}
