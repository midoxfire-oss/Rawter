package com.example

import com.example.data.network.ScheduleEvaluator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleEvaluatorTest {
  private fun at(dayOfWeek: Int, hour: Int): Long =
    Calendar.getInstance().apply {
      set(Calendar.DAY_OF_WEEK, dayOfWeek)
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
    }.timeInMillis

  @Test fun overnightWindowBlocksLateAndEarly() {
    val all = ScheduleEvaluator.ALL_DAYS_MASK
    assertTrue(ScheduleEvaluator.isInBlockedWindow(22, 0, 6, 0, all, at(Calendar.MONDAY, 23)))
    assertTrue(ScheduleEvaluator.isInBlockedWindow(22, 0, 6, 0, all, at(Calendar.TUESDAY, 5)))
    assertFalse(ScheduleEvaluator.isInBlockedWindow(22, 0, 6, 0, all, at(Calendar.MONDAY, 12)))
  }

  @Test fun zeroDaysNeverBlocks() {
    assertFalse(ScheduleEvaluator.isInBlockedWindow(0, 0, 23, 59, 0, at(Calendar.MONDAY, 12)))
  }
}
