package ca.demo.treasury.apitests;

import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/**
 * Entry point: tells JUnit to run all Cucumber features found under src/test/resources/features.
 * The class has no body; the annotations do the work. Surefire picks it up because of the "Test" suffix.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
public class RunCucumberTest {
}
