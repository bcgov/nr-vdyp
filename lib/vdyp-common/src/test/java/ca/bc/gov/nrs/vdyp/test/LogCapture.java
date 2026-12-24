package ca.bc.gov.nrs.vdyp.test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Captures what a class logs while this is open. Relies on SLF4J being bound to java.util.logging (slf4j-jdk14), which
 * is the binding used by the computation library modules.
 */
public class LogCapture implements AutoCloseable {

	private final Logger logger;
	private final List<LogRecord> records = new CopyOnWriteArrayList<>();
	private final Handler handler = new Handler() {
		@Override
		public void publish(LogRecord logRecord) {
			records.add(logRecord);
		}

		@Override
		public void flush() {
			// Nothing is buffered
		}

		@Override
		public void close() {
			// Nothing to release
		}
	};

	public LogCapture(Class<?> loggingClass) {
		this.logger = Logger.getLogger(loggingClass.getName());
		this.logger.addHandler(handler);
	}

	/** @return the records logged so far at exactly the given level */
	public List<LogRecord> at(Level level) {
		return records.stream().filter(r -> r.getLevel().equals(level)).toList();
	}

	@Override
	public void close() {
		logger.removeHandler(handler);
	}
}
