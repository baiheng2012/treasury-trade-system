package ca.demo.treasury.apitests.client;

import static io.restassured.RestAssured.given;

import ca.demo.treasury.apitests.config.TestConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.Map;

/**
 * Thin HTTP client for the Bank of Canada Valet API.
 * Owns URLs and query parameters so step definitions never contain HTTP details.
 */
public class ValetClient {

    private static final String OBSERVATIONS_PATH = "/valet/observations/{series}/json";

    /** Builds a fresh request specification; logs the full exchange only if an assertion fails. */
    private RequestSpecification request() {
        return given()
                .baseUri(TestConfig.valetBaseUri())
                .accept(ContentType.JSON)
                .log().ifValidationFails();
    }

    /**
     * Fetches observations of one or more series.
     *
     * @param series      one series name, or several joined by commas (e.g. "FXUSDCAD,FXEURCAD")
     * @param queryParams query parameters such as recent, start_date, end_date
     */
    public Response getObservations(String series, Map<String, ?> queryParams) {
        return request()
                .pathParam("series", series)
                .queryParams(queryParams)
                .when()
                .get(OBSERVATIONS_PATH);
    }

    /** Convenience for the most common call: the latest N observations of a series. */
    public Response getRecentObservations(String series, int count) {
        return getObservations(series, Map.of("recent", count));
    }
}
