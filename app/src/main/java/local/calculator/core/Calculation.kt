// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import local.calculator.exact.BoundedRational
import local.calculator.exact.Real
import local.calculator.exact.UnifiedReal
import kotlin.coroutines.resume

/** What became of a formula. */
sealed interface Outcome {
    data class Result(val digits: Digits) : Outcome

    enum class Failure : Outcome {
        /** Not a formula. */
        Syntax,
        DivisionByZero,

        /** There is no such number, as with the root of −1. */
        Undefined,

        /** It took too long. */
        TooLong,

        /** The number has more digits than can be shown. */
        TooLarge,

        /** Far too large or too small, as also with a division by something that is zero as far as can be told. */
        OutOfRange,
    }
}

/** Works out formulas, each on a thread of its own that is stopped when nobody waits for it any more. */
object Calculation {
    /** For what is shown while the user types. */
    const val QUICK = 1_000L

    /** For what the user asked for, and once more for when they said that it may take long. */
    const val NORMAL = 5_000L
    const val LONG = 60_000L

    private const val STACK = 16L * 1024 * 1024

    /** The result of [formula], with its first digits ready to show. */
    suspend fun run(formula: Formula, degrees: Boolean, timeout: Long): Outcome =
        compute(timeout) { evaluate(formula, degrees) } ?: Outcome.Failure.TooLong

    /** Runs [block], which has to end when its thread is interrupted, or gives null after [timeout] ms. */
    suspend fun <T : Any> compute(timeout: Long, block: () -> T): T? = withTimeoutOrNull(timeout) {
        suspendCancellableCoroutine { waiting ->
            // Formulas in formulas, and long chains of operations, need more stack than a usual thread has.
            val worker = Thread(null, {
                val result = runCatching(block)
                if (waiting.isActive) waiting.resume(result)
            }, "calculation", STACK)
            waiting.invokeOnCancellation { worker.interrupt() }
            worker.isDaemon = true
            worker.start()
        }.getOrThrow()
    }

    /** About 72,000 digits: turning more of them into decimal ones takes long, and cannot be stopped. */
    private const val MOST_BITS = 240_000

    /** Works out [formula] on this thread. */
    fun evaluate(formula: Formula, degrees: Boolean): Outcome = try {
        val real = Evaluation(formula, degrees).result()
        if (real.approxWholeNumberBitsGreaterThan(MOST_BITS)) Outcome.Failure.TooLarge
        else Outcome.Result(Digits(real).also { it.short() })
    } catch (_: SyntaxException) {
        Outcome.Failure.Syntax
    } catch (_: TooLargeException) {
        Outcome.Failure.TooLarge
    } catch (_: UnifiedReal.ZeroDivisionException) {
        Outcome.Failure.DivisionByZero
    } catch (_: BoundedRational.ZeroDivisionException) {
        Outcome.Failure.DivisionByZero
    } catch (_: ArithmeticException) {
        Outcome.Failure.Undefined
    } catch (_: Real.PrecisionOverflow) {
        Outcome.Failure.OutOfRange
    } catch (_: Real.Aborted) {
        Outcome.Failure.TooLong
    } catch (_: StackOverflowError) {
        Outcome.Failure.TooLong
    } catch (_: OutOfMemoryError) {
        Outcome.Failure.TooLong
    }
}
