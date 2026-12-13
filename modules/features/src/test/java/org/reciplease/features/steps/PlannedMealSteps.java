package org.reciplease.features.steps;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import org.reciplease.configuration.HouseAccess;
import org.reciplease.features.support.ScenarioState;
import org.reciplease.model.RecipeDocument;
import org.reciplease.repository.RecipeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

public class PlannedMealSteps {

    private static final String PLAN_DATE = "2026-06-06";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private RecipeRepository recipeRepository;

    @Autowired
    private ScenarioState state;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String plannedMealId;

    @Given("a public recipe {string} that makes {int} servings")
    public void aPublicRecipeWithServings(final String recipeName, final int servings) {
        final var recipe = RecipeDocument.builder()
                .id(recipeName.toLowerCase())
                .name(recipeName)
                .isPublic(true)
                .servings(servings)
                .createdBy("owner-1")
                .createdAt(Instant.now())
                .build();
        mongoTemplate.save(recipe);
        state.putRecipeId(recipeName, recipe.getId());
    }

    @When("{string} plans {string} from recipe {string} for {int} servings")
    public void plansForServings(final String userId, final String mealName, final String recipeName, final int servings)
            throws Exception {
        planMeal(userId, mealName, recipeName, ",\"servings\":" + servings);
    }

    @When("{string} plans {string} from recipe {string} with a scale factor of {double}")
    public void plansWithScaleFactor(
            final String userId, final String mealName, final String recipeName, final double scaleFactor)
            throws Exception {
        planMeal(userId, mealName, recipeName, ",\"scaleFactor\":" + scaleFactor);
    }

    @When("{string} plans {string} from recipe {string} without scaling")
    public void plansWithoutScaling(final String userId, final String mealName, final String recipeName)
            throws Exception {
        planMeal(userId, mealName, recipeName, "");
    }

    @When("{string} fetches the planned meal")
    public void fetchesThePlannedMeal(final String userId) throws Exception {
        state.setLastResult(mockMvc.perform(houseScopedRequest(get("/api/planned-meals/{uuid}", plannedMealId), userId)));
    }

    @Then("the planned meal has {int} servings and a scale factor of {double}")
    public void plannedMealHasServingsAndScale(final int servings, final double scaleFactor) throws Exception {
        state.lastResult()
                .andExpect(jsonPath("$.servings", is(servings)))
                .andExpect(jsonPath("$.scaleFactor", closeTo(scaleFactor, 1e-9)));
    }

    @Then("the planned meal has no servings and a scale factor of {double}")
    public void plannedMealHasNoServingsAndScale(final double scaleFactor) throws Exception {
        state.lastResult()
                .andExpect(jsonPath("$.servings", nullValue()))
                .andExpect(jsonPath("$.scaleFactor", closeTo(scaleFactor, 1e-9)));
    }

    @Then("recipe {string} still makes {int} servings")
    public void recipeStillMakesServings(final String recipeName, final int servings) {
        final var recipe = recipeRepository.findById(state.recipeId(recipeName)).orElseThrow();
        if (!Integer.valueOf(servings).equals(recipe.servings())) {
            throw new AssertionError("Expected recipe to make " + servings + " servings but was " + recipe.servings());
        }
    }

    private void planMeal(final String userId, final String mealName, final String recipeName, final String scaleJson)
            throws Exception {
        final var body = "{\"recipeId\":\"" + state.recipeId(recipeName) + "\",\"name\":\"" + mealName
                + "\",\"date\":\"" + PLAN_DATE + "\"" + scaleJson + "}";
        final var result = mockMvc.perform(houseScopedRequest(post("/api/planned-meals"), userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
        state.setLastResult(result);
        final var response = result.andReturn().getResponse();
        if (response.getStatus() == 201) {
            plannedMealId = objectMapper.readTree(response.getContentAsString()).get("plannedMealId").asText();
        }
    }

    private MockHttpServletRequestBuilder houseScopedRequest(
            final MockHttpServletRequestBuilder builder, final String userId) {
        return builder.with(csrf())
                .with(authentication(
                        new TestingAuthenticationToken(userId, "n/a", new SimpleGrantedAuthority("ROLE_RECIPLEASE"))))
                .header(HouseAccess.HOUSE_HEADER, state.houseId("Test House"));
    }
}
