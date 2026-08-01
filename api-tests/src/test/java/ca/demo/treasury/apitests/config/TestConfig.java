package ca.demo.treasury.apitests.config;

/**
 * Central place for environment-dependent settings.
 * Each value can be overridden with a JVM system property, e.g.
 * mvn test -Dtrade.baseUri=http://localhost:9090
 */
public final class TestConfig {

    private static final String DEFAULT_VALET_BASE_URI = "https://www.bankofcanada.ca";
    private static final String DEFAULT_TRADE_BASE_URI = "http://localhost:8080";

    private TestConfig() {
        // utility class
    }

    /** Base URI of the Bank of Canada Valet API host. */
    public static String valetBaseUri() {
        return property("valet.baseUri", DEFAULT_VALET_BASE_URI);
    }

    /** Base URI of the treasury trade system under test. */
    public static String tradeBaseUri() {
        return property("trade.baseUri", DEFAULT_TRADE_BASE_URI);
    }

    private static String property(String name, String defaultValue) {
        String value = System.getProperty(name);
        // An unresolved Maven placeholder or an empty value means "not set".
        if (value == null || value.isBlank() || value.startsWith("${")) {
            return defaultValue;
        }
        return value;
    }
}
