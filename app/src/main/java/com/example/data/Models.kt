package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val MAX_AGENTS_LIMIT = 20

enum class AgentRoleCategory(val label: String, val subtitle: String) {
    FRIEND("Friend", "Warm everyday companion"),
    COMPANY("Company", "Business & operations advisor"),
    COACH("Coach", "Goals, habits & accountability"),
    TUTOR("Tutor", "Study & deep explanations"),
    DEVELOPER("Developer", "Code, architecture & debugging"),
    CREATIVE("Creative", "Writing, ideas & branding"),
    SUPPORT("Support", "Customer care & scripts"),
    PLANNER("Planner", "Daily schedules & prioritization"),
    WELLNESS("Wellness", "Calm check-ins & reflection"),
    CUSTOM("Custom", "Anything you imagine");

    companion object {
        fun fromRaw(raw: String): AgentRoleCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CUSTOM
    }
}

enum class VoiceStyle(val label: String, val pitch: Float, val rateMultiplier: Float, val description: String) {
    NOVA("Nova", 1.08f, 1.02f, "Bright & friendly"),
    ORION("Orion", 0.88f, 0.98f, "Deep & composed"),
    LYRA("Lyra", 1.15f, 1.05f, "Warm & expressive"),
    ATLAS("Atlas", 0.82f, 0.95f, "Executive & steady"),
    PULSE("Pulse", 1.02f, 1.10f, "Fast & energetic"),
    SERENE("Serene", 0.96f, 0.90f, "Calm & soothing");

    companion object {
        fun fromRaw(raw: String): VoiceStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOVA
    }
}

enum class ColorToken(val label: String) {
    CYAN("Cyan"),
    INDIGO("Indigo"),
    CORAL("Coral"),
    EMERALD("Emerald"),
    AMBER("Amber"),
    VIOLET("Violet");

    companion object {
        fun fromRaw(raw: String): ColorToken =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CYAN
    }
}

enum class CallMode(val label: String) {
    VOICE("Voice"),
    VIDEO("Video");

    companion object {
        fun fromRaw(raw: String): CallMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VOICE
    }
}

enum class ThreadMode(val label: String) {
    VOICE("Voice"),
    VIDEO("Video"),
    CHAT("Chat");

    companion object {
        fun fromRaw(raw: String): ThreadMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CHAT
    }
}

enum class TaskStatus(val label: String) {
    PENDING("Queued"),
    RUNNING("Running"),
    COMPLETED("Done"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String): TaskStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val displayName: String = "",
    val defaultVideoOn: Boolean = true,
    val defaultSpeechRate: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Agent(
    @DocumentId val id: String = "",
    val name: String = "",
    val roleCategory: String = AgentRoleCategory.FRIEND.name,
    val tagline: String = "",
    val personaPrompt: String = "",
    val companyName: String = "",
    val voiceStyle: String = VoiceStyle.NOVA.name,
    val colorToken: String = ColorToken.CYAN.name,
    val videoDefault: Boolean = true,
    val greeting: String = "Hey! I'm ready whenever you want to talk.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSchedule(
    @DocumentId val id: String = "",
    val agentId: String = "",
    val agentName: String = "",
    val title: String = "",
    val topic: String = "",
    val hour: Long = 9L,
    val minute: Long = 0L,
    val daysOfWeek: List<Long> = emptyList(),
    val callMode: String = CallMode.VOICE.name,
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun formattedTime(): String {
        val h = hour.toInt().coerceIn(0, 23)
        val m = minute.toInt().coerceIn(0, 59)
        val amPm = if (h < 12) "AM" else "PM"
        val displayH = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "%d:%02d %s".format(displayH, m, amPm)
    }

    fun repeatLabel(): String {
        if (daysOfWeek.isEmpty()) return "Once"
        val sorted = daysOfWeek.map { it.toInt() }.distinct().sorted()
        return when (sorted) {
            listOf(1, 2, 3, 4, 5, 6, 7) -> "Every day"
            listOf(1, 2, 3, 4, 5) -> "Weekdays"
            listOf(6, 7) -> "Weekends"
            else -> sorted.joinToString(" ") { dayShortLabel(it) }
        }
    }
}

fun dayShortLabel(day: Int): String = when (day) {
    1 -> "Mon"
    2 -> "Tue"
    3 -> "Wed"
    4 -> "Thu"
    5 -> "Fri"
    6 -> "Sat"
    7 -> "Sun"
    else -> "Day"
}

@Keep
@IgnoreExtraProperties
data class AgentTask(
    @DocumentId val id: String = "",
    val agentId: String = "",
    val agentName: String = "",
    val title: String = "",
    val prompt: String = "",
    val status: String = TaskStatus.PENDING.name,
    val summary: String = "",
    val deliverable: String = "",
    val steps: List<String> = emptyList(),
    val completedSteps: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ConversationThread(
    @DocumentId val id: String = "",
    val agentId: String = "",
    val agentName: String = "",
    val roleCategory: String = AgentRoleCategory.FRIEND.name,
    val mode: String = ThreadMode.CHAT.name,
    val title: String = "",
    val lastMessage: String = "",
    val durationSeconds: Long = 0L,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val sender: String = "USER",
    val content: String = "",
    val hasImage: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)
