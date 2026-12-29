package com.example.scheduler

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class ScheduledCallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CallScheduler.ACTION_TRIGGER_CALL) return

        val scheduleId = intent.getStringExtra(CallScheduler.EXTRA_SCHEDULE_ID).orEmpty()
        val agentId = intent.getStringExtra(CallScheduler.EXTRA_AGENT_ID).orEmpty()
        val agentName = intent.getStringExtra(CallScheduler.EXTRA_AGENT_NAME).orEmpty().ifBlank { "Voxa AI" }
        val title = intent.getStringExtra(CallScheduler.EXTRA_TITLE).orEmpty().ifBlank { "Scheduled AI Call" }
        val topic = intent.getStringExtra(CallScheduler.EXTRA_TOPIC).orEmpty()
        val callMode = intent.getStringExtra(CallScheduler.EXTRA_CALL_MODE).orEmpty().ifBlank { "VOICE" }

        ensureChannel(context)

        val openCallIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(CallScheduler.EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(CallScheduler.EXTRA_AGENT_ID, agentId)
            putExtra(CallScheduler.EXTRA_AGENT_NAME, agentName)
            putExtra(CallScheduler.EXTRA_TITLE, title)
            putExtra(CallScheduler.EXTRA_TOPIC, topic)
            putExtra(CallScheduler.EXTRA_CALL_MODE, callMode)
        }

        val answerVoiceIntent = Intent(openCallIntent).apply {
            putExtra(CallScheduler.EXTRA_AUTO_ANSWER_MODE, "VOICE")
        }
        val answerVideoIntent = Intent(openCallIntent).apply {
            putExtra(CallScheduler.EXTRA_AUTO_ANSWER_MODE, "VIDEO")
        }

        val reqBase = (scheduleId.ifBlank { agentId }).hashCode()
        val fullScreenPi = PendingIntent.getActivity(
            context,
            reqBase,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val voicePi = PendingIntent.getActivity(
            context,
            reqBase + 1,
            answerVoiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val videoPi = PendingIntent.getActivity(
            context,
            reqBase + 2,
            answerVideoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val subtitle = topic.ifBlank {
            if (callMode == "VIDEO") "Incoming live video call" else "Incoming live voice call"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$agentName is calling")
            .setContentText(subtitle)
            .setSubText(title)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setOngoing(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(0, "Answer Voice", voicePi)
            .addAction(0, "Answer Video", videoPi)
            .build()

        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.notify(reqBase, notification)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Scheduled AI Calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Incoming automatic voice and video calls from your Voxa AI agents"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
                setSound(
                    ringtone,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "voxa_scheduled_calls"
    }
}
