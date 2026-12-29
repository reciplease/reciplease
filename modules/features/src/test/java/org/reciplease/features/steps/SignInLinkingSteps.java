package org.reciplease.features.steps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.reciplease.configuration.HouseAccess;
import org.reciplease.features.support.ScenarioState;
import org.reciplease.model.HouseDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

public class SignInLinkingSteps {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private ScenarioState state;

    @Value("${reciplease.jwt.signing-secret}")
    private String internalSecret;

    private final Map<String, String> userIds = new HashMap<>();
    private String currentUser;
    private String linkToken;
    private String signedInUserId;

    @Given("{string} signed in with {string}")
    public void signedInWith(final String name, final String provider) throws Exception {
        final var response = exchange(provider, name + "-" + provider, null);
        currentUser = name;
        userIds.put(name, JsonPath.read(response, "$.userId"));
        linkToken = JsonPath.read(response, "$.token");
    }

    @Given("a house {string} owned by that user")
    public void aHouseOwnedByThatUser(final String houseName) {
        final var members = new HashMap<String, String>();
        members.put(userIds.get(currentUser), "OWNER");
        final var house = HouseDocument.builder()
                .name(houseName)
                .members(members)
                .createdAt(Instant.now())
                .build();
        state.putHouseId(houseName, mongoTemplate.save(house).getId());
    }

    @When("that user links their {string} account {string}")
    public void linksAccount(final String provider, final String providerId) throws Exception {
        exchange(provider, providerId, linkToken);
    }

    @When("someone signs in with the {string} account {string}")
    public void someoneSignsIn(final String provider, final String providerId) throws Exception {
        signedInUserId = JsonPath.read(exchange(provider, providerId, null), "$.userId");
    }

    @Then("they are the same user as {string}")
    public void theyAreTheSameUser(final String name) {
        assertThat(signedInUserId).isEqualTo(userIds.get(name));
    }

    @Then("{string} can list the pantry in {string}")
    public void canListThePantry(final String name, final String houseName) throws Exception {
        final var user = new TestingAuthenticationToken(
                userIds.get(name), "n/a", new SimpleGrantedAuthority("ROLE_RECIPLEASE"));
        mockMvc.perform(get("/api/pantry")
                        .with(authentication(user))
                        .header(HouseAccess.HOUSE_HEADER, state.houseId(houseName)))
                .andExpect(status().isOk());
    }

    private String exchange(final String provider, final String providerId, final String token) throws Exception {
        final var link = token == null ? "" : ", \"linkToken\": \"%s\"".formatted(token);
        final var body = "{\"provider\": \"%s\", \"providerId\": \"%s\"%s}".formatted(provider, providerId, link);
        return mockMvc.perform(post("/api/auth/exchange")
                        .header("X-Internal-Secret", internalSecret)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }
}
