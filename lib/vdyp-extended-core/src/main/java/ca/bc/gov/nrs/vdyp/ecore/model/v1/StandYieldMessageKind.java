package ca.bc.gov.nrs.vdyp.ecore.model.v1;

public enum StandYieldMessageKind {
	AGE_OUT_OF_RANGE("stand total age is not in the range %1$.0f to %2$.0f, inclusive"), //
	YEAR_OUT_OF_RANGE("calendar year must be at least zero");

	public enum Category {
		ERROR, WARNING, INFO
	};

	/** Template in the syntax of {@link String#format} */
	public final String template;

	StandYieldMessageKind(String template) {
		this.template = template;
	}

	public String getTemplate() {
		return template;
	}

	/** @return the message with the given arguments; a null argument is shown as "null" */
	public String format(Object... args) {
		return MessageTemplate.format(template, args);
	}
}
