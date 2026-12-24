package ca.bc.gov.nrs.vdyp.ecore.projection.output;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

class MessageLogTest {

	private final MessageLog unit = new MessageLog(Level.INFO);

	private String content() throws IOException {
		return new String(unit.getAsStream().readAllBytes());
	}

	@Test
	void testMessageWithoutArgumentsIsLiteral() throws IOException {
		unit.addMessage("100% of {} and {0} aren't %s");

		assertThat(content(), is("100% of {} and {0} aren't %s\n"));
	}

	@Test
	void testArgumentsAreRendered() throws IOException {
		unit.addMessage("%s: 100%% complete (type %s)", "TestProjectionId", 13919428);

		assertThat(content(), is("TestProjectionId: 100% complete (type 13919428)\n"));
	}

	@Test
	void testNullArgumentIsRendered() throws IOException {
		unit.addMessage("%s: starting", (Object) null);

		assertThat(content(), is("null: starting\n"));
	}
}
