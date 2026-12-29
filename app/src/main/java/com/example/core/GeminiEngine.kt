package com.example.core

import android.graphics.Bitmap
import android.util.Log
import com.example.data.Agent
import com.example.data.ChatMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class TaskExecutionResult(
    val title: String,
    val summary: String,
    val deliverable: String,
    val steps: List<String>,
)

class GeminiEngine {

    private val taskSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise title of the completed task"),
            "summary" to Schema.string(description = "2-sentence executive summary"),
            "deliverable" to Schema.string(description = "Full detailed output, draft, plan, or solution in clean plain text"),
            "steps" to Schema.array(
                items = Schema.string(description = "Short actionable checklist item"),
                description = "Between 3 and 7 concrete next-step actions"
            )
        )
    )

    private fun buildSystemInstruction(agent: Agent, voiceMode: Boolean): Content {
        val companyLine = if (agent.companyName.isNotBlank()) {
            "You represent ${agent.companyName}. "
        } else {
            ""
        }
        val styleLine = if (voiceMode) {
            "You are on a LIVE VOICE/VIDEO CALL with the user. Keep responses conversational, natural, warm, and concise (usually 1-4 spoken sentences) without markdown symbols, bullet glyphs, asterisks, or emojis so text-to-speech sounds fluid and human like Gemini Live."
        } else {
            "You are chatting in Voxa. Be genuinely helpful, insightful, and clear. Avoid excessive fluff."
        }
        val text = buildString {
            append("You are ${agent.name}, an AI ${agent.roleCategory.lowercase().replaceFirstChar { it.uppercase() }} companion inside Voxa. ")
            append(companyLine)
            if (agent.tagline.isNotBlank()) append("Role: ${agent.tagline}. ")
            append(agent.personaPrompt.trim())
            append("\n\n")
            append(styleLine)
        }
        return content { text(text) }
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction,
    )

    private fun createTaskModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = taskSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction,
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        agent: Agent,
        history: List<ChatMessage>,
        userPrompt: String,
        voiceMode: Boolean,
        cameraFrame: Bitmap? = null,
        onPartial: (String) -> Unit,
    ): String {
        val instruction = buildSystemInstruction(agent, voiceMode)
        val primary by lazy { createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, instruction) }
        val fallback by lazy { createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, instruction) }

        val chatHistory = history.takeLast(20).map { msg ->
            content(if (msg.sender == "USER") "user" else "model") {
                text(msg.content)
            }
        }

        val inputContent = if (cameraFrame != null) {
            val scaled = scaleDownBitmap(cameraFrame, 768)
            content("user") {
                image(scaled)
                text(
                    if (userPrompt.isBlank()) {
                        "Describe what you see in my live camera briefly and ask how you can help."
                    } else {
                        userPrompt
                    }
                )
            }
        } else {
            content("user") { text(userPrompt) }
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            val result = buffer.toString().trim()
            if (result.isEmpty()) {
                throw IllegalStateException("Gemini returned an empty response.")
            }
            result
        }
    }

    suspend fun executeTask(
        agent: Agent,
        taskTitle: String,
        taskPrompt: String,
    ): TaskExecutionResult {
        val instruction = content {
            text(
                "You are ${agent.name} (${agent.roleCategory}${if (agent.companyName.isNotBlank()) " at ${agent.companyName}" else ""}). " +
                    "${agent.personaPrompt}\n" +
                    "Execute the user's requested task thoroughly and return raw JSON matching the required schema."
            )
        }
        val primary by lazy { createTaskModel(PRIMARY_MODEL, ThinkingLevel.LOW, instruction) }
        val fallback by lazy { createTaskModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, instruction) }

        val prompt = "Task title: $taskTitle\n\nInstructions:\n$taskPrompt\n\nDeliver the completed work and 3-7 concrete action steps."
        val jsonString = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Model returned empty JSON deliverable.")
        }

        val obj = JSONObject(jsonString)
        val title = obj.optString("title").ifBlank { taskTitle }.take(120)
        val summary = obj.optString("summary").take(600)
        val deliverable = obj.optString("deliverable").take(12000)
        val stepsArray = obj.optJSONArray("steps")
        val steps = buildList {
            if (stepsArray != null) {
                for (i in 0 until minOf(stepsArray.length(), 20)) {
                    val step = stepsArray.optString(i).trim()
                    if (step.isNotEmpty()) add(step.take(200))
                }
            }
        }
        return TaskExecutionResult(
            title = title,
            summary = summary,
            deliverable = deliverable,
            steps = steps,
        )
    }

    private fun scaleDownBitmap(source: Bitmap, maxEdge: Int): Bitmap {
        val width = source.width
        val height = source.height
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return source
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }
}
