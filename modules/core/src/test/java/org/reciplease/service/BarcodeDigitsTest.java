package org.reciplease.service;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BarcodeDigitsTest {

    @Test
    @DisplayName("accepts EAN-13, UPC-A and EAN-8 numbers, ignoring the spaces printed between them")
    void acceptsValidBarcodes() {
        assertThat(BarcodeDigits.parse("5 000157 024671"), is(Optional.of("5000157024671")));
        assertThat(BarcodeDigits.parse("036000291452"), is(Optional.of("036000291452")));
        assertThat(BarcodeDigits.parse("96385074"), is(Optional.of("96385074")));
    }

    @Test
    @DisplayName("rejects misread digits, odd lengths and anything that is not a number")
    void rejectsInvalidBarcodes() {
        assertThat(BarcodeDigits.parse("5000157024672"), is(Optional.empty()));
        assertThat(BarcodeDigits.parse("12345"), is(Optional.empty()));
        assertThat(BarcodeDigits.parse("not legible"), is(Optional.empty()));
        assertThat(BarcodeDigits.parse(null), is(Optional.empty()));
    }
}
