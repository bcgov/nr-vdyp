package ca.bc.gov.nrs.vdyp.common;

import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.coe;
import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.notPresent;
import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.present;
import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.suppresses;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.easymock.EasyMock;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.model.LayerType;
import ca.bc.gov.nrs.vdyp.model.VdypLayer;

class UtilsTest {

	@Nested
	class SingletonOrEmpty {
		@Test
		void testForNull() {
			var result = Utils.singletonOrEmpty(null);
			assertThat(result, Matchers.empty());
		}

		@Test
		void testForNonNull() {
			var result = Utils.singletonOrEmpty("X");
			assertThat(result, Matchers.contains("X"));
		}
	}

	@Nested
	class ExpectParsedControl {

		@Test
		void testMissing() {
			var ex = assertThrows(
					IllegalStateException.class,
					() -> Utils.expectParsedControl(Collections.emptyMap(), "NOT_PRESENT", Integer.class)
			);
			assertThat(
					ex, hasProperty("message", stringContainsInOrder("Expected control map to have", "NOT_PRESENT"))
			);
		}

		@Test
		void testWrongType() {
			var ex = assertThrows(
					IllegalStateException.class,
					() -> Utils.expectParsedControl(
							Collections.singletonMap("WRONG_TYPE", 2d), "WRONG_TYPE", Integer.class
					)
			);
			assertThat(
					ex,
					hasProperty(
							"message",
							stringContainsInOrder(
									"Expected control map entry", "WRONG_TYPE", "to be", "Integer", "was", "Double"
							)
					)
			);
		}

		@Test
		void testStillString() {
			var ex = assertThrows(
					IllegalStateException.class,
					() -> Utils.expectParsedControl(
							Collections.singletonMap("WRONG_TYPE", "UNPARSED"), "WRONG_TYPE", Integer.class
					)
			);
			assertThat(
					ex,
					hasProperty(
							"message",
							stringContainsInOrder(
									"Expected control map entry", "WRONG_TYPE", "to be parsed but was still a String"
							)
					)
			);
		}

		@Test
		void testPresent() {
			var result = Utils.expectParsedControl(Collections.singletonMap("PRESENT", 2), "PRESENT", Integer.class);
			assertThat(result, is(2));
		}

		@Test
		void testPresentString() {
			var result = Utils.expectParsedControl(Collections.singletonMap("PRESENT", "X"), "PRESENT", String.class);
			assertThat(result, is("X"));
		}
	}

	@Test
	void testCompareUsing() {
		var unit = Utils.compareUsing((String s) -> s.substring(1, 2)); // Compares Strings by their second character.

		var list = new ArrayList<>(List.of("12", "21", "33"));
		list.sort(unit);

		assertThat(list, Matchers.contains("21", "12", "33"));

	}

	@Test
	void testConstMap() {
		var unit = Utils.<String, String>constMap((x) -> {
			x.put("TEST", "VALUE");
		});

		assertThat(unit, hasEntry("TEST", "VALUE"));

		assertThrows(UnsupportedOperationException.class, () -> unit.put("TEST", "CHANGED"));
		assertThrows(UnsupportedOperationException.class, () -> unit.put("ANOTHER", "VALUE"));
	}

	static enum TestEnum {
		A, B, C
	}

	@Test
	void testConstMapFromEnumFunction() {
		Function<TestEnum, String> func = EasyMock.createMock(Function.class);
		EasyMock.expect(func.apply(TestEnum.A)).andReturn("Test A").once();
		EasyMock.expect(func.apply(TestEnum.B)).andReturn("Test B").once();
		EasyMock.expect(func.apply(TestEnum.C)).andReturn("Test C").once();
		EasyMock.replay(func);
		var unit = Utils.constMapFromEnumFunction(TestEnum.class, func);

		assertThat(unit, aMapWithSize(3));
		assertThat(unit, hasEntry(TestEnum.A, "Test A"));
		assertThat(unit, hasEntry(TestEnum.B, "Test B"));
		assertThat(unit, hasEntry(TestEnum.C, "Test C"));

		assertThrows(UnsupportedOperationException.class, () -> unit.put(TestEnum.A, "CHANGED"));
		assertThrows(UnsupportedOperationException.class, () -> unit.put(TestEnum.B, "VALUE"));
		assertThrows(UnsupportedOperationException.class, () -> unit.put(TestEnum.C, "NOPE"));
	}

	@Nested
	class UtilizationVector {
		@Test
		void testFromSingleValue() {
			var unit = Utils.utilizationVector(5f);
			assertThat(unit, coe(-1, 0f, 5f, 0f, 0f, 0f, 5f));
		}
	}

	@Nested
	class UtilizationVectorAsArray {
		@Test
		void testFromSingleValue() {
			var layer = VdypLayer.build(lb -> {
				lb.polygonIdentifier("Test", 2024);
				lb.layerType(LayerType.PRIMARY);

				lb.baseAreaByUtilization(0.7f, 0.9f, 1.1f, 1.3f, 1.5f);

				lb.addSpecies(sb -> {
					sb.genus("B", 3);
					sb.baseArea(0.1f, 0.2f, 0.3f, 0.4f, 0.5f);
					sb.percentGenus(40);
					sb.volumeGroup(42);
					sb.decayGroup(42);
					sb.breakageGroup(42);
				});
				lb.addSpecies(sb -> {
					sb.genus("C", 4);
					sb.baseArea(0.6f, 0.7f, 0.8f, 0.9f, 1f);
					sb.percentGenus(60);
					sb.volumeGroup(42);
					sb.decayGroup(42);
					sb.breakageGroup(42);
				});
			});
			var unit = Utils.baArray(layer);
			assertThat(
					unit, equalTo(
							new float[][] { //
									{ 0.7f, 0.1f, 0.6f }, //
									{ 4.8f, 1.4f, 3.4f }, //
									{ 0.9f, 0.2f, 0.7f }, //
									{ 1.1f, 0.3f, 0.8f }, //
									{ 1.3f, 0.4f, 0.9f }, //
									{ 1.5f, 0.5f, 1.0f } //
							}
					)
			);
		}
	}

	@Nested
	class PrettyList {
		@Test
		void single() {
			var result = Utils.prettyList(List.of("test"), "and", Object::toString);
			assertThat(result, equalTo("test"));
		}

		@Test
		void empty() {
			var result = Utils.prettyList(List.of(), "and", Object::toString);
			assertThat(result, equalTo(""));
		}

		@Test
		void two() {
			var result = Utils.prettyList(List.of("test1", "test2"), "and", Object::toString);
			assertThat(result, equalTo("test1 and test2"));
		}

		@Test
		void twoNullConjunction() {
			var result = Utils.prettyList(List.of("test1", "test2"), null, Object::toString);
			assertThat(result, equalTo("test1, test2"));
		}

		@Test
		void threeNullConjunction() {
			var result = Utils.prettyList(List.of("test1", "test2", "test3"), null, Object::toString);
			assertThat(result, equalTo("test1, test2, test3"));
		}

		@Test
		void twoEmptyConjunction() {
			var result = Utils.prettyList(List.of("test1", "test2"), "", Object::toString);
			assertThat(result, equalTo("test1, test2"));
		}

		@Test
		void threeEmptyConjunction() {
			var result = Utils.prettyList(List.of("test1", "test2", "test3"), "", Object::toString);
			assertThat(result, equalTo("test1, test2, test3"));
		}

		@Test
		void three() {
			var result = Utils.prettyList(List.of("test1", "test2", "test3"), "and", Object::toString);
			assertThat(result, equalTo("test1, test2, and test3"));
		}
	}

	@Nested
	class IO {

		@Nested
		class Close {

			@Test
			void simple() throws Exception {
				var em = EasyMock.createControl();
				Closeable toClose = em.mock(Closeable.class);

				toClose.close();
				EasyMock.expectLastCall().once();

				em.replay();

				assertDoesNotThrow(() -> {
					Utils.close(toClose);
				});

				em.verify();
			}

			@Test
			void aggregateNoThrow() throws Exception {
				var em = EasyMock.createControl();
				Closeable toClose = em.mock(Closeable.class);

				toClose.close();
				EasyMock.expectLastCall().once();

				em.replay();
				Deque<IOException> list = new LinkedList<>();

				Utils.close(list, toClose, Optional.empty(), "test");

				assertThat(list, Matchers.iterableWithSize(0));

				assertDoesNotThrow(() -> {
					Utils.aggregateExceptionsAsSupressed(list);
				});

				em.verify();
			}

			@Test
			void aggregateThrow() throws Exception {
				var em = EasyMock.createControl();
				Closeable toClose = em.mock(Closeable.class);

				toClose.close();
				final IOException ex = new IOException("This is a test");
				EasyMock.expectLastCall().andThrow(ex).once();

				em.replay();
				Deque<IOException> list = new LinkedList<>();

				Utils.close(list, toClose, Optional.empty(), "test");

				assertThat(list, Matchers.iterableWithSize(1));

				assertThat(Utils.aggregateExceptionsAsSupressed(list), present(sameInstance(ex)));

				em.verify();
			}

			@Test
			void aggregateMultiple() throws Exception {
				var em = EasyMock.createControl();
				Closeable toClose1 = em.mock(Closeable.class);
				Closeable toClose2 = em.mock(Closeable.class);

				final IOException ex1 = new IOException("This is a test 1");
				final IOException ex2 = new IOException("This is a test 2");

				toClose1.close();
				EasyMock.expectLastCall().andThrow(ex1).once();

				toClose2.close();
				EasyMock.expectLastCall().andThrow(ex2).once();

				em.replay();
				Deque<IOException> list = new LinkedList<>();

				Utils.close(list, toClose1, Optional.empty(), "test 1");
				Utils.close(list, toClose2, Optional.empty(), "test 2");

				assertThat(list, Matchers.iterableWithSize(2));

				assertThat(
						Utils.aggregateExceptionsAsSupressed(list),
						present(allOf(sameInstance(ex2), suppresses(sameInstance(ex1))))
				);

				em.verify();
			}

		}

	}

	@Nested
	class Exceptions {
		@Nested
		class OptionalHelpers {
			@Nested
			class Map {
				@Test
				void empty() {
					var result = Utils.map(Optional.empty(), (x) -> {
						fail("Should not be called");
						return null;
					});
					assertThat(result, notPresent());
				}

				@Test
				void success() {
					var result = Utils.map(Optional.of("input"), (x) -> {
						assertThat(x, is("input"));
						return "output";
					});
					assertThat(result, present(is("output")));
				}

				@Test
				void checkedException() {
					assertThrows(IOException.class, () -> Utils.map(Optional.of("input"), (x) -> {
						assertThat(x, is("input"));
						throw new IOException();
					}));

				}

				@Test
				void uncheckedException() {
					assertThrows(IllegalStateException.class, () -> Utils.map(Optional.of("input"), (x) -> {
						assertThat(x, is("input"));
						throw new IllegalStateException();
					}));

				}
			}

			@Nested
			class IfPresent {
				@Test
				void empty() {
					Utils.ifPresent(Optional.empty(), (x) -> {
						fail("Should not be called");
					});
				}

				@Test
				void success() {
					AtomicInteger calls = new AtomicInteger();
					Utils.ifPresent(Optional.of("input"), (x) -> {
						assertThat(x, is("input"));
						calls.incrementAndGet();
					});

					assertThat("should be called once", calls.get(), is(1));
				}

				@Test
				void checkedException() {
					AtomicInteger calls = new AtomicInteger();

					assertThrows(IOException.class, () -> Utils.ifPresent(Optional.of("input"), (x) -> {
						assertThat(x, is("input"));
						calls.incrementAndGet();
						throw new IOException();
					}));

					assertThat("should be called once", calls.get(), is(1));

				}

				@Test
				void uncheckedException() {
					AtomicInteger calls = new AtomicInteger();

					assertThrows(IllegalStateException.class, () -> Utils.ifPresent(Optional.of("input"), (x) -> {
						assertThat(x, is("input"));
						calls.incrementAndGet();
						throw new IllegalStateException();
					}));

					assertThat("should be called once", calls.get(), is(1));

				}
			}
		}
	}
}
