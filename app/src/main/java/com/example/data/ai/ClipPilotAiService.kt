package com.example.data.ai

import android.util.Log
import com.example.data.local.ChannelProfileEntity
import com.example.data.local.ChannelVideoEntity
import com.example.data.local.ChatMessageEntity
import com.example.domain.DashboardMetrics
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ClipPilotAiService"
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
    "deadline exceeded"
)

class ClipPilotAiService {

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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. Conversational Assistant ---
    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val chatSystemInstruction = content {
        text(
            """
            You are ClipPilot AI, a concise, practical productivity coach and YouTube clipping strategist.
            STRICT GROUNDING RULES:
            - Use ONLY the real recorded user data provided in the context block.
            - NEVER invent or hallucinate statistics, view counts, earnings, or clip counts.
            - If a metric is missing or zero, state that honestly and clearly.
            - Focus on consistency (3 min / 5 ideal clips per day), workflow improvements, and financial progress—never obsess over subscriber vanity counts.
            - Remember any previous weekly reports and goals included in the context.
            - Keep answers crisp, mobile-friendly, and actionable.
            """.trimIndent()
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = chatSystemInstruction
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = chatSystemInstruction
        )
    }

    fun streamAssistantReply(
        history: List<ChatMessageEntity>,
        userQuestion: String,
        contextSnapshot: String
    ): Flow<String> = flow {
        val chatHistory: List<Content> = history.takeLast(12).map { msg ->
            content(role = msg.role) { text(msg.text) }
        }
        val groundedMessage = """
            [LIVE USER DATA SNAPSHOT — GROUND TRUTH]
            $contextSnapshot

            [USER QUESTION]
            $userQuestion
        """.trimIndent()

        val result = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(groundedMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (result.isBlank()) {
            throw IllegalStateException("ClipPilot AI returned an empty response.")
        }
    }

    // --- 2. Daily Motivational Message ---
    private val primaryMotivationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fallbackMotivationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW)
        )
    }

    suspend fun generateDailyMotivation(metrics: DashboardMetrics, currency: String): String {
        val prompt = """
            Write ONE short, punchy, private motivational message (max 22 words) for a YouTube clipper.
            Focus on consistency, workflow improvement, and financial progress (never mention subscriber counts).
            Real stats today: ${metrics.todayUploaded}/${metrics.dailyIdealTarget} clips uploaded (min ${metrics.dailyMinTarget}), ${metrics.currentStreak}-day streak, $currency${String.format("%.2f", metrics.monthEarnings)} earned this month toward $currency${String.format("%.0f", metrics.monthlyIncomeTarget)} goal.
            Return only the single sentence with no quotes.
        """.trimIndent()

        return runWithFallback(primaryMotivationModel, fallbackMotivationModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString().trim().ifBlank {
                throw IllegalStateException("Empty motivation response.")
            }
        }
    }

    // --- 3. YouTube Channel Analyst & Next Video Recommendations (Structured JSON) ---
    private val channelAnalysisSchema = Schema.obj(
        properties = mapOf(
            "overallChannelHealth" to Schema.string(description = "Grounded overview of channel output and exposure-normalized performance."),
            "bestPerformingSummary" to Schema.array(
                items = Schema.string(),
                description = "Top performing videos citing exact title, views, and views/day."
            ),
            "weakestPerformingSummary" to Schema.array(
                items = Schema.string(),
                description = "Weakest performing videos accounting for upload age and exposure."
            ),
            "winningTopicsAndFormats" to Schema.array(
                items = Schema.string(),
                description = "Topics, formats (Shorts vs Long-form), durations, and title/hook patterns that consistently attract viewers."
            ),
            "performanceTrend" to Schema.string(description = "How channel performance has changed over recent uploads."),
            "unavailableDataNotice" to Schema.string(description = "Explicit note on metrics not available such as watch time/retention or likes/comments if missing."),
            "recommendations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "videoIdea" to Schema.string(description = "Specific next video concept to produce."),
                        "recommendedFormat" to Schema.string(description = "e.g., YouTube Short (30-45s) or Mid-form Clip (3-6m)."),
                        "suggestedTitle" to Schema.string(description = "Compelling, realistic title aligned with channel history."),
                        "suggestedHook" to Schema.string(description = "Exact first 3-5 second opening hook."),
                        "topicCategory" to Schema.string(description = "Topic or content category."),
                        "reasonAndEvidence" to Schema.string(description = "Why this makes sense citing actual channel videos and views/day evidence.")
                    )
                ),
                description = "3 to 5 next video recommendations backed by evidence."
            ),
            "epistemicCaveat" to Schema.string(description = "Reminder that correlation does not guarantee viral performance.")
        )
    )

    private fun channelAnalysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = channelAnalysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryChannelModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = channelAnalysisConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackChannelModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = channelAnalysisConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun analyzeChannelAndRecommend(
        profile: ChannelProfileEntity,
        videos: List<ChannelVideoEntity>
    ): String {
        val sortedByVelocity = videos.sortedByDescending { it.viewsPerDay }
        val videoLines = videos.take(20).joinToString("\n") { v ->
            val likesText = v.likes?.toString() ?: "unavailable"
            val commentsText = v.comments?.toString() ?: "unavailable"
            val durText = v.durationSeconds?.let { "${it}s" } ?: "unavailable"
            val transcriptText = v.transcriptSnippet?.take(180)?.replace("\n", " ") ?: "unavailable"
            "- Title: \"${v.title}\" | Published: ${v.publishedAtIso} (${String.format("%.1f", v.uploadAgeDays)} days ago) | Format: ${v.format} | Duration: $durText | Views: ${v.views} | Velocity: ${String.format("%.1f", v.viewsPerDay)} views/day | Likes: $likesText | Comments: $commentsText | Desc: \"${v.description.take(140).replace("\n", " ")}\" | Transcript snippet: \"$transcriptText\""
        }

        val prompt = """
            Analyze this YouTube creator's REAL channel data and generate concrete Next Video Recommendations.
            CRITICAL INSTRUCTIONS:
            1. Account for differences in upload age and video exposure (use views/day velocity alongside raw views—do NOT compare raw views blindly between a 2-day-old upload and a 90-day-old upload).
            2. Analyze titles, descriptions, formats, durations, opening hooks, and available transcripts.
            3. Do NOT invent metrics. For any field marked "unavailable" (e.g., watch time/audience retention, or likes/comments if no API key), explicitly state it is unavailable.
            4. Never guarantee viral results or pretend correlation proves causation.
            5. Base every recommendation on concrete evidence from the listed videos.

            CHANNEL: ${profile.title} (${profile.handle.ifBlank { profile.channelId }})
            Subscribers: ${profile.subscriberCount?.toString() ?: "unavailable"}
            Top velocity video: ${sortedByVelocity.firstOrNull()?.title ?: "none"} (${String.format("%.1f", sortedByVelocity.firstOrNull()?.viewsPerDay ?: 0.0)} views/day)

            VIDEOS (${videos.size} fetched):
            $videoLines
        """.trimIndent()

        val jsonStr = runWithFallback(primaryChannelModel, fallbackChannelModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }
        // Validate JSON parses cleanly
        JSONObject(jsonStr)
        return jsonStr
    }

    // --- 4. Weekly AI Report (Structured JSON) ---
    private val weeklyReportSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "One-line summary of the 7-day clipping sprint."),
            "productivityAssessment" to Schema.string(description = "Analysis of edited vs uploaded clips and completion rate."),
            "earningsSummary" to Schema.string(description = "Analysis of 7-day and monthly earnings trajectory."),
            "bestUploads" to Schema.array(items = Schema.string(), description = "Best performing uploads or work sessions from the week."),
            "weakestUploads" to Schema.array(items = Schema.string(), description = "Weakest uploads or missed/bottleneck areas."),
            "channelTrends" to Schema.string(description = "Channel growth and performance trend based on available channel data."),
            "suggestedImprovements" to Schema.array(items = Schema.string(), description = "Practical workflow improvements for next week."),
            "nextWeekContentIdeas" to Schema.array(items = Schema.string(), description = "Recommended content ideas for the next 7 days.")
        )
    )

    private fun weeklyReportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = weeklyReportSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryWeeklyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = weeklyReportConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackWeeklyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = weeklyReportConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateWeeklyReport(reportContext: String): String {
        val prompt = """
            Generate a grounded 7-day Weekly AI Report using ONLY the real recorded metrics below.
            Never invent statistics; if channel data or uploads are empty/unavailable, state that clearly.

            $reportContext
        """.trimIndent()

        val jsonStr = runWithFallback(primaryWeeklyModel, fallbackWeeklyModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }
        JSONObject(jsonStr)
        return jsonStr
    }
}
