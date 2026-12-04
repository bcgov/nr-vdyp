package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.OVER225;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.SMALL;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.U125TO175;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.U175TO225;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.U75TO125;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import ca.bc.gov.nrs.vdyp.model.UtilizationClass;
import ca.bc.gov.nrs.vdyp.model.UtilizationVector;

/**
 * Gets or Sets value
 */
public enum UtilizationClassSet {

	EXCL("Excl", EnumSet.noneOf(UtilizationClass.class)),
	_4_0("4.0+", EnumSet.of(SMALL, U75TO125, U125TO175, U175TO225, OVER225)),
	_7_5("7.5+", EnumSet.of(U75TO125, U125TO175, U175TO225, OVER225)),
	_12_5("12.5+", EnumSet.of(U125TO175, U175TO225, OVER225)), _17_5("17.5+", EnumSet.of(U175TO225, OVER225)),
	_22_5("22.5+", EnumSet.of(OVER225));

	private String value;
	/**
	 * The utilization classes of this set. This must iterate in ascending diameter order (an <code>EnumSet</code>
	 * iterates in {@link UtilizationClass} declaration order) because {@link #sumOf(UtilizationVector)} depends on it.
	 * Do not use <code>Set.of(...)</code> here: its iteration order is randomized each time the JVM starts, which made
	 * the float sums, and therefore the yield tables, differ between runs.
	 */
	private Set<UtilizationClass> utilizationClassSet;

	UtilizationClassSet(String value, EnumSet<UtilizationClass> ucSet) {
		this.value = value;
		this.utilizationClassSet = Collections.unmodifiableSet(ucSet);
	}

	public Set<UtilizationClass> getUtilizationClassSet() {
		return utilizationClassSet;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	@JsonCreator
	public static UtilizationClassSet fromValue(String value) {
		for (UtilizationClassSet b : UtilizationClassSet.values()) {
			if (b.value.equals(value)) {
				return b;
			}
		}
		throw new IllegalArgumentException("Unexpected value '" + value + "'");
	}

	public double sumOf(UtilizationVector v) {
		return utilizationClassSet.stream().map(uc -> v.get(uc)).reduce((s, value) -> s + value).get();
	}

	@Override
	public String toString() {
		return getValue();
	}
}
