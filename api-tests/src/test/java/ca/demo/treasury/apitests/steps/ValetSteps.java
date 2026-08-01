package ca.demo.treasury.apitests.steps;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.assertj.core.api.Assertions.assertThat;

import ca.demo.treasury.apitests.client.ValetClient;
import ca.demo.treasury.apitests.context.ScenarioContext;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Comparator;

/**
 * Step definitions for the Valet API features. Each method binds one Gherkin sentence;
 * {int}, {word} and {string} in the expressions are converted to Java arguments by Cucumber.
 */
public class ValetSteps {

    private final ScenarioContext context;
    private final ValetClient client = new ValetClient();

    // PicoContainer calls this constructor and passes the per-scenario context.
    public ValetSteps(ScenarioContext context) {
        this.context = context;
    }

    // ---------- Given ----------

    @Given("the Bank of Canada Valet API is reachable")
    public void valetIsReachable() {
        // A cheap precondition check, so network problems fail here with a clear message
        // instead of surfacing as confusing assertion errors later.
        int status = client.getRecentObservations("FXUSDCAD", 1).statusCode();
        assertThat(status).as("Valet API reachable").isEqualTo(200);
    }

    // ---------- When ----------

    @When("I request the {int} most recent observations of {word}")
    public void requestRecent(int count, String series) {
        context.setSeries(series);
        context.setResponse(client.getRecentObservations(series, count));
    }

    @When("I request observations of {word} from {string} to {string}")
    public void requestDateRange(String series, String startDate, String endDate) {
        context.setSeries(series);
        context.setResponse(client.getObservations(series,
                Map.of("start_date", startDate, "end_date", endDate)));
    }

    @When("I request the {int} most recent observations of the series {word}")
    public void requestRecentOfSeries(int count, String series) {
        requestRecent(count, series);
    }

    // ---------- Then ----------

    //@Then("the response status is {int}")
    //public void statusIs(int expected) {
    //    assertThat(context.response().statusCode()).isEqualTo(expected);
    //}

    @Then("the response matches the observations JSON schema")
    public void matchesSchema() {
        context.response().then().assertThat()
                .body(matchesJsonSchemaInClasspath("schemas/observations-schema.json"));
    }

    @Then("the response contains {int} observations")
    public void containsObservations(int expected) {
        List<Object> dates = context.response().jsonPath().getList("observations.d");
        assertThat(dates).hasSize(expected);
    }

    @Then("every observation has a positive numeric value")
    public void everyValueIsPositiveNumber() {
        // Valet returns numbers as JSON strings (e.g. "1.4012"), so parse them explicitly.
        List<String> values = context.response().jsonPath()
                .getList("observations." + context.series() + ".v");
        assertThat(values).isNotEmpty().doesNotContainNull();
        for (String value : values) {
            assertThat(new BigDecimal(value)).isPositive();
        }
    }

    @Then("every observation date is between {string} and {string}")
    public void datesWithinRange(String start, String end) {
        LocalDate from = LocalDate.parse(start);
        LocalDate to = LocalDate.parse(end);
        List<String> dates = context.response().jsonPath().getList("observations.d");
        assertThat(dates).isNotEmpty();
        for (String date : dates) {
            assertThat(LocalDate.parse(date)).isBetween(from, to);
        }
    }

    @Then("the observations are sorted {word} by date")
    public void datesSortedBy(String direction) {
        List<String> dates = context.response().jsonPath().getList("observations.d");
        // At least two rows are needed, otherwise "sorted" is trivially true and proves nothing.
        assertThat(dates).hasSizeGreaterThan(1);
        // ISO dates (yyyy-MM-dd) compare correctly as plain strings.
        switch (direction) {
            case "ascending" -> assertThat(dates).isSorted();
            case "descending" -> assertThat(dates).isSortedAccordingTo(Comparator.reverseOrder());
            default -> throw new IllegalArgumentException(
                    "direction must be 'ascending' or 'descending', got: " + direction);
        }
    }

    @Then("the series {word} is labelled {string}")
    public void seriesLabel(String series, String expectedLabel) {
        String label = context.response().jsonPath().getString("seriesDetail." + series + ".label");
        assertThat(label).isEqualTo(expectedLabel);
    }

    //@Then("the response time is under {int} milliseconds")
    //public void responseTimeUnder(int maxMillis) {
    //    assertThat(context.response().time()).isLessThan((long) maxMillis);
    //}
}
