package com.vocamoney.domain.parser

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Turns "sáng nay" / "hôm qua" into an instant using the device time zone (PRD §9: the time is
 * derived from the request context, never invented by the parser).
 */
object RelativeDateResolver {
    private val MORNING = LocalTime.of(8, 0)

    fun resolve(relative: RelativeDate, context: ParseContext): Long {
        val zone = ZoneId.of(context.zoneId)
        val now = Instant.ofEpochMilli(context.nowUtcMillis).atZone(zone)
        val resolved = when (relative) {
            RelativeDate.NONE -> now
            // "Sáng nay" said in the afternoon means this morning; said at 7:00 it means now.
            RelativeDate.TODAY_MORNING -> if (now.toLocalTime().isAfter(MORNING)) now.with(MORNING) else now
            RelativeDate.YESTERDAY -> now.minusDays(1)
        }
        return resolved.toInstant().toEpochMilli()
    }
}
