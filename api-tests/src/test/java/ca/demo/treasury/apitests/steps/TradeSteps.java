package ca.demo.treasury.apitests.steps;

import static org.assertj.core.api.Assertions.assertThat;

import ca.demo.treasury.apitests.client.TradeApiClient;
import ca.demo.treasury.apitests.client.TradeDrafts;
import ca.demo.treasury.apitests.config.TestConfig;
import ca.demo.treasury.apitests.context.ScenarioContext;
import ca.demo.treasury.apitests.context.TradeContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Step definitions for the treasury trade system features. */
public class TradeSteps {

    /** Reads floating-point JSON numbers as BigDecimal, so money values are compared exactly. */
    private static final ObjectMapper MAPPER =
            new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final Set<String> NUMERIC_FIELDS = Set.of("notional", "ratePct");

    private final ScenarioContext context;
    private final TradeContext trade;
    private final TradeApiClient client = new TradeApiClient();

    public TradeSteps(ScenarioContext context, TradeContext trade) {
        this.context = context;
        this.trade = trade;
    }

    // ---------- Given: preconditions ----------

    @Given("the treasury trade system is reachable")
    public void systemIsReachable() {
        Response health;
        try {
            health = client.health();
        } catch (RuntimeException e) {
            throw new AssertionError("Trade system not reachable at " + TestConfig.tradeBaseUri()
                    + ". Start it first: cd app && mvn spring-boot:run", e);
        }
        assertThat(health.statusCode()).as("actuator health status").isEqualTo(200);
        assertThat(health.jsonPath().getString("status")).isEqualTo("UP");
    }

    /** Prepares (but does not send) a create-trade request body with a unique reference. */
    @Given("a {word} trade for {bigdecimal} at {bigdecimal} percent settling {word} and maturing in {int} days")
    public void aDraftTrade(String type, BigDecimal notional, BigDecimal ratePct,
                            String settling, int days) {
        trade.setDraft(TradeDrafts.draft("BDD-", type, notional, ratePct, offsetOf(settling), days));
    }

    /** Overrides one field of the draft, typically to make it invalid. */
    @Given("the draft {word} is {string}")
    public void overrideDraftField(String field, String value) {
        Object typed = NUMERIC_FIELDS.contains(field) ? new BigDecimal(value) : value;
        trade.draft().put(field, typed);
    }

    @Given("the trade was created by {word}")
    public void tradeWasCreatedBy(String user) {
        Response response = client.createTrade(trade.draft(), user);
        context.setResponse(response);
        assertThat(response.statusCode())
                .as("precondition: create trade; body: %s", response.asString()).isEqualTo(201);
    }

    @Given("the trade was moved to {word} by {word}")
    public void tradeWasMovedTo(String target, String user) {
        Response response = client.transition(trade.tradeRef(), target, user, "precondition");
        context.setResponse(response);
        assertThat(response.statusCode())
                .as("precondition: move to %s; body: %s", target, response.asString()).isEqualTo(200);
    }

    // ---------- When: actions ----------

    @When("{word} creates the trade")
    public void userCreatesTrade(String user) {
        context.setResponse(client.createTrade(trade.draft(), user));
    }

    @When("the trade is created without a user header")
    public void createdWithoutUser() {
        context.setResponse(client.createTrade(trade.draft(), null));
    }

    @When("{word} moves the trade to {word}")
    public void userMovesTrade(String user, String target) {
        context.setResponse(client.transition(trade.tradeRef(), target, user, "bdd step"));
    }

    @When("I look up the trade {string}")
    public void lookUpTrade(String tradeRef) {
        context.setResponse(client.getTrade(tradeRef));
    }

    @When("I request the valuation of the trade")
    public void requestValuation() {
        context.setResponse(client.getValuation(trade.tradeRef()));
    }

    @When("I list trades with status {word}")
    public void listTrades(String status) {
        context.setResponse(client.listTrades(status));
    }

    // ---------- Then: assertions on the last response ----------

    @Then("the response field {string} is {string}")
    public void fieldIs(String field, String expected) {
        assertThat(context.response().jsonPath().getString(field))
                .as("field '%s' in %s", field, context.response().asString())
                .isEqualTo(expected);
    }

    /** Exact numeric comparison (2.50 equals 2.5), without floating-point rounding. */
    @Then("the response field {string} equals the number {bigdecimal}")
    public void fieldEqualsNumber(String field, BigDecimal expected) {
        String body = context.response().asString();
        JsonNode node = readJson(body).path(field);
        assertThat(node.isNumber()).as("field '%s' is a JSON number in %s", field, body).isTrue();
        assertThat(node.decimalValue()).isEqualByComparingTo(expected);
    }

    @Then("the error message contains {string}")
    public void errorMessageContains(String fragment) {
        assertThat(context.response().jsonPath().getString("message")).contains(fragment);
    }

    @Then("the error details mention {string}")
    public void errorDetailsMention(String fragment) {
        List<String> details = context.response().jsonPath().getList("details");
        assertThat(details).as("details in %s", context.response().asString())
                .anyMatch(detail -> detail.contains(fragment));
    }

    @Then("the Location header ends with the trade reference")
    public void locationEndsWithReference() {
        assertThat(context.response().header("Location")).endsWith("/api/trades/" + trade.tradeRef());
    }

    @Then("the trade list contains the trade")
    public void listContainsTrade() {
        List<String> refs = context.response().jsonPath().getList("tradeRef");
        assertThat(refs).contains(trade.tradeRef());
    }

    // ---------- Then: assertions on the stored state (a fresh GET, not the last response) ----------

    @Then("the stored trade has status {word}")
    public void storedTradeHasStatus(String expected) {
        assertThat(fetchStoredTrade().getString("status")).isEqualTo(expected);
    }

    @Then("the stored trade has version {int}")
    public void storedTradeHasVersion(int expected) {
        assertThat(fetchStoredTrade().getInt("version")).isEqualTo(expected);
    }

    @Then("the audit trail shows statuses {string}")
    public void auditShowsStatuses(String expectedCsv) {
        List<String> actual = client.getHistory(trade.tradeRef()).jsonPath().getList("newStatus");
        assertThat(actual).containsExactlyElementsOf(split(expectedCsv));
    }

    @Then("the audit trail shows users {string}")
    public void auditShowsUsers(String expectedCsv) {
        List<String> actual = client.getHistory(trade.tradeRef()).jsonPath().getList("changedBy");
        assertThat(actual).containsExactlyElementsOf(split(expectedCsv));
    }

    // ---------- helpers ----------

    private io.restassured.path.json.JsonPath fetchStoredTrade() {
        Response response = client.getTrade(trade.tradeRef());
        assertThat(response.statusCode()).as("GET stored trade; body: %s", response.asString()).isEqualTo(200);
        return response.jsonPath();
    }

    private static int offsetOf(String keyword) {
        return switch (keyword) {
            case "today" -> 0;
            case "tomorrow" -> 1;
            default -> throw new IllegalArgumentException("settling must be 'today' or 'tomorrow', got: " + keyword);
        };
    }

    private static List<String> split(String csv) {
        return Arrays.stream(csv.split(",")).map(String::trim).toList();
    }

    private static JsonNode readJson(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (JsonProcessingException e) {
            throw new AssertionError("Response is not valid JSON: " + body, e);
        }
    }
}
