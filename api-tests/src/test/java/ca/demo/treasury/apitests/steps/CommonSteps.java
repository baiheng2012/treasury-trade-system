package ca.demo.treasury.apitests.steps;

import static org.assertj.core.api.Assertions.assertThat;

import ca.demo.treasury.apitests.context.ScenarioContext;
import io.cucumber.java.en.Then;
import io.restassured.response.Response;

/** Steps shared by every feature (Valet and trade system) that inspect the last response. */
public class CommonSteps {

    private static final int MAX_BODY_IN_MESSAGE = 500;

    private final ScenarioContext context;

    public CommonSteps(ScenarioContext context) {
        this.context = context;
    }

    @Then("the response status is {int}")
    public void statusIs(int expected) {
        Response response = context.response();
        // The body is included so a failure explains itself without re-running with logging.
        assertThat(response.statusCode())
                .as("HTTP status; response body: %s", abbreviate(response.asString()))
                .isEqualTo(expected);
    }

    @Then("the response time is under {int} milliseconds")
    public void responseTimeUnder(int maxMillis) {
        assertThat(context.response().time()).isLessThan((long) maxMillis);
    }

    private static String abbreviate(String text) {
        return text.length() <= MAX_BODY_IN_MESSAGE ? text : text.substring(0, MAX_BODY_IN_MESSAGE) + "...";
    }
}
