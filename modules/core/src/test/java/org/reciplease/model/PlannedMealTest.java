package org.reciplease.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlannedMealTest {

    @Test
    void requiresName() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PlannedMeal("house-1", null, null, LocalDate.now(), List.of()));
    }

    @Test
    void requiresNonBlankName() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PlannedMeal("house-1", null, "   ", LocalDate.now(), List.of()));
    }

    @Test
    void nameRequiredEvenWhenRecipeIsSet() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PlannedMeal("house-1", "recipe-1", null, LocalDate.now(), List.of()));
    }

    @Test
    void defaultsToUnscaled() {
        var meal = new PlannedMeal("house-1", null, "Dinner", LocalDate.now(), List.of());

        assertEquals(1d, meal.scaleFactor());
        assertNull(meal.servings());
    }

    @Test
    void rejectsNonPositiveScaleFactor() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PlannedMeal("house-1", null, "Dinner", LocalDate.now(), List.of(), null, 0d));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PlannedMeal("house-1", null, "Dinner", LocalDate.now(), List.of(), null, Double.NaN));
    }

    @Test
    void rejectsNonPositiveServings() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PlannedMeal("house-1", null, "Dinner", LocalDate.now(), List.of(), 0, 1d));
    }

    @Test
    void withEatenAtKeepsScale() {
        var meal = new PlannedMeal("house-1", null, "Dinner", LocalDate.now(), List.of(), 6, 1.5d);

        var eaten = meal.withEatenAt(java.time.Instant.parse("2026-06-06T12:00:00Z"));

        assertEquals(6, eaten.servings());
        assertEquals(1.5d, eaten.scaleFactor());
    }
}
