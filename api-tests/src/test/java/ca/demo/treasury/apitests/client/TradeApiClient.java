package ca.demo.treasury.apitests.client;

import static io.restassured.RestAssured.given;

import ca.demo.treasury.apitests.config.TestConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * HTTP client for the treasury trade system. Owns URLs, headers and JSON bodies so that
 * step definitions only express intent. Safe to use from several threads: every call
 * builds its own request specification.
 */
public class TradeApiClient {

    private static final String TRADES = "/api/trades";
    private static final String USER_HEADER = "X-User";

    private RequestSpecification request() {
        return given().baseUri(TestConfig.tradeBaseUri()).accept(ContentType.JSON);
    }

    /** Adds the X-User header unless the user is null (used to test the "missing header" case). */
    private RequestSpecification requestAs(String user) {
        RequestSpecification spec = request();
        return user == null ? spec : spec.header(USER_HEADER, user);
    }

    /** Spring Boot actuator health endpoint. */
    public Response health() {
        return request().when().get("/actuator/health");
    }

    public Response createTrade(Map<String, Object> body, String user) {
        return requestAs(user).contentType(ContentType.JSON).body(body).when().post(TRADES);
    }

    public Response transition(String tradeRef, String targetStatus, String user, String comment) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("targetStatus", targetStatus);
        if (comment != null) {
            body.put("comment", comment);
        }
        return requestAs(user).contentType(ContentType.JSON).body(body)
                .when().post(TRADES + "/{tradeRef}/transitions", tradeRef);
    }

    public Response getTrade(String tradeRef) {
        return request().when().get(TRADES + "/{tradeRef}", tradeRef);
    }

    public Response getHistory(String tradeRef) {
        return request().when().get(TRADES + "/{tradeRef}/history", tradeRef);
    }

    public Response getValuation(String tradeRef) {
        return request().when().get(TRADES + "/{tradeRef}/valuation", tradeRef);
    }

    public Response listTrades(String status) {
        return request().queryParam("status", status).when().get(TRADES);
    }
}
