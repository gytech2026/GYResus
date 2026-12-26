package com.gytech.gyresus.audio

import kotlin.math.roundToLong

data class Beat(val index: Int, val atMs: Long)

/**
 * Pure, absolute-time metronome scheduler. Beat times are computed from the anchor rather than
 * accumulated delays, so fake-clock tests and real playback do not drift.
 */
class MetronomeScheduler(
    val bpm: Int,
    val anchorMs: Long,
) {
    init {
        require(bpm > 0) { "bpm must be positive" }
    }

    private var nextIndex: Int = 0

    fun beatTimeMs(index: Int): Long {
        require(index >= 0) { "index must be non-negative" }
        return anchorMs + (index * 60_000.0 / bpm).roundToLong()
    }

    fun nextBeatAtMs(): Long = beatTimeMs(nextIndex)
    fun nextIndex(): Int = nextIndex

    /** Returns every beat due at or before [nowMs]. Callers may cap returned beats to a round. */
    fun poll(nowMs: Long): List<Beat> {
        if (nowMs < anchorMs) return emptyList()
        val due = mutableListOf<Beat>()
        while (beatTimeMs(nextIndex) <= nowMs) {
            due += Beat(nextIndex, beatTimeMs(nextIndex))
            nextIndex++
        }
        return due
    }

    fun intervalMs(): Double = 60_000.0 / bpm
}
