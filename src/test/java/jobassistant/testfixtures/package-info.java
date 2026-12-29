/**
 * Shared test doubles and test data builders (TDD.md sections 3 and 4).
 *
 * <p>Maven has no separate test-fixtures source set, so this package plays that
 * role: fakes such as {@code ScriptedChatModel} or {@code MutableClock} and
 * builders such as {@code anEvidence()} live here and are used by unit, use case,
 * UI and acceptance tests alike. Nothing in {@code src/main} may depend on it.
 */
package jobassistant.testfixtures;
