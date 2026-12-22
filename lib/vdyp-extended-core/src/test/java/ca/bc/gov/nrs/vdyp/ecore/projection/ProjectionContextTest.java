package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import java.util.List;
import java.util.regex.Pattern;

import org.easymock.EasyMock;
import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.YieldTable;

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

	@Test
	void testRunIsRecordedInProgressLog() throws Exception {
		var parameters = new Parameters().ageStart(0).ageEnd(100)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_PROGRESS_LOGGING);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TestProjectionId", parameters, false);

		var before = System.currentTimeMillis();
		context.startRun();
		context.endRun();
		var elapsed = System.currentTimeMillis() - before;

		var lines = new String(context.getProgressLog().getAsStream().readAllBytes()).lines().toList();
		context.close();

		assertThat(lines, hasSize(2));
		assertThat(lines.get(0), is("TestProjectionId: starting projection (type HCSV)"));
		var completion = Pattern.compile("TestProjectionId: completing projection \\(type HCSV\\); duration: (\\d+)ms")
				.matcher(lines.get(1));
		assertThat(lines.get(1), completion.matches(), is(true));
		assertThat(Long.valueOf(completion.group(1)), lessThanOrEqualTo(elapsed));
	}

	@Test
	void testYieldTableEndFailureReachesErrorLog() throws Exception {
		var parameters = new Parameters().ageStart(0).ageEnd(100)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_ERROR_LOGGING);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TestProjectionId", parameters, false);

		YieldTable yieldTable = EasyMock.createMock(YieldTable.class);
		yieldTable.endGeneration();
		EasyMock.expectLastCall().andThrow(new YieldTableGenerationException("disk full"));
		yieldTable.close();
		EasyMock.expectLastCall();
		EasyMock.replay(yieldTable);
		// The context builds its own yield tables, so there is no other way to supply one that fails
		var yieldTableList = ProjectionContext.class.getDeclaredField("yieldTableList");
		yieldTableList.setAccessible(true);
		yieldTableList.set(context, List.of(yieldTable));

		context.endRun();

		// The text says "starting" although the failure is at the end of the run
		assertThat(
				new String(context.getErrorLogStream().readAllBytes()),
				is("Encountered error starting the generation of this projection's yield table: disk full\n")
		);
		EasyMock.verify(yieldTable);
		context.close();
	}
}
