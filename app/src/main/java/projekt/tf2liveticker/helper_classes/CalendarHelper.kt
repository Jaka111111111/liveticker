package projekt.tf2liveticker.helper_classes

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class CalendarHelper {
    fun buildDateStringDDMMYY(timestamp: Long): String {
        val sdf =  DateTimeFormatter.ofPattern("dd.MM.yy\nHH:mm")
        val timestampAsDateString = sdf
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(timestamp)).toString()
        return timestampAsDateString
    }

    fun buildRelativeDayString(timestamp: Long): String {
        val sdf =  DateTimeFormatter.ofPattern("HH:mm")
        val timestampAsDateString = sdf
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(timestamp)).toString()
        return getRelativeDay(timestamp) + timestampAsDateString
    }

    val relativeDayList = arrayOf("today at ", "yesterday at ", " days ago at ")

    fun getRelativeDay(timestamp: Long): String {
        val sdf = DateTimeFormatter.ofPattern("D")

        val timestampAsDayOfYear = sdf.withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(timestamp)).toInt()

        val todayAsDayOfYear = sdf.withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(System.currentTimeMillis() / 1000)).toInt()

        val day = todayAsDayOfYear - timestampAsDayOfYear
        if (day < 2) {
            return relativeDayList[day]
        }
        else {
            return day.toString() + relativeDayList[2]
        }
    }
}