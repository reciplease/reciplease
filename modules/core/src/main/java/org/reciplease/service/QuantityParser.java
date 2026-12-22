package org.reciplease.service;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.reciplease.model.Measure;

public final class QuantityParser {

    public record Quantity(Measure measure, double amount) {}

    private static final Pattern MULTIPACK = Pattern.compile("(\\d+)\\s*x\\s*\\d");
    private static final Pattern NUMBER_AND_UNIT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*([a-z]*)");

    private QuantityParser() {}

    public static Optional<Quantity> parse(final String text) {
        if (text == null) {
            return Optional.empty();
        }
        final var normalised = text.trim().toLowerCase(Locale.ROOT);
        final var multipack = MULTIPACK.matcher(normalised);
        if (multipack.find()) {
            return positive(Measure.ITEM, Double.parseDouble(multipack.group(1)));
        }
        final var matcher = NUMBER_AND_UNIT.matcher(normalised);
        if (!matcher.find()) {
            return Optional.empty();
        }
        final var amount = Double.parseDouble(matcher.group(1).replace(',', '.'));
        return positive(unitOf(matcher.group(2)), amount);
    }

    private static Optional<Quantity> positive(final Measure measure, final double amount) {
        return amount > 0 ? Optional.of(new Quantity(measure, amount)) : Optional.empty();
    }

    private static Measure unitOf(final String token) {
        return switch (token.replaceFirst("e$", "")) {
            case "kg", "kilo", "kilos", "kilogram", "kilograms" -> Measure.KILOGRAM;
            case "g", "gr", "gram", "grams" -> Measure.GRAM;
            case "ml", "millilitre", "millilitres", "milliliter", "milliliters" -> Measure.MILLILITRE;
            case "cl", "centilitre", "centilitres" -> Measure.CENTILITRE;
            case "l", "ltr", "litre", "litres", "liter", "liters" -> Measure.LITRE;
            case "oz", "ounce", "ounces" -> Measure.OUNCE;
            case "lb", "lbs", "pound", "pounds" -> Measure.POUND;
            default -> Measure.ITEM;
        };
    }
}
