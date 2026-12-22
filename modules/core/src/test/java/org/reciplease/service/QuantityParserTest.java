package org.reciplease.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.reciplease.model.Measure;
import org.reciplease.service.QuantityParser.Quantity;

class QuantityParserTest {

    @ParameterizedTest
    @CsvSource({
        "485g,GRAM,485",
        "100ge,GRAM,100",
        "1.5 litres,LITRE,1.5",
        "'1,5l',LITRE,1.5",
        "500 ML,MILLILITRE,500",
        "2kg,KILOGRAM,2",
        "8,ITEM,8",
        "8 crumpets,ITEM,8",
        "226g (2x113g),ITEM,2",
        "4 x 125g,ITEM,4",
        "12 oz,OUNCE,12",
        "net wt 250 g,GRAM,250"
    })
    @DisplayName("reads the quantity as printed into a measure and amount")
    void parses(final String text, final Measure measure, final double amount) {
        assertThat(QuantityParser.parse(text), is(Optional.of(new Quantity(measure, amount))));
    }

    @Test
    @DisplayName("nothing readable gives no quantity")
    void unreadable() {
        assertThat(QuantityParser.parse(""), is(Optional.empty()));
        assertThat(QuantityParser.parse("none"), is(Optional.empty()));
        assertThat(QuantityParser.parse(null), is(Optional.empty()));
        assertThat(QuantityParser.parse("0g"), is(Optional.empty()));
    }
}
