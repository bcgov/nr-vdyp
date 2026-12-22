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
}
