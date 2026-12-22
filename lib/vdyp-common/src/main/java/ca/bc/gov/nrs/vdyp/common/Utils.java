package ca.bc.gov.nrs.vdyp.common;

import java.io.Closeable;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.annotation.Nullable;

import org.apache.commons.math3.util.Pair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.model.BaseVdypLayer;
import ca.bc.gov.nrs.vdyp.model.BaseVdypSite;
import ca.bc.gov.nrs.vdyp.model.BaseVdypSpecies;
import ca.bc.gov.nrs.vdyp.model.BecDefinition;
import ca.bc.gov.nrs.vdyp.model.BecLookup;
import ca.bc.gov.nrs.vdyp.model.Coefficients;
import ca.bc.gov.nrs.vdyp.model.GenusDefinition;
import ca.bc.gov.nrs.vdyp.model.GenusDefinitionMap;
import ca.bc.gov.nrs.vdyp.model.UtilizationClass;
import ca.bc.gov.nrs.vdyp.model.UtilizationVector;
import ca.bc.gov.nrs.vdyp.model.VdypEntity;
import ca.bc.gov.nrs.vdyp.model.VdypLayer;
import ca.bc.gov.nrs.vdyp.model.VdypSpecies;
import ca.bc.gov.nrs.vdyp.model.VdypUtilizationHolder;

public class Utils {

	private static final Logger logger = LoggerFactory.getLogger(Utils.class);

	private Utils() {
	}

	/**
	 * Returns a singleton set containing the value if it's not null, otherwise an empty set
	 *
	 * @param <T>
	 * @param value
	 * @return
	 */
	public static <T> Set<T> singletonOrEmpty(@Nullable T value) {
		if (Objects.isNull(value)) {
			return Collections.emptySet();
		}
		return Collections.singleton(value);
	}

	/**
	 * Normalize a nullable value that may or may not be an Optional to a non-null Optional.
	 *
	 * Mostly useful for Optionalizing values from maps.
	 *
	 * @param <U>
	 * @param value
	 * @return
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static <U> Optional<U> optSafe(@Nullable Object value) {
		return Optional.ofNullable(value).flatMap(x -> x instanceof Optional o ? o : (Optional) Optional.of(x));
	}

	/**
	 * Wrap a possibly null enum with an optional. If the value is the given value to exclude, filter it out.
	 *
	 * @param <U>
	 * @param value
	 * @return
	 */
	public static <T extends Enum<T>> Optional<T> optEnum(@Nullable T value, T exclude) {
		return Optional.ofNullable(value).filter(v -> v != exclude);
	}

	/**
	 * Passes both operands to the consumer only if both are present.
	 *
	 * @return
	 */
	public static <T, U> void ifBothPresent(Optional<T> opt1, Optional<U> opt2, BiConsumer<T, U> consumer) {
		opt1.ifPresent(v1 -> {
			opt2.ifPresent(v2 -> consumer.accept(v1, v2));
		});
	}

	/**
	 * Returns the result of the function applied to the operands if both are present, otherwise empty.
	 *
	 * @return
	 */
	public static <T, U, V> Optional<V> mapBoth(Optional<T> opt1, Optional<U> opt2, BiFunction<T, U, V> function) {
		return opt1.flatMap(v1 -> opt2.map(v2 -> function.apply(v1, v2)));
	}

	/**
	 * Returns the result of the function applied to the operands if both are present, otherwise empty.
	 *
	 * @return
	 */
	public static <T, U, V> Optional<V>
			flatMapBoth(Optional<T> opt1, Optional<U> opt2, BiFunction<T, U, Optional<V>> function) {
		return opt1.flatMap(v1 -> opt2.flatMap(v2 -> function.apply(v1, v2)));
	}

	@SuppressWarnings("unchecked")
	public static <U> Optional<U> parsedControl(Map<String, Object> control, String key, Class<? super U> clazz) {
		var opt = optSafe(control.get(key));

		opt.ifPresent(value -> {
			if (clazz != String.class && value instanceof String) {
				throw new IllegalStateException(
						"Expected control map entry " + key + " to be parsed but was still a String " + value
				);
			}
			if (!clazz.isInstance(value)) {
				throw new IllegalStateException(
						"Expected control map entry " + key + " to be a " + clazz.getSimpleName() + " but was a "
								+ value.getClass()
				);
			}
		});

		return (Optional<U>) opt.map(clazz::cast);
	}

	@SuppressWarnings("unchecked")
	public static <U> Optional<U> parsedControl(Map<String, Object> control, ControlKey key, Class<? super U> clazz) {
		return (Optional<U>) parsedControl(control, key.name(), clazz);
	}

	/**
	 * Get an entry from a control map that is expected to exist.
	 *
	 * @param control The control map
	 * @param key     Key for the entry in the control map
	 * @param clazz   Expected type for the entry
	 * @throws IllegalStateException if the control map does not have the requested entry or it is the wrong type.
	 * @return
	 */
	@SuppressWarnings("unchecked")
	public static <U> U expectParsedControl(Map<String, Object> control, String key, Class<? super U> clazz) {
		return (U) parsedControl(control, key, clazz)
				.orElseThrow(() -> new IllegalStateException("Expected control map to have " + key));
	}

	/**
	 * Get an entry from a control map that is expected to exist.
	 *
	 * @param control The control map
	 * @param key     Key for the entry in the control map
	 * @param clazz   Expected type for the entry
	 * @throws IllegalStateException if the control map does not have the requested entry or it is the wrong type.
	 * @return
	 */
	@SuppressWarnings("unchecked")
	public static <U> U expectParsedControl(Map<String, Object> control, ControlKey key, Class<? super U> clazz) {
		return (U) expectParsedControl(control, key.name(), clazz);
	}

	/**
	 * Creates a Comparator that compares two objects by applying the given accessor function to get comparable values
	 * that are then compared.
	 *
	 * @param <T>      type to be compared with the Comparator
	 * @param <V>      Comparable type
	 * @param accessor Function getting a V from a T
	 */
	public static <T, V extends Comparable<V>> Comparator<T> compareUsing(Function<T, V> accessor) {
		return (x, y) -> accessor.apply(x).compareTo(accessor.apply(y));
	}

	/**
	 * Returns a Comparator combining the given comparators. The combined comparator returns the result of the first
	 * constituent comparator to not evaluate as equals (0). It returns equals if all the constituent comparators
	 * evaluate as equals.
	 *
	 * @param <T>
	 * @param comparators
	 * @return
	 */
	@SafeVarargs
	public static <T> Comparator<T> compareWithFallback(Comparator<T>... comparators) {
		return (x, y) -> {
			for (var comparator : comparators) {
				int comparison = comparator.compare(x, y);
				if (comparison != 0) {
					return comparison;
				}
			}
			return 0;
		};
	}

	/**
	 * Close a Closeable if it is not null and log any IOException it throws
	 *
	 * @param os
	 */
	public static void close(Closeable os) {
		if (os != null) {
			try {
				os.close();
			} catch (IOException e) {
				logger.error("Failed to close resource", e);
			}
		}
	}

	/**
	 * Close an AutoCloseable if it is not null and add any exception it throws to the provided list
	 *
	 * @param <X> Type of exception, the AutoCloseable is assumed to throw this when closing
	 * @param os
	 */
	public static <X extends Exception> void close(
			final Deque<X> exceptions, final AutoCloseable os, final Optional<Logger> specificLogger, final String name
	) {
		close(exceptions, Optional.ofNullable(os), specificLogger, name);
	}

	/**
	 * Close an AutoCloseable if it is present and add any exception it throws to the provided list
	 *
	 * @param <X>            Type of exception, the AutoCloseable is assumed to throw this when closing
	 * @param exceptions     List of exceptions to add to
	 * @param toCloseOpt     The object to close
	 * @param specificLogger A Logger to log an error message to when there is an error.
	 */
	@SuppressWarnings("unchecked")
	public static <X extends Exception> void close(
			final Deque<X> exceptions, final Optional<? extends AutoCloseable> toCloseOpt,
			final Optional<Logger> specificLogger, final String name
	) {
		toCloseOpt.ifPresent(toClose -> {
			try {
				specificLogger.ifPresent(l -> l.atInfo().addArgument(name).setMessage("Closing {}").log());
				toClose.close();
			} catch (Exception e) {
				specificLogger.ifPresent(
						l -> l.atError().setCause(e).addArgument(name).setMessage("Failed to close {}").log()
				);
				exceptions.add((X) e);
			}
		});
	}

	/**
	 * If the list is not empty, add all other exception to the last one in the list as suppressed exceptions and
	 * returns it.
	 *
	 * @param <X>
	 *
	 * @param os
	 */
	public static <X extends Exception> Optional<X> aggregateExceptionsAsSupressed(final Deque<X> exceptions) {
		if (exceptions.isEmpty()) {
			return Optional.empty();
		}
		var it = exceptions.descendingIterator();
		X exception = it.next();
		while (it.hasNext()) {
			exception.addSuppressed(it.next());
		}
		return Optional.of(exception);
	}

	/**
	 * Compares two Optionals of comparables of the same type, treating "empty" as equal to "empty" and before
	 * "present".
	 *
	 * @param <T> the base type of the Optional
	 * @param t1  the lhs of the comparison
	 * @param t2  the rhs of the comparison
	 * @return as described.
	 */
	public static <T extends Comparable<T>> int compareOptionals(Optional<T> t1, Optional<T> t2) {
		if (t1.isEmpty() && t2.isEmpty()) {
			return 0;
		} else if (t1.isEmpty()) {
			return -1;
		} else if (t2.isEmpty()) {
			return 1;
		} else {
			return t1.get().compareTo(t2.get());
		}
	}

	/**
	 * Create a map, allow it to be modified, then return an unmodifiable view of it.
	 *
	 * @param <K>
	 * @param <V>
	 * @param body
	 * @return
	 */
	public static <K, V> Map<K, V> constMap(Consumer<Map<K, V>> body) {
		var map = makeMap(body);
		return Collections.unmodifiableMap(map);
	}

	/**
	 * Create a map by passing every value of an enum to a function then store them in an EnumMap and make the result
	 * unmodifiable
	 *
	 * @param <K>      the enum and key to the map
	 * @param <V>      the value
	 * @param klazz    The enum type
	 * @param function function mapping the key enum to a value
	 * @return
	 */
	public static <K extends Enum<K>, V> Map<K, V> constMapFromEnumFunction(Class<K> klazz, Function<K, V> function) {
		var result = new EnumMap<K, V>(klazz);
		for (var key : klazz.getEnumConstants()) {
			result.put(key, function.apply(key));
		}
		return Collections.unmodifiableMap(result);
	}

	/**
	 * Create a map, allow it to be modified, then return it. Like {@link constMap} but doesn't make the result
	 * unmodifiable.
	 *
	 * @param <K>
	 * @param <V>
	 * @param body
	 * @return
	 */
	public static <K, V> Map<K, V> makeMap(Consumer<Map<K, V>> body) {
		var map = new HashMap<K, V>();
		body.accept(map);
		return map;
	}

	public static UtilizationVector heightVector(float small, float all) {
		return new UtilizationVector(small, all);
	}

	public static UtilizationVector heightVector() {
		return heightVector(0, 0);
	}

	public static UtilizationVector utilizationVector(float small, float all, float u1, float u2, float u3, float u4) {
		return new UtilizationVector(small, all, u1, u2, u3, u4);
	}

	public static UtilizationVector utilizationVector(float small, float u1, float u2, float u3, float u4) {
		return utilizationVector(small, u1 + u2 + u3 + u4, u1, u2, u3, u4);
	}

	public static UtilizationVector utilizationVector(float singleValue) {
		return utilizationVector(0f, singleValue, 0f, 0f, 0f, singleValue);
	}

	public static UtilizationVector utilizationVector() {
		return utilizationVector(0f);
	}

	/**
	 * Takes two iterables and returns an iterable of pairs of their entries. If they have different lengths, it stops
	 * when the first one does.
	 *
	 * @param <T>
	 * @param <U>
	 * @param iterable1
	 * @param iterable2
	 * @return
	 */
	public static <T, U> Iterable<Pair<T, U>> parallelIterate(Iterable<T> iterable1, Iterable<U> iterable2) {
		return () -> {
			var iterator1 = iterable1.iterator();
			var iterator2 = iterable2.iterator();

			return new Iterator<Pair<T, U>>() {

				@Override
				public boolean hasNext() {
					return iterator1.hasNext() && iterator2.hasNext();
				}

				@Override
				public Pair<T, U> next() {
					return new Pair<>(iterator1.next(), iterator2.next());
				}
			};
		};
	}

	/**
	 * @return true iff <code>string</code> is null or when the result of passing the first
	 *         {@code Math.min(string.length(), length)} characters of {@code string} to
	 *         {@code java.lang.String.isBlank()} would return true.
	 *
	 * @param string the String against which the check is being made
	 * @param length the length of the prefix of {@code string} that's being checked.
	 */
	public static boolean nullOrPrefixBlank(@Nullable String string, int length) {
		return string == null || (string.length() <= length && string.isBlank())
				|| (string.length() > length && string.substring(0, length).isBlank());
	}

	/**
	 * @param string the String against which the check is being made
	 * @return true iff <code>string</code> is null or {@code java.lang.String.isBlank()} would return true.
	 */
	public static boolean nullOrBlank(@Nullable String string) {
		return string == null || string.isBlank();
	}

	/**
	 * @return true iff <code>string</code> is null or {@code java.lang.String.isEmpty()} would return true.
	 *
	 * @param string the String against which the check is being made
	 */
	public static boolean nullOrEmpty(@Nullable String string) {
		return string == null || string.isEmpty();
	}

	public static boolean parsesBlankOrNonPositive(String string) {
		if (string == null || string.isBlank())
			return true;
		var value = Float.valueOf(string);
		return value != null && value <= 0;
	}

	public static <T> Optional<T> getIfPresent(List<T> list, int index) {
		if (list.size() > index)
			return Optional.of(list.get(index));
		return Optional.empty();
	}

	/**
	 * Returns the BecDefinition of the given bec zone alias, throwing an IllegalArgumentException if the alias does not
	 * identify a known Bec Zone, or <code>controlMap</code> does not contain {@code ControlKey.BEC_DEF}.
	 *
	 * @param becZoneAlias
	 * @param controlMap
	 * @return as described
	 * @throws IllegalArgumentException as described
	 */
	public static BecDefinition getBec(String becZoneAlias, Map<String, Object> controlMap)
			throws IllegalArgumentException {
		return expectParsedControl(controlMap, ControlKey.BEC_DEF, BecLookup.class).get(becZoneAlias)
				.orElseThrow(() -> new IllegalArgumentException("Reference to unexpected BEC " + becZoneAlias));
	}

	/**
	 * Returns the index of the genus with the given alias.
	 *
	 * @param genusAlias
	 * @return as described
	 */
	public static int getGenusIndex(String genusAlias, Map<String, Object> controlMap) throws IllegalArgumentException {

		return getGenusDefinition(genusAlias, controlMap).getIndex();
	}

	public static GenusDefinition getGenusDefinition(String genusAlias, Map<String, Object> controlMap) {
		return (GenusDefinition) expectParsedControl(controlMap, ControlKey.SP0_DEF, GenusDefinitionMap.class)
				.getByAlias(genusAlias);
	}

	/**
	 * Returns the value of the optional if it's present, otherwise the string "N/A"
	 *
	 * @param <T>
	 * @param value
	 * @param stringify
	 * @return as described
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static Object optNa(Optional<?> value) {
		return ((Optional) value).orElse("N/A");
	}

	/**
	 * If the Optional value is present, return its default string representation and otherwise return "N/A".
	 *
	 * @param value
	 * @return as described
	 */
	public static String optPretty(Optional<?> value) {
		return optPretty(value, Object::toString);
	}

	/**
	 * If the Optional value (of type T) is present, return the result of the given stringify function and otherwise
	 * return "N/A".
	 *
	 * @param <T>
	 * @param value
	 * @param stringify
	 * @return as described
	 */
	public static <T> String optPretty(Optional<T> value, Function<T, String> stringify) {
		return (String) optNa(value.map(stringify));
	}

	/**
	 * Render a number for a human-readable message, with grouping, at most three decimals and no trailing zeros. Use a
	 * plain <code>%d</code> or <code>%s</code> for identifiers and years, which must not be grouped.
	 *
	 * @param value the number to render
	 * @return as described
	 */
	public static String formatNumber(Number value) {
		return NumberFormat.getNumberInstance(Locale.ROOT).format(value);
	}

	/**
	 * If <code>f</code> is <code>null</code> or <code>f.isNan()</code> is true, this method returns
	 * <code>Optional.empty()</code> otherwise, <code>Optional.of(f)</code> is returned.
	 *
	 * @param f the Float to be made into an Optional
	 * @return as described.
	 */
	public static Optional<Float> optFloat(Float f) {
		assert VdypEntity.MISSING_FLOAT_VALUE.isNaN();
		if (f == null || f.isNaN()) {
			return Optional.empty();
		} else {
			return Optional.of(f);
		}
	}

	/**
	 * If <code>i</code> is <code>null</code> or <code>i</code> is <code>VdypEntity.MISSING_INTEGER_VALUE</code>, this
	 * method returns <code>Optional.empty()</code> otherwise, <code>Optional.of(f)</code> is returned.
	 *
	 * @param i the Float to be made into an Optional
	 * @return as described.
	 */
	public static Optional<Integer> optInt(Integer i) {
		if (i == null || i.equals(VdypEntity.MISSING_INTEGER_VALUE)) {
			return Optional.empty();
		} else {
			return Optional.of(i);
		}
	}

	public static <T> String prettyList(Collection<T> items, String conjunction, Function<T, String> stringify) {

		if (items.isEmpty()) {
			return "";
		}

		if (items.size() == 1) {
			return stringify.apply(items.iterator().next());
		}

		if (conjunction == null || conjunction.isEmpty()) {
			return items.stream().map(stringify).collect(Collectors.joining(", "));
		}

		if (items.size() == 2) {
			final var it = items.iterator();
			return String.format("%s %s %s", stringify.apply(it.next()), conjunction, stringify.apply(it.next()));
		}

		final var builder = new StringBuilder();
		for (var it = items.iterator(); it.hasNext();) {
			String item = stringify.apply(it.next());
			if (!builder.isEmpty()) {
				builder.append(", ");
				if (!it.hasNext()) {
					builder.append(conjunction).append(" ");
				}
			}
			builder.append(item);
		}
		return builder.toString();
	}

	/**
	 * Iterates over all but the last entry, passing them to the first consumer then passes the last entry to the second
	 * consumer
	 */
	public static <T> void eachButLast(Collection<T> items, Consumer<T> body, Consumer<T> lastBody) {
		var it = items.iterator();
		while (it.hasNext()) {
			var value = it.next();
			if (it.hasNext()) {
				body.accept(value);
			} else {
				lastBody.accept(value);
			}
		}
	}

	// The following methods replicate the structure of the arrays used by VDYP7 to aid in debugging

	public static float[] utilizationArray(
			VdypLayer layer, Function<VdypUtilizationHolder, Coefficients> accessor, UtilizationClass uc
	) {
		var result = new float[layer.getSpecies().size() + 1];
		utilizationArray(result, layer, accessor, uc);
		return result;
	}

	private static void utilizationArray(
			float[] result, VdypLayer layer, Function<VdypUtilizationHolder, Coefficients> accessor, UtilizationClass uc
	) {
		int i = 0;
		result[i++] = accessor.apply(layer).getCoe(uc.index);
		for (var spec : layer.getSpecies().values()) {
			result[i++] = accessor.apply(spec).getCoe(uc.index);
		}
	}

	public static float[][] utilizationArray(VdypLayer layer, Function<VdypUtilizationHolder, Coefficients> accessor) {
		return utilizationArrayLimited(layer, accessor, UtilizationClass.OVER225);
	}

	private static float[][] utilizationArrayLimited(
			VdypLayer layer, Function<VdypUtilizationHolder, Coefficients> accessor, UtilizationClass maxUc
	) {
		var result = new float[maxUc.index + 2][layer.getSpecies().size() + 1];

		int i = 0;

		for (var uc : UtilizationClass.values()) {
			utilizationArray(result[i++], layer, accessor, uc);
			if (uc == maxUc)
				break;
		}
		return result;
	}

	public static float[][] hlArray(VdypLayer layer) {
		return utilizationArrayLimited(layer, VdypUtilizationHolder::getLoreyHeightByUtilization, UtilizationClass.ALL);
	}

	public static float[][] dqArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getQuadraticMeanDiameterByUtilization);
	}

	public static float[][] baArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getBaseAreaByUtilization);
	}

	public static float[][] tphArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getTreesPerHectareByUtilization);
	}

	public static float[][] wsvArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getWholeStemVolumeByUtilization);
	}

	public static float[][] cuvArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getCloseUtilizationVolumeByUtilization);
	}

	public static float[][] cuvdArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getCloseUtilizationVolumeNetOfDecayByUtilization);
	}

	public static float[][] cuvdwArray(VdypLayer layer) {
		return utilizationArray(layer, VdypUtilizationHolder::getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization);
	}

	public static float[][] cuvdwbArray(VdypLayer layer) {
		return utilizationArray(
				layer, VdypUtilizationHolder::getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization
		);
	}

	public static float[] specValueArray(VdypLayer layer, Function<VdypSpecies, Object> accessor) {
		var result = new float[layer.getSpecies().size()];
		int i = 0;

		for (var spec : layer.getSpecies().values()) {
			result[i++] = Utils.optSafe(accessor.apply(spec)).map(Float.class::cast).orElse(-9f);
		}
		return result;
	}

	public static float[] specFraction(VdypLayer layer) {
		return specValueArray(layer, VdypSpecies::getFractionGenus);
	}

	/**
	 * Throw the exception contained in the optional if there is one. This exists to make it easier to handle checked
	 * exceptions inside of lambdas as an alternative to using subclasses of RuntimeExceptions as wrappers.
	 */
	public static <E extends Throwable> void throwIfPresent(Optional<E> opt) throws E {
		if (opt.isPresent()) {
			throw opt.get();
		}
	}

	@FunctionalInterface
	public static interface ExceptionalFunction<T, R, X extends Exception> {
		/**
		 * Applies this function to the given argument.
		 *
		 * @param t the function argument
		 * @return the function result
		 * @throws an exception
		 */
		R apply(T t) throws X;
	}

	@FunctionalInterface
	public static interface ExceptionalConsumer<T, X extends Exception> {
		void accept(T t) throws X;
	}

	/**
	 * Optional.map with exception handling for a single unchecked exception
	 *
	 * @param <T>
	 * @param <X>
	 * @param opt
	 * @param consumer
	 * @throws X
	 */
	@SuppressWarnings("unchecked")
	public static <T, R, X extends Exception> Optional<R> map(Optional<T> opt, ExceptionalFunction<T, R, X> function)
			throws X {
		if (opt.isEmpty()) {
			return Optional.empty();
		}
		try {
			return Optional.of(function.apply(opt.get()));
		} catch (Exception e) {
			if (e instanceof RuntimeException re) {
				throw re;
			} else {
				throw (X) e;
			}
		}
	}

	/**
	 * Optional.ifPresent with exception handling for a single unchecked exception
	 *
	 * @param <T>
	 * @param <X>
	 * @param opt
	 * @param consumer
	 * @throws X
	 */
	@SuppressWarnings("unchecked")
	public static <T, X extends Exception> void ifPresent(Optional<T> opt, ExceptionalConsumer<T, X> consumer)
			throws X {
		if (opt.isPresent()) {
			try {
				consumer.accept(opt.get());
			} catch (Exception e) {
				if (e instanceof RuntimeException re) {
					throw re;
				} else {
					throw (X) e;
				}
			}
		}
	}

	/**
	 * Get the index of the species within the layer as used in Bank. This is distinct from the species identifier
	 * index.
	 *
	 * @throws IllegalArgumentException if spec is not a species of layer
	 */
	public static <L extends BaseVdypLayer<S, I>, S extends BaseVdypSpecies<I>, I extends BaseVdypSite> int
			indexOfSpeciesWithinLayer(S spec, L layer) {
		int i = 1;
		for (var foundSpec : layer.getOrderedSpecies()) {
			if (foundSpec.getGenusIndex() == spec.getGenusIndex()) {
				return i;
			}
			i++;
		}
		throw new IllegalArgumentException(spec.toString() + " not found in " + layer.toString());
	}

	/**
	 * Get the index of the species within the layer as used in Bank. This is distinct from the species identifier
	 * index.
	 *
	 * @throws IllegalArgumentException if spec is not a species of layer
	 */
	public static int indexOfSpeciesWithinLayer(String spec, BaseVdypLayer<?, ?> layer) {
		int i = 1;
		for (var foundSpec : layer.getOrderedSpecies()) {
			if (foundSpec.getGenus().equals(spec)) {
				return i;
			}
			i++;
		}
		throw new IllegalArgumentException(spec.toString() + " not found in " + layer.toString());
	}

	/**
	 * Get a species from the layer based on the index as used by Bank. This is distinct from the species identifier
	 * index.
	 *
	 * @throws IllegalArgumentException if spec is not a species of layer
	 */
	public static <L extends BaseVdypLayer<S, I>, S extends BaseVdypSpecies<I>, I extends BaseVdypSite> S
			getSpeciesByIndexWithinLayer(L layer, int index) {
		return layer.getOrderedSpecies().get(index - 1);
	}

	public static <K extends Enum<K>, V> Map<K, V> fillNewEnumMap(K[] keys, Function<K, V> initializer) {
		@SuppressWarnings("unchecked")
		var map = new EnumMap<K, V>((Class<K>) keys[0].getClass());
		for (var key : keys) {
			map.put(key, initializer.apply(key));
		}
		return map;
	}

}
