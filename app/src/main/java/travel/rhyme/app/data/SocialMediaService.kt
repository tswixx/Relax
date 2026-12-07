package travel.rhyme.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.*
import okhttp3.Request
import travel.rhyme.app.model.ExploreReel
import travel.rhyme.app.model.SourceType
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

data class ExtractedSocialPost(
    val resolvedUrl: String,
    val title: String,
    val authorHandle: String,
    val description: String,
    val thumbnailUrl: String,
    val videoStreamUrl: String,
    val sourceType: SourceType,
    val explicitLat: Double? = null,
    val explicitLng: Double? = null,
    val taggedPoiName: String = "",
    val taggedPoiCity: String = "",
    val ocrExtractedText: String = ""
)

object SocialMediaService {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val UA = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 RelaxApp/2.1"
    private const val DESKTOP_BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val BOT_PREVIEW_UA = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"

    /**
     * Pulls REAL, playable social media travel videos (.mp4 / HLS) live from public social timelines
     * (Mastodon instances + Reddit video feeds when reachable), filtered by country or search query.
     */
    suspend fun fetchLiveSocialVideos(
        searchQuery: String = "",
        countryFilter: String = "All",
        categoryFilter: String = "All"
    ): List<ExploreReel> = withContext(Dispatchers.IO) {
        val rawTag = when {
            searchQuery.isNotBlank() -> searchQuery.trim().lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]"), "")
            countryFilter != "All" -> countryFilter.lowercase(Locale.US).replace(" ", "")
            categoryFilter == "Food" || categoryFilter == "Restaurant" || categoryFilter == "Cafe" -> "foodtravel"
            categoryFilter == "Nature" -> "naturephotography"
            else -> ""
        }

        val tagsToQuery = if (rawTag.isNotBlank()) {
            listOf(rawTag, "${rawTag}travel", "travel")
        } else {
            listOf("travel", "japan", "italy", "architecture", "cityscape")
        }

        val collected = LinkedHashMap<String, ExploreReel>()

        // 1. Query Mastodon public hashtag timelines for real creator .mp4 videos
        val hosts = listOf("mastodon.social", "universeodon.com")
        for (tag in tagsToQuery.distinct().take(3)) {
            for (host in hosts) {
                if (collected.size >= 18) break
                runCatching {
                    val url = "https://$host/api/v1/timelines/tag/${URLEncoder.encode(tag, "UTF-8")}?limit=35"
                    val req = Request.Builder().url(url).header("User-Agent", UA).build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                        for (el in arr) {
                            val post = el.jsonObject
                            val id = post["id"]?.jsonPrimitive?.content ?: continue
                            val attachments = post["media_attachments"]?.jsonArray ?: continue
                            val videoAtt = attachments.firstOrNull { att ->
                                val t = att.jsonObject["type"]?.jsonPrimitive?.content
                                val u = att.jsonObject["url"]?.jsonPrimitive?.content.orEmpty()
                                (t == "video" || t == "gifv") && (u.endsWith(".mp4") || u.endsWith(".webm"))
                            }?.jsonObject ?: continue

                            val streamUrl = videoAtt["url"]?.jsonPrimitive?.content.orEmpty()
                            if (streamUrl.isBlank() || streamUrl in collected) continue
                            val previewUrl = videoAtt["preview_url"]?.jsonPrimitive?.content.orEmpty()

                            val account = post["account"]?.jsonObject
                            val acct = account?.get("username")?.jsonPrimitive?.content
                                ?: account?.get("acct")?.jsonPrimitive?.content
                                ?: "traveller"
                            val displayName = account?.get("display_name")?.jsonPrimitive?.content.orEmpty()
                            val postUrl = post["url"]?.jsonPrimitive?.content.orEmpty()
                            val favs = post["favourites_count"]?.jsonPrimitive?.intOrNull ?: 18
                            val boosts = post["reblogs_count"]?.jsonPrimitive?.intOrNull ?: 5

                            val htmlContent = post["content"]?.jsonPrimitive?.content.orEmpty()
                            val cleanCaption = stripHtml(htmlContent).trim()
                            if (cleanCaption.length < 8) continue

                            // Infer real location & category from the actual video caption & tags
                            val (detectedCity, detectedCountry, detectedCc) = inferPlaceHintFromCaption(cleanCaption, tag)
                            if (countryFilter != "All" && !detectedCountry.equals(countryFilter, true) &&
                                !cleanCaption.contains(countryFilter, true)
                            ) {
                                continue
                            }

                            val cat = SmartLocationParser.inferCategory(cleanCaption).label
                            collected[streamUrl] = ExploreReel(
                                id = "social_$id",
                                creatorHandle = "@$acct",
                                creatorRole = displayName.ifBlank { "Social Creator" },
                                caption = cleanCaption,
                                country = detectedCountry,
                                countryCode = detectedCc,
                                city = detectedCity,
                                filterCategory = cat,
                                coverUrl = previewUrl,
                                videoStreamUrl = streamUrl,
                                originalPostUrl = postUrl,
                                sourcePlatform = "Mastodon",
                                accentHex = 0xFF00A3FF,
                                viewsText = "${(favs * 14 + boosts * 29 + 120)} views",
                                likesCount = favs + boosts
                            )
                        }
                    }
                }
            }
        }

        // 2. Also try Reddit r/TravelVideos or search when reachable on residential connections
        if (collected.size < 10) {
            runCatching {
                val redditUrl = if (searchQuery.isNotBlank()) {
                    "https://www.reddit.com/r/travel/search.json?q=${URLEncoder.encode(searchQuery, "UTF-8")}&restrict_sr=1&limit=20&raw_json=1"
                } else {
                    "https://www.reddit.com/r/TravelVideos/hot.json?limit=20&raw_json=1"
                }
                val req = Request.Builder().url(redditUrl).header("User-Agent", UA).build()
                WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val children = json.parseToJsonElement(resp.body?.string().orEmpty())
                        .jsonObject["data"]?.jsonObject?.get("children")?.jsonArray ?: return@use
                    for (child in children) {
                        val d = child.jsonObject["data"]?.jsonObject ?: continue
                        val rv = d["media"]?.jsonObject?.get("reddit_video")?.jsonObject
                            ?: d["secure_media"]?.jsonObject?.get("reddit_video")?.jsonObject
                            ?: continue
                        val streamUrl = rv["hls_url"]?.jsonPrimitive?.content
                            ?: rv["fallback_url"]?.jsonPrimitive?.content
                            ?: continue
                        val title = d["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                        val author = d["author"]?.jsonPrimitive?.content ?: "redditor"
                        val ups = d["ups"]?.jsonPrimitive?.intOrNull ?: 120
                        val thumb = d["thumbnail"]?.jsonPrimitive?.content?.takeIf { it.startsWith("http") }.orEmpty()
                        val permalink = "https://www.reddit.com" + (d["permalink"]?.jsonPrimitive?.content.orEmpty())
                        val (city, country, cc) = inferPlaceHintFromCaption(title, searchQuery)

                        collected[streamUrl] = ExploreReel(
                            id = "reddit_${d["id"]?.jsonPrimitive?.content ?: streamUrl.hashCode()}",
                            creatorHandle = "@$author",
                            creatorRole = "r/TravelVideos",
                            caption = title,
                            country = country,
                            countryCode = cc,
                            city = city,
                            filterCategory = SmartLocationParser.inferCategory(title).label,
                            coverUrl = thumb,
                            videoStreamUrl = streamUrl,
                            originalPostUrl = permalink,
                            sourcePlatform = "Reddit",
                            accentHex = 0xFFFF4500,
                            viewsText = "${ups * 9} views",
                            likesCount = ups
                        )
                    }
                }
            }
        }

        collected.values.toList()
    }

    private fun classifySourceFromUrl(u: String): SourceType = when {
        u.contains("tiktok.com", true) -> SourceType.TIKTOK
        u.contains("instagram.com", true) -> SourceType.INSTAGRAM
        u.contains("youtube.com", true) || u.contains("youtu.be", true) -> SourceType.YOUTUBE
        u.contains("maps.app.goo.gl", true) || u.contains("google.com/maps", true) || u.contains("goo.gl/maps", true) -> SourceType.GOOGLE_MAPS
        else -> SourceType.WEB
    }

    private fun isBoilerplatePlatformTitle(s: String): Boolean {
        val norm = s.trim().lowercase(Locale.US)
        if (norm.isBlank()) return true
        return norm in setOf(
            "tiktok", "tiktok - make your day", "make your day",
            "instagram", "log in • instagram", "login • instagram",
            "youtube", "- youtube", "google maps", "before you continue to youtube",
            "before you continue to google"
        )
    }

    private fun cleanSocialTitle(s: String): String {
        val trimmed = s.trim()
            .removeSuffix(" - YouTube")
            .removeSuffix(" | TikTok")
            .trim()
        return if (isBoilerplatePlatformTitle(trimmed)) "" else trimmed
    }

    private fun extractYoutubeId(url: String): String? {
        val m = Regex("(?:youtu\\.be/|youtube\\.com/(?:shorts/|watch\\?v=|embed/|live/))([A-Za-z0-9_-]{11})").find(url)
        return m?.groupValues?.getOrNull(1)
    }

    private fun extractInstagramShortcode(url: String): String? {
        val m = Regex("instagram\\.com/(?:[^/]+/)?(?:reel|reels|p|tv)/([A-Za-z0-9_-]{5,24})").find(url)
        return m?.groupValues?.getOrNull(1)
    }

    /**
     * Fetches real metadata (title, full caption, on-screen stickers, video description, POI location tags,
     * OpenGraph/oEmbed, and coordinates) from ANY URL (TikTok short/full links, Instagram Reels/Posts,
     * YouTube Shorts/Videos, Google Maps, or travel blogs).
     */
    suspend fun fetchPostMetadataFromUrl(rawUrl: String): ExtractedSocialPost = withContext(Dispatchers.IO) {
        val cleanUrl = extractFirstUrl(rawUrl) ?: rawUrl.trim()
        var detectedSource = classifySourceFromUrl(cleanUrl)

        var finalUrl = cleanUrl
        var title = ""
        var description = ""
        var author = ""
        var thumb = ""
        var videoStream = ""
        var explicitLat: Double? = null
        var explicitLng: Double? = null
        var taggedPoiName = ""
        var taggedPoiCity = ""
        val extraExtractedLines = mutableListOf<String>()

        // 1. Follow redirects FIRST (crucial for vm.tiktok.com, vt.tiktok.com, tiktok.com/t/, maps.app.goo.gl, instagram.com/share/...)
        var initialHtml = ""
        runCatching {
            val pathLower = cleanUrl.substringBefore("?").lowercase(Locale.US)
            if (pathLower.endsWith(".mp4") || pathLower.endsWith(".m3u8") || pathLower.endsWith(".webm") || pathLower.endsWith(".mov")) {
                videoStream = cleanUrl
                return@runCatching
            }
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", DESKTOP_BROWSER_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "CONSENT=YES+1")
                .build()
            WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                finalUrl = resp.request.url.toString()
                detectedSource = classifySourceFromUrl(finalUrl).let {
                    if (it == SourceType.WEB) detectedSource else it
                }
                val contentType = resp.header("Content-Type")?.lowercase(Locale.US).orEmpty()
                val resolvedPathLower = finalUrl.substringBefore("?").lowercase(Locale.US)
                if (contentType.startsWith("video/") ||
                    resolvedPathLower.endsWith(".mp4") ||
                    resolvedPathLower.endsWith(".m3u8") ||
                    resolvedPathLower.endsWith(".webm")
                ) {
                    videoStream = finalUrl
                    return@use
                }
                initialHtml = resp.body?.source()?.let { src ->
                    src.request(700_000L)
                    val len = minOf(src.buffer.size, 700_000L)
                    src.buffer.clone().readString(len, Charsets.UTF_8)
                }.orEmpty()
            }
        }

        // 2. Platform-specific deep metadata extraction
        if (detectedSource == SourceType.GOOGLE_MAPS || finalUrl.contains("/maps/", true)) {
            val coordMatch = Regex("!3d(-?\\d+\\.\\d+)!4d(-?\\d+\\.\\d+)").find(finalUrl)
                ?: Regex("@(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)").find(finalUrl)
                ?: Regex("[?&](?:ll|q)=(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)").find(finalUrl)
            if (coordMatch != null) {
                explicitLat = coordMatch.groupValues[1].toDoubleOrNull()
                explicitLng = coordMatch.groupValues[2].toDoubleOrNull()
            }
            val placePathMatch = Regex("/maps/place/([^/@?]+)").find(finalUrl)
                ?: Regex("[?&](?:q|query)=([^&]+)").find(finalUrl)
            if (placePathMatch != null) {
                val decoded = runCatching {
                    URLDecoder.decode(placePathMatch.groupValues[1].replace("+", " "), "UTF-8")
                }.getOrDefault("")
                if (decoded.isNotBlank() && !decoded.matches(Regex("^-?\\d+\\.\\d+,-?\\d+\\.\\d+$"))) {
                    title = cleanSocialTitle(decoded)
                    taggedPoiName = title
                }
            }
        }

        if (detectedSource == SourceType.TIKTOK) {
            val canonicalTikTokUrl = finalUrl.substringBefore("?")
            // 2a. TikTok oEmbed on the resolved canonical URL
            for (candidateOembedUrl in listOf(canonicalTikTokUrl, cleanUrl).distinct()) {
                if (title.isNotBlank()) break
                runCatching {
                    val oembed = "https://www.tiktok.com/oembed?url=${URLEncoder.encode(candidateOembedUrl, "UTF-8")}"
                    val req = Request.Builder().url(oembed).header("User-Agent", DESKTOP_BROWSER_UA).build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                            title = cleanSocialTitle(obj["title"]?.jsonPrimitive?.content.orEmpty())
                            author = obj["author_name"]?.jsonPrimitive?.content.orEmpty()
                            thumb = obj["thumbnail_url"]?.jsonPrimitive?.content.orEmpty()
                        }
                    }
                }
            }

            // 2b. Parse TikTok __UNIVERSAL_DATA_FOR_REHYDRATION__ JSON (POI location tag, full desc, on-screen text stickers, photo slides!)
            if (initialHtml.isNotBlank()) {
                parseTikTokHydrationJson(initialHtml)?.let { tk ->
                    if (tk.caption.isNotBlank()) description = tk.caption
                    if (title.isBlank() && tk.caption.isNotBlank()) title = tk.caption.lineSequence().first().take(90)
                    if (author.isBlank() && tk.author.isNotBlank()) author = tk.author
                    if (thumb.isBlank() && tk.coverUrl.isNotBlank()) thumb = tk.coverUrl
                    if (tk.poiName.isNotBlank()) taggedPoiName = tk.poiName
                    if (tk.poiCity.isNotBlank()) taggedPoiCity = tk.poiCity
                    extraExtractedLines.addAll(tk.overlayTexts)
                }
            }

            // 2c. Also query public TikWM metadata API for TikTok (returns playable MP4 stream for frame OCR, Photo Mode carousel images, high-res cover, full title, and POI!)
            var tikTokCarouselUrls = emptyList<String>()
            if (videoStream.isBlank() || (title.isBlank() && description.isBlank()) || taggedPoiName.isBlank()) {
                runCatching {
                    val api = "https://www.tikwm.com/api/?url=${URLEncoder.encode(finalUrl, "UTF-8")}"
                    val req = Request.Builder().url(api).header("User-Agent", DESKTOP_BROWSER_UA).build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val data = json.parseToJsonElement(resp.body?.string().orEmpty())
                                .jsonObject["data"]?.jsonObject
                            if (data != null) {
                                val tkTitle = data["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                                if (tkTitle.isNotBlank() && description.isBlank()) {
                                    description = tkTitle
                                }
                                if (tkTitle.isNotBlank() && title.isBlank()) {
                                    title = tkTitle.lineSequence().first().take(90)
                                }
                                if (author.isBlank()) {
                                    author = data["author"]?.jsonObject?.get("unique_id")?.jsonPrimitive?.contentOrNull.orEmpty()
                                }
                                if (thumb.isBlank()) {
                                    thumb = data["origin_cover"]?.jsonPrimitive?.contentOrNull
                                        ?: data["cover"]?.jsonPrimitive?.contentOrNull
                                        ?: ""
                                }
                                // TikTok Photo Mode slides (huge travel list format where every slide names 1 café/restaurant!)
                                val imgArr = data["images"]?.jsonArray
                                if (imgArr != null && imgArr.isNotEmpty()) {
                                    tikTokCarouselUrls = imgArr.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf { u -> u.startsWith("http") } }.take(6)
                                }
                                if (videoStream.isBlank() && tikTokCarouselUrls.isEmpty()) {
                                    val playRaw = data["play"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                    if (playRaw.startsWith("http")) videoStream = playRaw
                                }
                                val poiObj = data["poi_info"]?.jsonObject ?: data["poi"]?.jsonObject
                                if (poiObj != null && taggedPoiName.isBlank()) {
                                    taggedPoiName = poiObj["poi_name"]?.jsonPrimitive?.contentOrNull
                                        ?: poiObj["name"]?.jsonPrimitive?.contentOrNull
                                        ?: poiObj["title"]?.jsonPrimitive?.contentOrNull
                                        ?: ""
                                    taggedPoiCity = poiObj["city"]?.jsonPrimitive?.contentOrNull ?: taggedPoiCity
                                }
                            }
                        }
                    }
                }
            }
            if (tikTokCarouselUrls.isNotEmpty()) {
                val slideOcr = ocrMultipleImageUrls(tikTokCarouselUrls, author)
                if (slideOcr.isNotBlank()) extraExtractedLines.add(slideOcr)
            }
        }

        if (detectedSource == SourceType.INSTAGRAM) {
            val shortcode = extractInstagramShortcode(finalUrl) ?: extractInstagramShortcode(cleanUrl)
            // 2a. Public Instagram Captioned Embed page (returns full multi-line caption, carousel images & tagged location without login!)
            var igSlideUrls = emptyList<String>()
            if (!shortcode.isNullOrBlank()) {
                runCatching {
                    val embedUrl = "https://www.instagram.com/p/$shortcode/embed/captioned/"
                    val req = Request.Builder()
                        .url(embedUrl)
                        .header("User-Agent", DESKTOP_BROWSER_UA)
                        .header("Accept-Language", "en-US,en;q=0.9")
                        .build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val embedHtml = resp.body?.string().orEmpty()
                            Regex("class=[\"']UsernameText[\"'][^>]*>([^<]+)<").find(embedHtml)?.let {
                                author = stripHtml(it.groupValues[1]).trim()
                            }
                            Regex("class=[\"']Location[\"'][^>]*>([^<]+)<").find(embedHtml)?.let {
                                val loc = stripHtml(it.groupValues[1]).trim()
                                if (loc.isNotBlank()) taggedPoiName = loc
                            }
                            // JSON-LD contentLocation fallback inside IG embed
                            if (taggedPoiName.isBlank()) {
                                Regex("\"contentLocation\"\\s*:\\s*\\{[^}]*\"name\"\\s*:\\s*\"([^\"]+)\"").find(embedHtml)?.let {
                                    taggedPoiName = stripHtml(it.groupValues[1]).trim()
                                }
                            }
                            val mediaImgs = Regex("class=[\"']EmbeddedMediaImage[\"'][^>]+src=[\"']([^\"']+)[\"']")
                                .findAll(embedHtml)
                                .map { stripHtml(it.groupValues[1]).replace("&amp;", "&") }
                                .filter { it.startsWith("http") }
                                .distinct()
                                .toList()
                            if (mediaImgs.isNotEmpty()) {
                                thumb = mediaImgs.first()
                                if (mediaImgs.size > 1) igSlideUrls = mediaImgs.take(5)
                            }
                            val capMatch = Regex("class=[\"']Caption[\"'][^>]*>(.*?)</div>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(embedHtml)
                            if (capMatch != null) {
                                val capRaw = capMatch.groupValues[1]
                                    .replace(Regex("<a[^>]+class=[\"']CaptionUsername[\"'][^>]*>.*?</a>", RegexOption.DOT_MATCHES_ALL), "")
                                    .replace(Regex("<div[^>]+class=[\"']CaptionCommentsExpand[\"'][^>]*>.*?</div>", RegexOption.DOT_MATCHES_ALL), "")
                                    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                                val cleanedCap = Html.fromHtml(capRaw, Html.FROM_HTML_MODE_LEGACY).toString()
                                    .replace(Regex("(?i)view all \\d+ comments"), "")
                                    .trim()
                                if (cleanedCap.isNotBlank()) {
                                    description = cleanedCap
                                    title = cleanedCap.lineSequence().first().take(90)
                                }
                            }
                        }
                    }
                }
            }
            if (igSlideUrls.isNotEmpty()) {
                val igSlideOcr = ocrMultipleImageUrls(igSlideUrls.drop(1), author)
                if (igSlideOcr.isNotBlank()) extraExtractedLines.add(igSlideOcr)
            }

            // 2b. Social Preview Crawler fallback (facebookexternalhit returns full og:description caption)
            if (description.isBlank()) {
                runCatching {
                    val req = Request.Builder()
                        .url(finalUrl)
                        .header("User-Agent", BOT_PREVIEW_UA)
                        .build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val botHtml = resp.body?.string().orEmpty()
                            val ogDesc = extractMetaTag(botHtml, "og:description").orEmpty()
                            val ogTitle = cleanSocialTitle(extractMetaTag(botHtml, "og:title").orEmpty())
                            if (thumb.isBlank()) thumb = extractMetaTag(botHtml, "og:image").orEmpty()
                            val quoted = Regex(":\\s*[\"“](.*)[\"”]\\.?$", RegexOption.DOT_MATCHES_ALL).find(ogDesc)?.groupValues?.getOrNull(1)
                            val parsedDesc = (quoted ?: ogDesc).trim()
                            if (parsedDesc.isNotBlank() && !isBoilerplatePlatformTitle(parsedDesc)) {
                                description = parsedDesc
                            }
                            if (title.isBlank() && ogTitle.isNotBlank()) {
                                title = ogTitle
                            }
                        }
                    }
                }
            }
        }

        if (detectedSource == SourceType.YOUTUBE) {
            val ytId = extractYoutubeId(finalUrl) ?: extractYoutubeId(cleanUrl)
            val watchUrl = if (ytId != null) "https://www.youtube.com/watch?v=$ytId" else finalUrl
            if (ytId != null && thumb.isBlank()) {
                thumb = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
            }

            // 2a. Official YouTube oEmbed using normalized /watch?v= URL (works for YouTube Shorts too!)
            runCatching {
                val oembed = "https://www.youtube.com/oembed?url=${URLEncoder.encode(watchUrl, "UTF-8")}&format=json"
                val req = Request.Builder().url(oembed).header("User-Agent", DESKTOP_BROWSER_UA).build()
                WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        title = cleanSocialTitle(obj["title"]?.jsonPrimitive?.content.orEmpty())
                        author = obj["author_name"]?.jsonPrimitive?.content.orEmpty()
                        thumb = obj["thumbnail_url"]?.jsonPrimitive?.content ?: thumb
                    }
                }
            }

            // 2b. Extract full YouTube video description, tagged location & timestamp chapter titles from watch HTML
            val ytHtml = if (initialHtml.contains("shortDescription")) {
                initialHtml
            } else {
                runCatching {
                    val req = Request.Builder()
                        .url(watchUrl)
                        .header("User-Agent", DESKTOP_BROWSER_UA)
                        .header("Cookie", "CONSENT=YES+1")
                        .build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        resp.body?.source()?.let { src ->
                            src.request(700_000L)
                            src.buffer.clone().readString(minOf(src.buffer.size, 700_000L), Charsets.UTF_8)
                        }.orEmpty()
                    }
                }.getOrDefault("")
            }

            if (ytHtml.isNotBlank()) {
                Regex("\"shortDescription\":\"((?:\\\\.|[^\"\\\\])*)\"").find(ytHtml)?.let { m ->
                    val decodedDesc = runCatching {
                        json.decodeFromString<String>("\"${m.groupValues[1]}\"")
                    }.getOrDefault("")
                    if (decodedDesc.isNotBlank()) {
                        description = decodedDesc
                    }
                }
                if (taggedPoiName.isBlank()) {
                    Regex("\"locationName\":\\{\"simpleText\":\"((?:\\\\.|[^\"\\\\])+)\"").find(ytHtml)?.let { lm ->
                        taggedPoiName = runCatching { json.decodeFromString<String>("\"${lm.groupValues[1]}\"") }.getOrDefault("").trim()
                    }
                }
                Regex("\"chapterRenderer\":\\{\"title\":\\{\"simpleText\":\"((?:\\\\.|[^\"\\\\])+)\"").findAll(ytHtml).forEach { cm ->
                    val chTitle = runCatching {
                        json.decodeFromString<String>("\"${cm.groupValues[1]}\"")
                    }.getOrDefault("").trim()
                    if (chTitle.length in 3..65 && !chTitle.equals("intro", true) && !chTitle.equals("outro", true)) {
                        extraExtractedLines.add("📍 $chTitle")
                    }
                }
            }
        }

        // 2d. Google Maps HTML / OpenGraph fallback (important for short maps.app.goo.gl links & shared Google Maps lists!)
        if (detectedSource == SourceType.GOOGLE_MAPS && initialHtml.isNotBlank()) {
            val ogTitle = extractMetaTag(initialHtml, "og:title").orEmpty()
                .removeSuffix(" · Google Maps")
                .removeSuffix(" - Google Maps")
                .trim()
            val ogDesc = extractMetaTag(initialHtml, "og:description").orEmpty().trim()
            if (ogTitle.isNotBlank() && !isBoilerplatePlatformTitle(ogTitle) && title.isBlank()) {
                title = ogTitle
                if (taggedPoiName.isBlank()) taggedPoiName = ogTitle
            }
            if (ogDesc.isNotBlank() && !isBoilerplatePlatformTitle(ogDesc)) {
                description = ogDesc
            }
            if (explicitLat == null || explicitLng == null) {
                Regex("center=(-?\\d+\\.\\d+)%2C(-?\\d+\\.\\d+)").find(initialHtml)?.let { m ->
                    explicitLat = m.groupValues[1].toDoubleOrNull()
                    explicitLng = m.groupValues[2].toDoubleOrNull()
                }
            }
        }

        // 3. Generic OpenGraph / HTML fallback for blogs & any remaining fields
        if (initialHtml.isNotBlank()) {
            if (title.isBlank()) {
                title = cleanSocialTitle(
                    extractMetaTag(initialHtml, "og:title")
                        ?: extractHtmlTitle(initialHtml)
                        ?: ""
                )
            }
            if (description.isBlank()) {
                val ogDesc = extractMetaTag(initialHtml, "og:description")
                    ?: extractMetaTag(initialHtml, "description")
                    ?: ""
                if (!isBoilerplatePlatformTitle(ogDesc)) {
                    description = ogDesc
                }
            }
            if (thumb.isBlank()) {
                thumb = extractMetaTag(initialHtml, "og:image").orEmpty()
            }
            if (videoStream.isBlank()) {
                videoStream = extractMetaTag(initialHtml, "og:video:secure_url")
                    ?: extractMetaTag(initialHtml, "og:video")
                    ?: ""
            }
        }

        // 4. On-Device ML Kit OCR on the Video Cover Thumbnail & Sampled Video Frames!
        val ocrVideoText = if (detectedSource in setOf(SourceType.TIKTOK, SourceType.INSTAGRAM, SourceType.YOUTUBE)) {
            ocrRemoteMediaFrames(thumbUrl = thumb, videoStreamUrl = videoStream, creatorHandle = author)
        } else ""
        if (ocrVideoText.isNotBlank()) {
            extraExtractedLines.add(ocrVideoText)
        }

        val extraUserText = rawUrl.replace(cleanUrl, "").trim()
        val poiLine = if (taggedPoiName.isNotBlank()) {
            if (taggedPoiCity.isNotBlank() && !taggedPoiName.contains(taggedPoiCity, true)) {
                "📍 $taggedPoiName, $taggedPoiCity"
            } else {
                "📍 $taggedPoiName"
            }
        } else ""

        val combinedDescription = buildList {
            if (poiLine.isNotBlank()) add(poiLine)
            if (title.isNotBlank()) add(title)
            if (description.isNotBlank()) add(description)
            addAll(extraExtractedLines)
            if (extraUserText.isNotBlank()) add(extraUserText)
        }.distinct().joinToString("\n")

        val fallbackDisplayTitle = when {
            title.isNotBlank() -> title
            taggedPoiName.isNotBlank() -> taggedPoiName
            description.isNotBlank() -> description.lineSequence().first().take(80)
            else -> slugTitleFromUrl(finalUrl)
        }

        ExtractedSocialPost(
            resolvedUrl = finalUrl,
            title = fallbackDisplayTitle,
            authorHandle = if (author.isNotBlank()) "@${author.removePrefix("@")}" else detectedSource.displayName,
            description = combinedDescription,
            thumbnailUrl = thumb,
            videoStreamUrl = videoStream,
            sourceType = detectedSource,
            explicitLat = explicitLat,
            explicitLng = explicitLng,
            taggedPoiName = taggedPoiName,
            taggedPoiCity = taggedPoiCity,
            ocrExtractedText = ocrVideoText
        )
    }

    private fun isUsefulOcrLine(raw: String, handleClean: String): Boolean {
        val txt = raw.trim()
        if (txt.length !in 3..64) return false
        val lower = txt.lowercase(Locale.US)
        val uiNoise = setOf(
            "tiktok", "instagram", "reels", "shorts", "following", "for you", "friends",
            "original sound", "original audio", "promoted", "sponsored", "shop now",
            "learn more", "sign up", "log in", "search", "share", "comment", "reply",
            "translate", "see translation", "more", "capcut"
        )
        if (lower in uiNoise) return false
        if (lower.startsWith("original sound") || lower.startsWith("original audio") || lower.contains("capcut")) return false
        if (handleClean.isNotBlank() && lower.contains(handleClean)) return false
        if (txt.startsWith("@")) return false
        if (txt.matches(Regex("^[\\d:%\\s+.,/\\-•|]+$"))) return false
        if (txt.matches(Regex("^\\d+(?:\\.\\d+)?[kKmM]?\\s*(?:likes|views|comments|shares)?$", RegexOption.IGNORE_CASE))) return false
        return true
    }

    private suspend fun ocrMultipleImageUrls(
        urls: List<String>,
        creatorHandle: String
    ): String = withContext(Dispatchers.IO) {
        if (urls.isEmpty()) return@withContext ""
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val collected = LinkedHashSet<String>()
        val handleClean = creatorHandle.removePrefix("@").lowercase(Locale.US)
        try {
            for (u in urls.take(6)) {
                runCatching {
                    val req = Request.Builder().url(u).header("User-Agent", DESKTOP_BROWSER_UA).build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val bytes = resp.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty()) {
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    val vision = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                                    vision.textBlocks.flatMap { it.lines }.forEach { line ->
                                        if (isUsefulOcrLine(line.text, handleClean)) {
                                            collected.add("📍 ${line.text.trim()}")
                                        }
                                    }
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { recognizer.close() }
        }
        collected.joinToString("\n")
    }

    /**
     * Runs real on-device Google ML Kit OCR on a social post's cover thumbnail AND up to 5 keyframes
     * sampled directly from its video stream (bounded by a fast timeout so UI stays snappy).
     */
    private suspend fun ocrRemoteMediaFrames(
        thumbUrl: String,
        videoStreamUrl: String,
        creatorHandle: String
    ): String = withContext(Dispatchers.IO) {
        if (thumbUrl.isBlank() && videoStreamUrl.isBlank()) return@withContext ""
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val collectedLines = LinkedHashSet<String>()
        val handleClean = creatorHandle.removePrefix("@").lowercase(Locale.US)

        fun acceptOcrLine(raw: String) {
            if (isUsefulOcrLine(raw, handleClean)) {
                collectedLines.add("📍 ${raw.trim()}")
            }
        }

        try {
            // 1. OCR high-res cover thumbnail
            if (thumbUrl.startsWith("http", true)) {
                runCatching {
                    val req = Request.Builder().url(thumbUrl).header("User-Agent", DESKTOP_BROWSER_UA).build()
                    WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val bytes = resp.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty()) {
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    val vision = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                                    vision.textBlocks.flatMap { it.lines }.forEach { acceptOcrLine(it.text) }
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
            }

            // 2. Sample up to 5 keyframes from direct MP4 video stream if available
            if (videoStreamUrl.startsWith("http", true) && !videoStreamUrl.contains(".m3u8", true)) {
                withTimeoutOrNull(7_000L) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(
                            videoStreamUrl,
                            mapOf("User-Agent" to DESKTOP_BROWSER_UA)
                        )
                        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 12_000L
                        val sampleUsList = listOf(0.12, 0.30, 0.50, 0.70, 0.88)
                            .map { frac -> ((durMs * frac).toLong().coerceIn(400L, 28_000L)) * 1000L }
                            .distinct()
                        for (timeUs in sampleUsList) {
                            val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: continue
                            val vision = recognizer.process(InputImage.fromBitmap(frame, 0)).await()
                            vision.textBlocks.flatMap { it.lines }.forEach { acceptOcrLine(it.text) }
                            frame.recycle()
                        }
                    } catch (_: Throwable) {
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }
        } finally {
            runCatching { recognizer.close() }
        }

        collectedLines.joinToString("\n")
    }

    private data class TikTokHydrationExtract(
        val caption: String,
        val author: String,
        val coverUrl: String,
        val poiName: String,
        val poiCity: String,
        val overlayTexts: List<String>
    )

    private fun parseTikTokHydrationJson(html: String): TikTokHydrationExtract? {
        val scriptMatch = Regex(
            "<script[^>]+id=[\"']__UNIVERSAL_DATA_FOR_REHYDRATION__[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(html) ?: return null

        return runCatching {
            val root = json.parseToJsonElement(scriptMatch.groupValues[1]).jsonObject
            val defaultScope = root["__DEFAULT_SCOPE__"]?.jsonObject ?: return null
            val detailEntry = defaultScope.entries.firstOrNull { (k, v) ->
                k.contains("video-detail", true) || (v is JsonObject && "itemInfo" in v.jsonObject)
            }?.value?.jsonObject ?: return null
            val itemStruct = detailEntry["itemInfo"]
                ?.jsonObject?.get("itemStruct")?.jsonObject
                ?: return null

            val desc = itemStruct["desc"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val author = itemStruct["author"]?.jsonObject?.get("uniqueId")?.jsonPrimitive?.contentOrNull.orEmpty()
            val cover = itemStruct["video"]?.jsonObject?.get("originCover")?.jsonPrimitive?.contentOrNull
                ?: itemStruct["video"]?.jsonObject?.get("cover")?.jsonPrimitive?.contentOrNull
                ?: ""
            val poi = itemStruct["poi"]?.jsonObject
            val poiName = (poi?.get("name")?.jsonPrimitive?.contentOrNull
                ?: poi?.get("title")?.jsonPrimitive?.contentOrNull).orEmpty().trim()
            val poiCity = listOfNotNull(
                poi?.get("city")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                poi?.get("address")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ).firstOrNull().orEmpty()

            val overlays = mutableListOf<String>()
            // On-screen creator text stickers burned onto the TikTok video!
            itemStruct["stickersOnItem"]?.jsonArray?.forEach { st ->
                st.jsonObject["stickerText"]?.jsonArray?.forEach { lineEl ->
                    val txt = lineEl.jsonPrimitive.contentOrNull?.trim().orEmpty()
                    if (txt.length >= 3) overlays.add(txt)
                }
            }
            // TikTok Photo Mode carousel slide titles/captions
            itemStruct["imagePost"]?.jsonObject?.let { imgPost ->
                imgPost["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { overlays.add(it) }
                imgPost["images"]?.jsonArray?.forEach { img ->
                    img.jsonObject["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { overlays.add(it) }
                }
            }

            TikTokHydrationExtract(
                caption = desc,
                author = author,
                coverUrl = cover,
                poiName = poiName,
                poiCity = poiCity,
                overlayTexts = overlays.distinct()
            )
        }.getOrNull()
    }

    /**
     * Runs real on-device OCR (Google ML Kit Text Recognition) across user-selected screenshots.
     */
    suspend fun extractTextFromScreenshots(
        context: Context,
        uris: List<Uri>
    ): String = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext ""
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val lines = mutableListOf<String>()
            for (uri in uris) {
                runCatching {
                    val image = InputImage.fromFilePath(context, uri)
                    val visionText = recognizer.process(image).await()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val txt = line.text.trim()
                            if (txt.length >= 3 && !txt.matches(Regex("^[\\d:%\\s+-]+$"))) {
                                lines.add(txt)
                            }
                        }
                    }
                }
            }
            lines.distinct().joinToString("\n")
        } finally {
            runCatching { recognizer.close() }
        }
    }

    /**
     * Copies transient picker/share `content://` images or videos into `filesDir/saved_media/`
     * so everything the user inputs into Relax stays viewable permanently across restarts.
     */
    suspend fun persistMediaUrisToLocalVault(
        context: Context,
        uris: List<Uri>,
        defaultExt: String = "jpg"
    ): List<String> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        val vaultDir = File(context.filesDir, "saved_media").apply { mkdirs() }
        uris.mapNotNull { uri ->
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme == "http" || scheme == "https" || scheme == "file") {
                uri.toString()
            } else {
                runCatching {
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    val ext = when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        mime.contains("mp4") -> "mp4"
                        mime.contains("video") -> "mp4"
                        else -> defaultExt
                    }
                    val destFile = File(vaultDir, "vault_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (destFile.exists() && destFile.length() > 0L) {
                        Uri.fromFile(destFile).toString()
                    } else {
                        uri.toString()
                    }
                }.getOrDefault(uri.toString())
            }
        }
    }

    /**
     * Copies a user-selected PDF ticket, boarding pass, or image attachment into `filesDir/saved_media/`
     * and returns `(localFileUri, originalDisplayName, mimeType)`.
     */
    suspend fun persistDocumentAttachmentToVault(
        context: Context,
        uri: Uri
    ): Triple<String, String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val mime = cr.getType(uri)?.lowercase(Locale.US).orEmpty().ifBlank { "application/pdf" }
            var displayName = ""
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx).orEmpty()
                }
            }
            val ext = when {
                mime.contains("pdf") || displayName.endsWith(".pdf", true) -> "pdf"
                mime.contains("png") || displayName.endsWith(".png", true) -> "png"
                mime.contains("webp") || displayName.endsWith(".webp", true) -> "webp"
                mime.contains("image") -> "jpg"
                else -> "pdf"
            }
            val vaultDir = File(context.filesDir, "saved_media").apply { mkdirs() }
            val destFile = File(vaultDir, "doc_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
            cr.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (!destFile.exists() || destFile.length() == 0L) return@withContext null
            val cleanTitle = displayName
                .substringBeforeLast(".")
                .replace("_", " ")
                .trim()
                .ifBlank { if (ext == "pdf") "Attached PDF Ticket" else "Attached Pass" }
            val resolvedMime = if (ext == "pdf") "application/pdf" else if (mime.startsWith("image/")) mime else "image/jpeg"
            Triple(Uri.fromFile(destFile).toString(), cleanTitle, resolvedMime)
        }.getOrNull()
    }

    private fun extractFirstUrl(text: String): String? {
        return Regex("https?://[^\\s<>\"']+").find(text)?.value
    }

    private fun extractMetaTag(html: String, prop: String): String? {
        val p1 = Regex("<meta[^>]+(?:property|name)=[\"']$prop[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val p2 = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']$prop[\"']", RegexOption.IGNORE_CASE)
        val raw = p1.find(html)?.groupValues?.getOrNull(1) ?: p2.find(html)?.groupValues?.getOrNull(1)
        return raw?.let { stripHtml(it).trim() }?.takeIf { it.isNotBlank() }
    }

    private fun extractHtmlTitle(html: String): String? {
        val m = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE).find(html)
        return m?.groupValues?.getOrNull(1)?.let { stripHtml(it).trim() }?.takeIf { it.isNotBlank() }
    }

    private fun slugTitleFromUrl(url: String): String {
        val path = url.substringAfter("://").substringAfter("/").substringBefore("?")
        val segs = path.split("/").filter { it.length > 2 && !it.startsWith("@") && it !in setOf("reel", "p", "video", "watch", "shorts", "maps", "place") }
        return segs.lastOrNull()?.replace("-", " ")?.replace("_", " ")?.replace("+", " ")
            ?.replaceFirstChar { it.uppercase() }
            ?: "Imported Social Post"
    }

    fun stripHtml(html: String): String {
        return runCatching {
            Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
        }.getOrDefault(html.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun inferPlaceHintFromCaption(caption: String, fallbackTag: String): Triple<String, String, String> {
        val text = "$caption $fallbackTag".lowercase(Locale.US)
        val knownHints = listOf(
            Triple("tokyo", "Japan", "JP"),
            Triple("kyoto", "Japan", "JP"),
            Triple("osaka", "Japan", "JP"),
            Triple("hokkaido", "Japan", "JP"),
            Triple("japan", "Japan", "JP"),
            Triple("rome", "Italy", "IT"),
            Triple("florence", "Italy", "IT"),
            Triple("venice", "Italy", "IT"),
            Triple("milan", "Italy", "IT"),
            Triple("amalfi", "Italy", "IT"),
            Triple("positano", "Italy", "IT"),
            Triple("italy", "Italy", "IT"),
            Triple("paris", "France", "FR"),
            Triple("nice", "France", "FR"),
            Triple("lyon", "France", "FR"),
            Triple("france", "France", "FR"),
            Triple("barcelona", "Spain", "ES"),
            Triple("madrid", "Spain", "ES"),
            Triple("seville", "Spain", "ES"),
            Triple("spain", "Spain", "ES"),
            Triple("london", "United Kingdom", "GB"),
            Triple("edinburgh", "United Kingdom", "GB"),
            Triple("scotland", "United Kingdom", "GB"),
            Triple("new york", "United States", "US"),
            Triple("nyc", "United States", "US"),
            Triple("california", "United States", "US"),
            Triple("lisbon", "Portugal", "PT"),
            Triple("porto", "Portugal", "PT"),
            Triple("portugal", "Portugal", "PT"),
            Triple("reykjavik", "Iceland", "IS"),
            Triple("iceland", "Iceland", "IS"),
            Triple("bali", "Indonesia", "ID"),
            Triple("bangkok", "Thailand", "TH"),
            Triple("thailand", "Thailand", "TH"),
            Triple("seoul", "South Korea", "KR"),
            Triple("korea", "South Korea", "KR"),
            Triple("athens", "Greece", "GR"),
            Triple("santorini", "Greece", "GR"),
            Triple("greece", "Greece", "GR"),
            Triple("zurich", "Switzerland", "CH"),
            Triple("switzerland", "Switzerland", "CH"),
            Triple("amsterdam", "Netherlands", "NL"),
            Triple("berlin", "Germany", "DE"),
            Triple("munich", "Germany", "DE"),
            Triple("germany", "Germany", "DE"),
            Triple("vienna", "Austria", "AT"),
            Triple("prague", "Czechia", "CZ"),
            Triple("istanbul", "Türkiye", "TR"),
            Triple("sydney", "Australia", "AU"),
            Triple("melbourne", "Australia", "AU"),
            Triple("mexico", "Mexico", "MX")
        )
        for ((kw, country, cc) in knownHints) {
            val matched = if (kw == "nice") {
                Regex("(?:#nice\\b|\\bnice,\\s*france\\b|\\bin\\s+nice\\b)", RegexOption.IGNORE_CASE).containsMatchIn("$caption $fallbackTag")
            } else {
                Regex("(?:\\b|#)${Regex.escape(kw)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
            }
            if (matched) {
                val displayCity = kw.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }.let {
                    if (it.equals(country, true)) country else it
                }
                return Triple(displayCity, country, cc)
            }
        }
        return Triple("Worldwide", "Explore", "")
    }
}
