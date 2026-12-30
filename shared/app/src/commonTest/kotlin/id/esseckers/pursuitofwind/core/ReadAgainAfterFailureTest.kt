package id.esseckers.pursuitofwind.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ReadAgainAfterFailureTest {
    @Test
    fun `a flow goes on after a failure and says that it failed`() =
        runTest {
            var reads = 0
            var failures = 0
            val storage =
                flow {
                    reads++
                    emit(reads)
                    if (reads < 3) error("The disk is busy")
                    emit(100)
                }

            assertEquals(listOf(1, 2, 3, 100), storage.readAgainAfterFailure("Test") { failures++ }.take(4).toList())
            assertEquals(2, failures)
            // One second after the first failure and two after the second.
            assertEquals(3_000, currentTime)
        }

    @Test
    fun `the pauses grow to about a minute and no further`() =
        runTest {
            var reads = 0
            val storage =
                flow {
                    if (++reads <= 9) error("The disk is broken")
                    emit(reads)
                }

            assertEquals(10, storage.readAgainAfterFailure("Test").first())
            assertEquals((1 + 2 + 4 + 8 + 16 + 32 + 3 * 64) * 1_000L, currentTime)
        }
}
