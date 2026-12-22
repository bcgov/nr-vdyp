package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;

class ProjectionContextTest {

	@Test
	void testYieldTableStartFailureReachesErrorLog() throws Exception {
		var parameters = new Parameters().ageStart(0).ageEnd(100)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_ERROR_LOGGING);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TestProjectionId", parameters, false) {
			@Override
			public void createYieldTables() throws YieldTableGenerationException {
				throw new YieldTableGenerationException("disk full");
			}
		};

		context.startRun();

		assertThat(
				new String(context.getErrorLogStream().readAllBytes()),
				is("Encountered error starting the generation of this projection's yield table: disk full\n")
		);
	}
}
