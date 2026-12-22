package ca.bc.gov.nrs.vdyp.backend.security;

import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkus.test.junit.QuarkusTest;

/**
 * The OpenShift probes call the health endpoints without credentials. A 401 response keeps every pod out of service.
 */
@QuarkusTest
class HealthEndpointAccessTest {

	@ConfigProperty(name = "quarkus.http.access-log.exclude-pattern")
	String accessLogExcludePattern;

	@Test
	void readinessIsAnonymousAndIncludesTheDatabaseCheck() {
		given().when().get("/q/health/ready").then().statusCode(200).body("status", is("UP"))
				.body("checks.name", hasItem("Database connections health check"));
	}

	/** A dependency check here would restart pods when that dependency is slow. */
	@Test
	void livenessIsAnonymousAndHasNoDependencyChecks() {
		given().when().get("/q/health/live").then().statusCode(200).body("status", is("UP"))
				.body("checks", is(empty()));
	}

	@ParameterizedTest
	@ValueSource(strings = { "/q/health", "/q/health/started", "/q/health/group/any" })
	void otherHealthPathsRequireAuthentication(String path) {
		given().when().get(path).then().statusCode(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/q/health/ready", "/q/health/live" })
	void probeRequestsAreExcludedFromTheAccessLog(String path) {
		assertThat(path, matchesPattern(accessLogExcludePattern));
	}

	@ParameterizedTest
	@ValueSource(strings = { "/q/health", "/q/health/started", "/q/health/ready/other", "/api/v8/projection/hcsv" })
	void otherRequestsAreRecordedInTheAccessLog(String path) {
		assertThat(path, not(matchesPattern(accessLogExcludePattern)));
	}
}
