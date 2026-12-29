package com.example.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.CallSchedule
import java.util.Calendar

private const val TAG = "CallScheduler"

object CallScheduler {
    const val ACTION_TRIGGER_CALL = "com.example.voxa.ACTION_TRIGGER_SCHEDULED_CALL"
    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_AGENT_ID = "extra_agent_id"
    const val EXTRA_AGENT_NAME = "extra_agent_name"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_TOPIC = "extra_topic"
    const val EXTRA_CALL_MODE = "extra_call_mode"
    const val EXTRA_AUTO_ANSWER_MODE = "extra_auto_answer_mode"

    fun schedule(context: Context, schedule: CallSchedule) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (!schedule.enabled || schedule.id.isBlank()) {
            cancel(context, schedule.id)
            return
        }

        val triggerAtMillis = computeNextTriggerMillis(schedule)
        val pendingIntent = buildPendingIntent(context, schedule)

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            }
            Log.d(TAG, "Scheduled call '${schedule.title}' for $triggerAtMillis (exact=$canExact)")
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm denied; falling back to inexact allowWhileIdle", e)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
        }
    }

    fun scheduleSnooze(
        context: Context,
        scheduleId: String,
        agentId: String,
        agentName: String,
        title: String,
        topic: String,
        callMode: String,
        delayMinutes: Int = 5,
    ) {
        val temp = CallSchedule(
            id = if (scheduleId.isBlank()) "snooze_$agentId" else "${scheduleId}_snooze",
            agentId = agentId,
            agentName = agentName,
            title = "$title (Snoozed)",
            topic = topic,
            callMode = callMode,
            enabled = true,
        )
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        val pi = buildPendingIntent(context, temp)
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule snooze", e)
        }
    }

    fun cancel(context: Context, scheduleId: String) {
        if (scheduleId.isBlank()) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ScheduledCallReceiver::class.java).apply {
            action = ACTION_TRIGGER_CALL
        }
        val pi = PendingIntent.getBroadcast(
            context,
            scheduleId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun computeNextTriggerMillis(schedule: CallSchedule, nowMillis: Long = System.currentTimeMillis()): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, schedule.hour.toInt().coerceIn(0, 23))
            set(Calendar.MINUTE, schedule.minute.toInt().coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val allowedDays = schedule.daysOfWeek.map { it.toInt() }.filter { it in 1..7 }.toSet()
        if (allowedDays.isEmpty()) {
            if (!target.after(now)) {
                target.add(Calendar.DAY_OF_YEAR, 1)
            }
            return target.timeInMillis
        }

        for (offset in 0..7) {
            val candidate = (target.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val isoDay = calendarDayToIso(candidate.get(Calendar.DAY_OF_WEEK))
            if (isoDay in allowedDays && candidate.after(now)) {
                return candidate.timeInMillis
            }
        }
        target.add(Calendar.DAY_OF_YEAR, 1)
        return target.timeInMillis
    }

    fun formatCountdown(targetMillis: Long): String {
        val diffMs = (targetMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val totalMinutes = diffMs / 60_000L
        val days = totalMinutes / (60 * 24)
        val hours = (totalMinutes % (60 * 24)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0 -> "in ${days}d ${hours}h"
            hours > 0 -> "in ${hours}h ${minutes}m"
            minutes > 0 -> "in ${minutes}m"
            else -> "in < 1m"
        }
    }

    private fun calendarDayToIso(day: Int): Int = when (day) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    private fun buildPendingIntent(context: Context, schedule: CallSchedule): PendingIntent {
        val intent = Intent(context, ScheduledCallReceiver::class.java).apply {
            action = ACTION_TRIGGER_CALL
            putExtra(EXTRA_SCHEDULE_ID, schedule.id)
            putExtra(EXTRA_AGENT_ID, schedule.agentId)
            putExtra(EXTRA_AGENT_NAME, schedule.agentName)
            putExtra(EXTRA_TITLE, schedule.title)
            putExtra(EXTRA_TOPIC, schedule.topic)
            putExtra(EXTRA_CALL_MODE, schedule.callMode)
        }
        return PendingIntent.getBroadcast(
            context,
            schedule.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
