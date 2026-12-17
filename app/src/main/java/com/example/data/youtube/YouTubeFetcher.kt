package com.example.data.youtube

import android.util.Xml
import com.example.data.local.ChannelProfileEntity
import com.example.data.local.ChannelVideoEntity
import com.example.util.DateUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class YouTubeSyncResult(
    val profile: ChannelProfileEntity,
    val videos: List<ChannelVideoEntity>,
    val dataSourceNote: String
)

class YouTubeFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchChannelAndVideos(
        inputUrlOrHandle: String,
        optionalApiKey: String
    ): Result<YouTubeSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = inputUrlOrHandle.trim()
            require(trimmed.isNotBlank()) { "Enter a YouTube channel URL, @handle, or Channel ID." }

            val resolved = resolveChannelIdAndMeta(trimmed, optionalApiKey)
            val channelId = resolved.channelId

            // 1. Fetch official public Atom/RSS feed (zero cost, no API key required)
            val feedUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
            val feedXml = httpGet(feedUrl)
                ?: throw IllegalStateException("Could not load YouTube channel feed for $channelId. Verify the channel URL or ID.")

            val parsedFeed = parseRssFeed(feedXml, channelId)
            val baseVideos = parsedFeed.videos

            // 2. If user supplied a free YouTube Data API v3 key, enrich with exact durations, likes, comments, and channel stats
            val enrichedProfile: ChannelProfileEntity
            val enrichedVideos: List<ChannelVideoEntity>
            val note: String

            if (optionalApiKey.isNotBlank()) {
                val apiData = enrichViaDataApiV3(
                    channelId = channelId,
                    fallbackTitle = parsedFeed.channelTitle.ifBlank { resolved.title },
                    fallbackUrl = resolved.canonicalUrl,
                    fallbackHandle = resolved.handle,
                    fallbackDesc = resolved.description,
                    fallbackThumb = resolved.thumbnailUrl,
                    baseVideos = baseVideos,
                    apiKey = optionalApiKey
                )
                enrichedProfile = apiData.first
                enrichedVideos = apiData.second
                note = "Synced via YouTube Data API v3 + public captions where available. Watch time & retention require YouTube Studio Analytics OAuth (marked unavailable)."
            } else {
                // Zero-key mode: check Shorts format & public captions on top 8 videos cleanly
                val finalVideos = baseVideos.mapIndexed { idx, vid ->
                    val isShort = if (idx < 10) checkIfShort(vid.videoId) else false
                    val transcript = if (idx < 6) fetchPublicCaptionSnippet(vid.videoId) else null
                    vid.copy(
                        format = if (isShort) "SHORT" else "LONG_FORM",
                        transcriptSnippet = transcript
                    )
                }
                enrichedProfile = ChannelProfileEntity(
                    channelId = channelId,
                    title = parsedFeed.channelTitle.ifBlank { resolved.title.ifBlank { channelId } },
                    handle = resolved.handle,
                    channelUrl = resolved.canonicalUrl,
                    description = resolved.description,
                    thumbnailUrl = resolved.thumbnailUrl,
                    subscriberCount = null,
                    totalViewCount = null,
                    videoCount = finalVideos.size,
                    lastSyncedAt = System.currentTimeMillis(),
                    lastAnalyzedVideoCount = 0
                )
                enrichedVideos = finalVideos
                note = "Synced via official YouTube public RSS feed (zero-cost mode). Likes, comments, watch time & retention are unavailable without an authorized YouTube API key."
            }

            YouTubeSyncResult(
                profile = enrichedProfile,
                videos = enrichedVideos,
                dataSourceNote = note
            )
        }
    }

    private data class ResolvedChannel(
        val channelId: String,
        val title: String,
        val handle: String,
        val canonicalUrl: String,
        val description: String,
        val thumbnailUrl: String?
    )

    private fun resolveChannelIdAndMeta(input: String, apiKey: String): ResolvedChannel {
        val directChannelRegex = Regex("UC[a-zA-Z0-9_-]{22}")
        directChannelRegex.find(input)?.value?.let { ucId ->
            val html = httpGet("https://www.youtube.com/channel/$ucId")
            return parseHtmlMeta(html, ucId, "https://www.youtube.com/channel/$ucId", "")
        }

        val normalizedUrl = when {
            input.startsWith("http://") || input.startsWith("https://") -> input
            input.startsWith("@") -> "https://www.youtube.com/$input"
            input.contains("youtube.com/") -> "https://$input"
            else -> "https://www.youtube.com/@${input.removePrefix("@")}"
        }

        // If API key is available and input is @handle, try channels?forHandle first
        val handleMatch = Regex("@([A-Za-z0-9._-]+)").find(normalizedUrl)
        val handle = handleMatch?.value ?: ""
        if (apiKey.isNotBlank() && handle.isNotBlank()) {
            val encoded = URLEncoder.encode(handle, "UTF-8")
            val jsonStr = httpGet("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&forHandle=$encoded&key=$apiKey")
            if (jsonStr != null) {
                val items = JSONObject(jsonStr).optJSONArray("items")
                if (items != null && items.length() > 0) {
                    val item = items.getJSONObject(0)
                    val id = item.getString("id")
                    val snippet = item.optJSONObject("snippet")
                    return ResolvedChannel(
                        channelId = id,
                        title = snippet?.optString("title") ?: handle,
                        handle = handle,
                        canonicalUrl = "https://www.youtube.com/channel/$id",
                        description = snippet?.optString("description") ?: "",
                        thumbnailUrl = snippet?.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url")
                    )
                }
            }
        }

        val html = httpGet(normalizedUrl)
            ?: throw IllegalStateException("Unable to reach $normalizedUrl. Check internet connection or enter the Channel ID (starts with UC...).")

        val externalIdMatch = Regex("\"externalId\":\"(UC[a-zA-Z0-9_-]{22})\"").find(html)
            ?: Regex("itemprop=\"channelId\"\\s+content=\"(UC[a-zA-Z0-9_-]{22})\"").find(html)
            ?: Regex("channel/(UC[a-zA-Z0-9_-]{22})").find(html)

        val channelId = externalIdMatch?.groupValues?.getOrNull(1)
            ?: throw IllegalStateException("Could not find a YouTube Channel ID for \"$input\". Try pasting the full channel URL or UC... ID.")

        return parseHtmlMeta(html, channelId, "https://www.youtube.com/channel/$channelId", handle)
    }

    private fun parseHtmlMeta(html: String?, channelId: String, canonicalUrl: String, handle: String): ResolvedChannel {
        if (html == null) {
            return ResolvedChannel(channelId, channelId, handle, canonicalUrl, "", null)
        }
        val title = Regex("<meta property=\"og:title\" content=\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
            ?: Regex("<title>([^<]+)</title>").find(html)?.groupValues?.getOrNull(1)?.replace(" - YouTube", "")
            ?: channelId
        val desc = Regex("<meta property=\"og:description\" content=\"([^\"]*)\"").find(html)?.groupValues?.getOrNull(1) ?: ""
        val thumb = Regex("<meta property=\"og:image\" content=\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
        return ResolvedChannel(
            channelId = channelId,
            title = decodeHtmlEntities(title),
            handle = handle,
            canonicalUrl = canonicalUrl,
            description = decodeHtmlEntities(desc),
            thumbnailUrl = thumb
        )
    }

    private data class ParsedFeed(
        val channelTitle: String,
        val videos: List<ChannelVideoEntity>
    )

    private fun parseRssFeed(xml: String, channelId: String): ParsedFeed {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var channelTitle = ""
        val videos = mutableListOf<ChannelVideoEntity>()
        var insideEntry = false
        var currentTag = ""

        var videoId = ""
        var title = ""
        var description = ""
        var thumbnail = ""
        var published = ""
        var views = 0L

        val nowMs = System.currentTimeMillis()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "entry") {
                        insideEntry = true
                        videoId = ""
                        title = ""
                        description = ""
                        thumbnail = ""
                        published = ""
                        views = 0L
                    } else if (insideEntry) {
                        if (currentTag == "media:thumbnail") {
                            thumbnail = parser.getAttributeValue(null, "url") ?: thumbnail
                        } else if (currentTag == "media:statistics") {
                            views = parser.getAttributeValue(null, "views")?.toLongOrNull() ?: views
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text ?: ""
                    if (!insideEntry) {
                        if (currentTag == "title" && channelTitle.isBlank()) {
                            channelTitle = text.trim()
                        }
                    } else {
                        when (currentTag) {
                            "yt:videoId" -> videoId += text
                            "title" -> title += text
                            "media:description" -> description += text
                            "published" -> published += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && insideEntry) {
                        insideEntry = false
                        val cleanId = videoId.trim()
                        if (cleanId.isNotBlank()) {
                            val pubMs = DateUtil.parseIsoTimestampMs(published)
                            val ageDays = max(0.25, (nowMs - pubMs).toDouble() / 86_400_000.0)
                            val viewsPerDay = views.toDouble() / ageDays
                            videos.add(
                                ChannelVideoEntity(
                                    videoId = cleanId,
                                    channelId = channelId,
                                    title = title.trim(),
                                    description = description.trim().take(600),
                                    thumbnailUrl = thumbnail.ifBlank { "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg" },
                                    publishedAtIso = published.trim().take(10),
                                    publishedEpochMs = pubMs,
                                    durationSeconds = null,
                                    format = "UNKNOWN",
                                    views = views,
                                    likes = null,
                                    comments = null,
                                    transcriptSnippet = null,
                                    uploadAgeDays = ageDays,
                                    viewsPerDay = viewsPerDay
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return ParsedFeed(channelTitle, videos)
    }

    private fun enrichViaDataApiV3(
        channelId: String,
        fallbackTitle: String,
        fallbackUrl: String,
        fallbackHandle: String,
        fallbackDesc: String,
        fallbackThumb: String?,
        baseVideos: List<ChannelVideoEntity>,
        apiKey: String
    ): Pair<ChannelProfileEntity, List<ChannelVideoEntity>> {
        var title = fallbackTitle
        var desc = fallbackDesc
        var thumb = fallbackThumb
        var subs: Long? = null
        var totalViews: Long? = null
        var videoCount: Int? = baseVideos.size

        val chanJsonStr = httpGet("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&id=$channelId&key=$apiKey")
        if (chanJsonStr != null) {
            val items = JSONObject(chanJsonStr).optJSONArray("items")
            if (items != null && items.length() > 0) {
                val obj = items.getJSONObject(0)
                val sn = obj.optJSONObject("snippet")
                val st = obj.optJSONObject("statistics")
                title = sn?.optString("title")?.ifBlank { title } ?: title
                desc = sn?.optString("description") ?: desc
                thumb = sn?.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url") ?: thumb
                subs = st?.optString("subscriberCount")?.toLongOrNull()
                totalViews = st?.optString("viewCount")?.toLongOrNull()
                videoCount = st?.optString("videoCount")?.toIntOrNull() ?: videoCount
            }
        }

        val enrichedMap = mutableMapOf<String, ChannelVideoEntity>()
        if (baseVideos.isNotEmpty()) {
            val ids = baseVideos.take(50).joinToString(",") { it.videoId }
            val vidJsonStr = httpGet("https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&id=$ids&key=$apiKey")
            if (vidJsonStr != null) {
                val items = JSONObject(vidJsonStr).optJSONArray("items")
                if (items != null) {
                    val nowMs = System.currentTimeMillis()
                    for (i in 0 until items.length()) {
                        val item = items.getJSONObject(i)
                        val vidId = item.getString("id")
                        val sn = item.optJSONObject("snippet")
                        val cd = item.optJSONObject("contentDetails")
                        val st = item.optJSONObject("statistics")
                        val durSec = parseIsoDurationSeconds(cd?.optString("duration").orEmpty())
                        val views = st?.optString("viewCount")?.toLongOrNull() ?: 0L
                        val likes = st?.optString("likeCount")?.toLongOrNull()
                        val comments = st?.optString("commentCount")?.toLongOrNull()
                        val pubStr = sn?.optString("publishedAt").orEmpty()
                        val pubMs = if (pubStr.isNotBlank()) DateUtil.parseIsoTimestampMs(pubStr) else nowMs
                        val ageDays = max(0.25, (nowMs - pubMs).toDouble() / 86_400_000.0)
                        val isShort = durSec != null && durSec <= 62
                        val transcript = if (i < 6) fetchPublicCaptionSnippet(vidId) else null

                        enrichedMap[vidId] = ChannelVideoEntity(
                            videoId = vidId,
                            channelId = channelId,
                            title = sn?.optString("title") ?: "",
                            description = sn?.optString("description")?.take(600) ?: "",
                            thumbnailUrl = sn?.optJSONObject("thumbnails")?.optJSONObject("high")?.optString("url")
                                ?: "https://i.ytimg.com/vi/$vidId/hqdefault.jpg",
                            publishedAtIso = pubStr.take(10),
                            publishedEpochMs = pubMs,
                            durationSeconds = durSec,
                            format = when {
                                durSec == null -> "UNKNOWN"
                                isShort -> "SHORT"
                                else -> "LONG_FORM"
                            },
                            views = views,
                            likes = likes,
                            comments = comments,
                            transcriptSnippet = transcript,
                            uploadAgeDays = ageDays,
                            viewsPerDay = views.toDouble() / ageDays
                        )
                    }
                }
            }
        }

        val finalList = baseVideos.map { base -> enrichedMap[base.videoId] ?: base }
        val profile = ChannelProfileEntity(
            channelId = channelId,
            title = title,
            handle = fallbackHandle,
            channelUrl = fallbackUrl,
            description = desc,
            thumbnailUrl = thumb,
            subscriberCount = subs,
            totalViewCount = totalViews,
            videoCount = videoCount,
            lastSyncedAt = System.currentTimeMillis(),
            lastAnalyzedVideoCount = 0
        )
        return profile to finalList
    }

    private fun checkIfShort(videoId: String): Boolean {
        val req = Request.Builder()
            .url("https://www.youtube.com/shorts/$videoId")
            .head()
            .header("User-Agent", USER_AGENT)
            .build()
        return runCatching {
            val noRedirectClient = client.newBuilder().followRedirects(false).build()
            noRedirectClient.newCall(req).execute().use { resp ->
                resp.code == 200
            }
        }.getOrDefault(false)
    }

    private fun fetchPublicCaptionSnippet(videoId: String): String? {
        return runCatching {
            val watchHtml = httpGet("https://www.youtube.com/watch?v=$videoId") ?: return null
            val trackMatch = Regex("\"captionTracks\":\\[\\{\"baseUrl\":\"([^\"]+)\"").find(watchHtml)
                ?: return null
            val rawUrl = trackMatch.groupValues[1].replace("\\u0026", "&")
            val captionXml = httpGet(rawUrl) ?: return null
            val plainText = captionXml
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            decodeHtmlEntities(plainText).take(450).ifBlank { null }
        }.getOrNull()
    }

    private fun parseIsoDurationSeconds(iso: String): Int? {
        if (iso.isBlank()) return null
        val match = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").find(iso) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: 0
        val m = match.groupValues[2].toIntOrNull() ?: 0
        val s = match.groupValues[3].toIntOrNull() ?: 0
        return h * 3600 + m * 60 + s
    }

    private fun httpGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun decodeHtmlEntities(text: String): String =
        text.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; SM-M127F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    }
}
