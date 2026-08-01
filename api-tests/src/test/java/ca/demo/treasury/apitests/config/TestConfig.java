package ca.demo.treasury.apitests.config;

/**
 * Central place for environment-dependent settings.
 * Each value can be overridden with a JVM system property (mvn test -Dvalet.baseUri=...).
 */
public final class TestConfig {

    private static final String DEFAULT_VALET_BASE_URI = "https://www.bankofcanada.ca";

    private TestConfig() {
        // utility class
    }

    /** Base URI of the Bank of Canada Valet API host. */
    public static String valetBaseUri() {
        String value = System.getProperty("valet.baseUri");
        // An unresolved Maven placeholder or an empty value means "not set".
        if (value == null || value.isBlank() || value.startsWith("${")) {
            return DEFAULT_VALET_BASE_URI;
        }
        return value;
    }
}
