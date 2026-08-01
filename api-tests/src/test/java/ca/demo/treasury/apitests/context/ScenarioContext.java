package ca.demo.treasury.apitests.context;

import io.restassured.response.Response;

/**
 * Holds state shared by the steps of ONE scenario (PicoContainer creates a new instance
 * per scenario and injects it into step classes), so scenarios cannot affect each other.
 */
public class ScenarioContext {

    private Response response;
    /** The series the scenario asked for; used by assertions that look inside the observations. */
    private String series;

    public Response response() {
        if (response == null) {
            throw new IllegalStateException("No response yet: a 'When' step must run before 'Then' steps");
        }
        return response;
    }

    public void setResponse(Response response) {
        this.response = response;
    }

    public String series() {
        return series;
    }

    public void setSeries(String series) {
        this.series = series;
    }
}
