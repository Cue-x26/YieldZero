package com.yieldzero.prototype.sync

import com.yieldzero.prototype.sync.engine.HLC
import com.yieldzero.prototype.sync.engine.HlcClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Verifies Hybrid Logical Clock (HLC) properties:
 * 1. Monotonic advancement.
 * 2. Causal ordering across distributed nodes.
 * 3. Deterministic tie-breaking via device ID.
 * 4. Skew drift rejection (> 60s).
 * 5. String formatting and parsing round-trip.
 */
class HlcClockTest {

    @Test
    fun testHlcFormattingAndParsing() {
        val original = HLC(1732687200000L, 42, "dev-cachyos-01")
        val formatted = original.toString()
        val parsed = HLC.parse(formatted)
        assertEquals(original.l, parsed.l)
        assertEquals(original.c, parsed.c)
        assertEquals(original.d, parsed.d)
        assertEquals(original, parsed)
    }

    @Test
    fun testDeterministicTieBreaking() {
        val hlcA = HLC(1000L, 0, "device-A")
        val hlcB = HLC(1000L, 0, "device-B")
        assertTrue(hlcB > hlcA, "device-B should win lexicographical tie-break over device-A")
    }

    @Test
    fun testMonotonicityAndLocalAdvance() {
        val clock = HlcClock("dev-test")
        val t1 = clock.now(1000L)
        val t2 = clock.now(1000L) // same millisecond
        val t3 = clock.now(1001L) // next millisecond

        assertEquals(1000L, t1.l)
        assertEquals(0, t1.c)

        assertEquals(1000L, t2.l)
        assertEquals(1, t2.c)

        assertEquals(1001L, t3.l)
        assertEquals(0, t3.c)

        assertTrue(t2 > t1)
        assertTrue(t3 > t2)
    }

    @Test
    fun testReceiveConvergence() {
        val clockA = HlcClock("node-A")
        val clockB = HlcClock("node-B")

        val eventA = clockA.now(1000L)
        val eventB = clockB.onReceive(eventA, 1000L)

        assertTrue(eventB > eventA, "B's clock after receiving A's event must be strictly greater than A")
        assertEquals(1, eventB.c)
    }

    @Test
    fun testDriftRejection() {
        val clock = HlcClock("node-local")
        val futureHlc = HLC(System.currentTimeMillis() + 70_000L, 0, "node-rogue")

        assertFailsWith<IllegalStateException> {
            clock.onReceive(futureHlc, System.currentTimeMillis())
        }
    }
}
