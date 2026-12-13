---
name: add-recipe
description: Adds a recipe (from a URL or pasted text) to a Reciplease house via the live REST API using that house's API key. Use when asked to add, save or import a recipe into Reciplease.
---

# Add a recipe to Reciplease

Creates a recipe on the live backend (`https://app.reciplease.org`) through its
REST API. Never write to MongoDB directly.

## Credentials

Each house has its own API key (House settings → API keys in the web app). Keys
are secrets: never write one into this repo, a commit, a log, or a chat reply.
Keep them in an untracked env file, one variable per house:

```bash
source ~/.config/reciplease/secrets.env
```

Variable convention: `RECIPLEASE_<HOUSE_NAME_UPPER_SNAKE>_API_KEY`
(e.g. `RECIPLEASE_HOWETH_ROAD_API_KEY`). Pick the variable matching the house the
user named. If there isn't one, ask the user to create a key and add it; do not
guess or reuse another house's key. Check which exist without printing values:

```bash
grep -o '^RECIPLEASE_[A-Z0-9_]*_API_KEY' ~/.config/reciplease/secrets.env
```

A key authenticates as `Authorization: Bearer rcpl_...` and is already scoped to
its house, so no house header is needed.

**Always send a `User-Agent` such as `curl/8.0`.** Cloudflare in front of the API
rejects default Python/other library user agents with `403 error code: 1010`.

## 1. Get the recipe content

If given a URL, fetch it and use the page's schema.org `Recipe` JSON-LD
(`recipeIngredient`, `recipeInstructions`, `prepTime`, `cookTime`, `recipeYield`).
Otherwise use the text the user supplied.

## 2. Build the request body

`POST /api/recipes` with a `Recipe` JSON body (`recipeId` and `updatedAt` are
server-generated, don't send them):

| Field | Notes |
|-------|-------|
| `isPublic` | boolean, default `false` unless the user asks otherwise |
| `name` | max 200 chars |
| `description` | short summary |
| `sourceUrl` | original URL, or `""`; must be empty or `http(s)://...` |
| `prepTimeMinutes`, `cookTimeMinutes`, `servings` | optional integers |
| `ingredients` | list of `{name, measure, amount}`; `amount` > 0 |
| `method` | `{ "cells": [ ... ] }`, see below |

`measure` ids: `g`, `kg`, `oz`, `lb`, `ml`, `cl`, `l`, `tsp`, `tbsp`, `cup`,
`item`, `pc`. Ingredients with no amount (e.g. "salt, to taste") can't go in
`ingredients`; mention them in a method step instead.

### Method tree

`method.cells` is a list of root cells. A cell is
`{ "text", "inputs": [cells], "handsOff": bool, "duration"?: {"minMinutes", "maxMinutes"} }`.
`inputs` are the things that feed into the cell: earlier steps and ingredient
leaves. For a linear recipe, make the last step the single root and nest each
earlier step as the first input of the next one; ingredient leaves (e.g.
`"2 tbsp olive oil"`, `inputs: []`) go in the step where they are first used.
Set `duration` for timed steps and `handsOff: true` for unattended ones (baking,
resting).

## 3. POST it

Write the body to a file under `/tmp/opencode/` and send it with curl:

```bash
source ~/.config/reciplease/secrets.env
curl -s -X POST https://app.reciplease.org/api/recipes \
  -H "User-Agent: curl/8.0" \
  -H "Authorization: Bearer $RECIPLEASE_<HOUSE>_API_KEY" \
  -H "Content-Type: application/json" \
  --data @/tmp/opencode/recipe.json
```

A response containing a populated `recipeId` means success. Report the recipe name
and id to the user, never the key.

## 4. Verify (optional)

```bash
curl -s -H "User-Agent: curl/8.0" -H "Authorization: Bearer $RECIPLEASE_<HOUSE>_API_KEY" \
  https://app.reciplease.org/api/recipes/<recipeId>
```
