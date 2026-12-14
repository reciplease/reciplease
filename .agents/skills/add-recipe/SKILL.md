---
name: add-recipe
description: Adds a recipe (from a URL or pasted text) to a Reciplease house via the live REST API using that house's API key. Use when asked to add, save or import a recipe into Reciplease.
---

# Add a recipe to Reciplease

Creates a recipe on the live backend (`https://app.reciplease.org`) through its
REST API. Never write to MongoDB directly.

## 0. Ask first: owner and sharing

Before doing anything else, ask the user both of these (skip one only if they
already answered it explicitly):

1. **Who owns the recipe?** Only the owner can later edit or delete it.
2. **Which houses should it be shared with?**

How the answers map onto the backend, since recipes have no `houseId` field:

- A recipe's owner is whoever authenticated the create call. A recipe is visible
  to its owner, to anyone who shares a house with the owner (the owner's house
  members), and to everyone if `isPublic` is true.
- An API key authenticates as a service account named `apikey:<keyId>`, which is
  not a house member. A recipe created with a key is therefore owned by that
  key, and (from reading `RecipeService.visibleOwnerIds`) is not automatically
  visible to the house's human members unless `isPublic` is true. Tell the user
  this, and offer `isPublic: true`, or creating the recipe as a real user, when
  they want house members to see it.
- "Shared with houses" therefore means: the owner is a member of those houses.
  There is no per-recipe share list. If the owner isn't in a house the user
  named, say so rather than implying the recipe will appear there.
- Pick the API key of a house the owner belongs to; if several houses were named,
  say that one recipe is shared with all of the owner's houses, not selectively.

Confirm the owner, houses and `isPublic` back to the user before posting.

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
its house. Recipe endpoints need no house header, but house-scoped endpoints such
as planned meals (`/api/planned-meals`) require an `X-RCPLS-House-Id: <houseId>`
header even for keys; without it they answer a bare `400`. The house id is an
account identifier — keep it out of this repo; look it up from the app (House
settings) or from an existing resource.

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

## 5. Planned meals (optional follow-up)

When the user wants a recipe (or a meal plan) turned into planned meals,
`POST /api/planned-meals` with `X-RCPLS-House-Id` set (see Credentials). Body:

```json
{
  "recipeId": "<optional, link an existing recipe>",
  "name": "Brunch",
  "date": "2026-12-19",
  "items": [
    {"ingredient": {"name": "Boursin", "measure": "item", "amount": 1}, "allocations": []}
  ]
}
```

- The key must have the OWNER role for the house.
- `name` must be unique per house and date; the API rejects duplicates with a 400.
- `items` is optional. Use `allocations: []` when there is no pantry mapping;
  unmeasured items go in as `{measure: "item", amount: 1}`.
- A restaurant meal or anything that isn't cooked from a recipe is not a
  planned meal — skip it unless the user asks otherwise.
- Read them back with `GET /api/planned-meals?start=<date>&end=<date>`.

