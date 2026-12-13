package org.reciplease.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record PlannedMeal(
        String id,
        String createdBy,
        String houseId,
        String recipeId,
        String name,
        LocalDate date,
        List<PlannedIngredient> items,
        Instant createdAt,
        Instant updatedAt,
        Instant eatenAt,
        Integer servings,
        double scaleFactor)
        implements Audited, HouseScoped {

    public static final double UNSCALED = 1d;

    public PlannedMeal {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        Objects.requireNonNull(date, "date");
        if (servings != null && servings <= 0) {
            throw new IllegalArgumentException("servings must be positive");
        }
        if (!Double.isFinite(scaleFactor) || scaleFactor <= 0) {
            throw new IllegalArgumentException("scaleFactor must be positive");
        }
        items = items == null ? List.of() : List.copyOf(items);
    }

    public PlannedMeal(
            final String id,
            final String createdBy,
            final String houseId,
            final String recipeId,
            final String name,
            final LocalDate date,
            final List<PlannedIngredient> items,
            final Instant createdAt,
            final Instant updatedAt,
            final Instant eatenAt) {
        this(id, createdBy, houseId, recipeId, name, date, items, createdAt, updatedAt, eatenAt, null, UNSCALED);
    }

    public PlannedMeal(
            final String houseId,
            final String recipeId,
            final String name,
            final LocalDate date,
            final List<PlannedIngredient> items) {
        this(null, null, houseId, recipeId, name, date, items, null, null, null);
    }

    public PlannedMeal(
            final String houseId,
            final String recipeId,
            final String name,
            final LocalDate date,
            final List<PlannedIngredient> items,
            final Integer servings,
            final double scaleFactor) {
        this(null, null, houseId, recipeId, name, date, items, null, null, null, servings, scaleFactor);
    }

    public PlannedMeal withEatenAt(final Instant eatenAt) {
        return new PlannedMeal(
                id,
                createdBy,
                houseId,
                recipeId,
                name,
                date,
                items,
                createdAt,
                updatedAt,
                eatenAt,
                servings,
                scaleFactor);
    }
}
