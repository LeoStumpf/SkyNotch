package io.github.leostumpf.staralarm.sky

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Stündliche Bewölkung (%), Schlüssel = Stundenbeginn in ms (UTC). */
@Serializable
data class Weather(val fetchedAt: Long, val cloudByHour: Map<Long, Int>) {
    fun average(from: Long, to: Long): Int? {
        val h0 = from / HOUR * HOUR
        val values = generateSequence(h0) { it + HOUR }.takeWhile { it <= to }.mapNotNull { cloudByHour[it] }.toList()
        return if (values.isEmpty()) null else values.average().roundToInt()
    }

    companion object {
        const val HOUR = 3_600_000L
    }
}
