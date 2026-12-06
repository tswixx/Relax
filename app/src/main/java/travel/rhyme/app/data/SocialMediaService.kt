package travel.rhyme.app.data

import android.content.Context
import android.net.Uri
import android.text.Html
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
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
    val explicitLng: Double? = null
)

object SocialMediaService {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val UA = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 RelaxApp/2.0"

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

    /**
     * Fetches real metadata (title, caption, author, coordinates, OpenGraph/oEmbed) from ANY URL
     * (TikTok, Instagram, YouTube, Google Maps, travel blogs) so spot extraction matches the ACTUAL link!
     */
    suspend fun fetchPostMetadataFromUrl(rawUrl: String): ExtractedSocialPost = withContext(Dispatchers.IO) {
        val cleanUrl = extractFirstUrl(rawUrl) ?: rawUrl.trim()
        val detectedSource = when {
            cleanUrl.contains("tiktok.com", true) -> SourceType.TIKTOK
            cleanUrl.contains("instagram.com", true) -> SourceType.INSTAGRAM
            cleanUrl.contains("youtube.com", true) || cleanUrl.contains("youtu.be", true) -> SourceType.YOUTUBE
            cleanUrl.contains("maps.app.goo.gl", true) || cleanUrl.contains("google.com/maps", true) || cleanUrl.contains("goo.gl/maps", true) -> SourceType.GOOGLE_MAPS
            else -> SourceType.WEB
        }

        var finalUrl = cleanUrl
        var title = ""
        var description = ""
        var author = ""
        var thumb = ""
        var videoStream = ""
        var explicitLat: Double? = null
        var explicitLng: Double? = null

        // 1. TikTok official oEmbed API (returns real video caption & creator!)
        if (detectedSource == SourceType.TIKTOK) {
            runCatching {
                val oembed = "https://www.tiktok.com/oembed?url=${URLEncoder.encode(cleanUrl, "UTF-8")}"
                val req = Request.Builder().url(oembed).header("User-Agent", UA).build()
                WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        title = obj["title"]?.jsonPrimitive?.content.orEmpty()
                        author = obj["author_name"]?.jsonPrimitive?.content.orEmpty()
                        thumb = obj["thumbnail_url"]?.jsonPrimitive?.content.orEmpty()
                    }
                }
            }
        }

        // 2. YouTube official oEmbed API (returns exact video title & channel!)
        if (detectedSource == SourceType.YOUTUBE) {
            runCatching {
                val oembed = "https://www.youtube.com/oembed?url=${URLEncoder.encode(cleanUrl, "UTF-8")}&format=json"
                val req = Request.Builder().url(oembed).header("User-Agent", UA).build()
                WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        title = obj["title"]?.jsonPrimitive?.content.orEmpty()
                        author = obj["author_name"]?.jsonPrimitive?.content.orEmpty()
                        thumb = obj["thumbnail_url"]?.jsonPrimitive?.content.orEmpty()
                    }
                }
            }
        }

        // 3. Follow redirects + scrape OpenGraph / HTML <title> / Google Maps coordinates
        runCatching {
            val pathLower = cleanUrl.substringBefore("?").lowercase(Locale.US)
            if (pathLower.endsWith(".mp4") || pathLower.endsWith(".m3u8") || pathLower.endsWith(".webm") || pathLower.endsWith(".mov")) {
                videoStream = cleanUrl
                return@runCatching
            }
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                finalUrl = resp.request.url.toString()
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

                // Parse Google Maps URL coordinates & place name if present!
                val coordMatch = Regex("@(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)").find(finalUrl)
                    ?: Regex("!3d(-?\\d+\\.\\d+)!4d(-?\\d+\\.\\d+)").find(finalUrl)
                if (coordMatch != null) {
                    explicitLat = coordMatch.groupValues[1].toDoubleOrNull()
                    explicitLng = coordMatch.groupValues[2].toDoubleOrNull()
                }
                val placePathMatch = Regex("/maps/place/([^/@?]+)").find(finalUrl)
                if (placePathMatch != null && title.isBlank()) {
                    title = URLDecoder.decode(placePathMatch.groupValues[1].replace("+", " "), "UTF-8")
                }

                val html = resp.body?.source()?.let { src ->
                    src.request(120_000L)
                    val len = minOf(src.buffer.size, 120_000L)
                    src.buffer.clone().readString(len, Charsets.UTF_8)
                }.orEmpty()
                if (title.isBlank()) {
                    title = extractMetaTag(html, "og:title")
                        ?: extractHtmlTitle(html)
                        ?: ""
                }
                if (description.isBlank()) {
                    description = extractMetaTag(html, "og:description")
                        ?: extractMetaTag(html, "description")
                        ?: ""
                }
                if (thumb.isBlank()) {
                    thumb = extractMetaTag(html, "og:image").orEmpty()
                }
                if (videoStream.isBlank()) {
                    videoStream = extractMetaTag(html, "og:video:secure_url")
                        ?: extractMetaTag(html, "og:video")
                        ?: ""
                }
            }
        }

        // Also include any extra caption text the user pasted alongside the URL
        val extraUserText = rawUrl.replace(cleanUrl, "").trim()
        val combinedDescription = listOf(title, description, extraUserText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")

        ExtractedSocialPost(
            resolvedUrl = finalUrl,
            title = title.ifBlank { slugTitleFromUrl(finalUrl) },
            authorHandle = if (author.isNotBlank()) "@${author.removePrefix("@")}" else detectedSource.displayName,
            description = combinedDescription,
            thumbnailUrl = thumb,
            videoStreamUrl = videoStream,
            sourceType = detectedSource,
            explicitLat = explicitLat,
            explicitLng = explicitLng
        )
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
