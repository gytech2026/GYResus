package com.gytech.gyresus.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MetronomeSchedulerTest {
    @Test
    fun beatsAreComputedFromAnchorWithoutAccumulatedDrift() {
        val anchor = 123_456L
        val scheduler = MetronomeScheduler(110, anchor)
        val seen = mutableListOf<Beat>()
        // Fake clock advances in 10 ms steps for 10 minutes. Polling is deliberately coarse and
        // irregular relative to the 545.45 ms beat period.
        var now = anchor - 50
        while (now <= anchor + 600_000L) {
            seen += scheduler.poll(now)
            now += 10
        }
        assertThat(seen.first().index).isEqualTo(0)
        assertThat(seen.first().atMs).isEqualTo(anchor)
        assertThat(seen.size).isAtLeast(1100)
        seen.zipWithNext().forEach { (a, b) ->
            assertThat(b.index).isEqualTo(a.index + 1)
            assertThat(b.atMs).isEqualTo(anchor + Math.round(b.index * 60_000.0 / 110.0))
        }
        // Rounding is applied to the absolute index, not to each interval. This is why the
        // 545/546 ms alternation never accumulates an offset at ten minutes.
        assertThat(seen.last().atMs - anchor).isEqualTo(Math.round(seen.last().index * 60_000.0 / 110.0))
        assertThat(seen.last().atMs - anchor).isEqualTo(600_000L)
        assertThat(seen.map { it.atMs }.toSet().size).isAtLeast(1000)
    }

    @Test
    fun noBeatIsReturnedBeforeAnchorAndLargeJumpReturnsEveryDueBeat() {
        val scheduler = MetronomeScheduler(120, anchorMs = 1_000)
        assertThat(scheduler.poll(999)).isEmpty()
        assertThat(scheduler.nextIndex()).isEqualTo(0)
        val due = scheduler.poll(1_000 + 60_000)
        assertThat(due).hasSize(121)
        assertThat(due.first().atMs).isEqualTo(1_000)
        assertThat(due.last().atMs).isEqualTo(61_000)
        assertThat(scheduler.nextBeatAtMs()).isEqualTo(61_500)
        assertThat(scheduler.intervalMs()).isEqualTo(500.0)
    }

    @Test
    fun roundBoundaryCanBeEnforcedByCallerUsingBeatIndex() {
        val scheduler = MetronomeScheduler(110, anchorMs = 0)
        val beats = scheduler.poll(20_000)
        val round = beats.takeWhile { it.index < 30 }
        assertThat(round).hasSize(30)
        assertThat(round.last().index).isEqualTo(29)
        assertThat(round.last().atMs).isEqualTo(15_818)
        // Index 30 exists mathematically at the compression-window boundary, but the coordinator
        // caps playback at compressionsInRound so a 31st beat is never audible.
        assertThat(scheduler.beatTimeMs(30)).isEqualTo(16_364)
        assertThat(beats.first { it.index == 30 }.atMs).isEqualTo(16_364)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroBpmIsRejected() {
        MetronomeScheduler(0, 0)
    }
}

