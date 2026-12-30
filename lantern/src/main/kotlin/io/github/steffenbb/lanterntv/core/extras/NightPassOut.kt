package io.github.steffenbb.lanterntv.core.extras

import java.time.LocalTime

/**
 * "Ser du stadig med?": the players ask after a run of autoplayed episodes
 * (the profile's setting, 3 by default); late at night, from 23:00 to 05:00,
 * after 2 at most. Used by the forked players' pass-out guard.
 */
object NightPassOut {
    const val NIGHT_THRESHOLD = 2

    fun threshold(setting: Int, now: LocalTime = LocalTime.now()): Int =
        if (setting > 0 && isNight(now)) minOf(setting, NIGHT_THRESHOLD) else setting

    fun isNight(now: LocalTime): Boolean = now.hour >= 23 || now.hour < 5

    /** Whether the next autoplay waits for the question, after [autoplays] in a row. */
    fun asks(setting: Int, autoplays: Int, now: LocalTime = LocalTime.now()): Boolean =
        threshold(setting, now).let { it > 0 && autoplays >= it }
}
