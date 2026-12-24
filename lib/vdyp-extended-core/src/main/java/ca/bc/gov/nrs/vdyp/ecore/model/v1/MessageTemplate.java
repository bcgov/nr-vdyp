package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import java.util.Locale;

/**
 * Renders the {@link String#format} templates of the message enumerations. Building a message must not fail or lose
 * information because of the type of an argument, so decimal conversions also accept null and whole numbers. Those
 * conversions must give the argument index explicitly, for example <code>%1$.2f</code>.
 */
class MessageTemplate {

	private MessageTemplate() {
	}

	static String format(String template, Object... args) {
		String nullSafeTemplate = template;
		Object[] values = args.clone();
		for (int i = 0; i < values.length; i++) {
			String decimalConversion = "%" + (i + 1) + "\\$\\.\\df";
			if (values[i] == null) {
				// Java cuts "null" to the precision of the conversion
				nullSafeTemplate = nullSafeTemplate.replaceAll(decimalConversion, "null");
			} else if (values[i] instanceof Number number
					&& !nullSafeTemplate.replaceAll(decimalConversion, "").equals(nullSafeTemplate)) {
				values[i] = number.doubleValue();
			}
		}
		// The text must not depend on the locale of the machine
		return String.format(Locale.ROOT, nullSafeTemplate, values);
	}
}
