package arun.com.chromer.customtab

import android.content.Context
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * LinkSheet-compatible URL processing pipeline (v2.4.0):
 * - FastForward query-param redirect bypass (offline)
 * - Embed mirror resolution (fxtwitter/vxtwitter/ddinstagram/rxddit/vxtiktok)
 * - ClearURLs tracking parameter removal (global + host-specific rules)
 * - LibRedirect FOSS frontend redirection with per-service toggles
 * - Follow redirects & AMP2HTML resolution with local cache and SSRF guard
 * - Downloadable link detection (extension + HEAD Content-Type/Disposition)
 */
object LinkPipeline {

  data class ProcessedLink(
    val originalUrl: String,
    val finalUrl: String,
    val fastForwarded: Boolean = false,
    val embedResolved: Boolean = false,
    val cleanedCount: Int = 0,
    val libRedirectService: String? = null,
    val urlBeforeLibRedirect: String? = null,
    val ampResolved: Boolean = false,
    val redirected: Boolean = false,
    val isDownloadable: Boolean = false
  )

  private val redirectCache = LruCache<String, String>(128)
  private val ampCache = LruCache<String, String>(128)

  private val GLOBAL_TRACKING_PARAMS = setOf(
    "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
    "utm_id", "utm_source_platform", "utm_creative_format", "utm_marketing_tactic",
    "fbclid", "gclid", "gbraid", "wbraid", "dclid", "msclkid", "yclid",
    "mc_cid", "mc_eid", "_hsenc", "_hsmi", "hsCtaTracking", "mkt_tok",
    "vero_conv", "vero_id", "nr_email_referer", "oly_enc_id", "oly_anon_id",
    "rb_clickid", "s_cid", "wickedid", "twclid", "ttclid", "li_fat_id",
    "igshid", "igsh", "__tn__", "mibextid", "ref_src", "ref_url",
    "spm", "scm", "algo_pvid", "algo_expid", "btsid", "ws_ab_test",
    "pk_campaign", "pk_kwd", "pk_source", "pk_medium", "pk_content",
    "mtm_campaign", "mtm_kwd", "mtm_source", "mtm_medium", "mtm_content",
    "_ga", "_gl", "icid", "ncid", "srsltid"
  )

  private val HOST_TRACKING_PARAMS: Map<String, Set<String>> = mapOf(
    "youtube.com" to setOf("si", "feature", "pp", "ab_channel"),
    "youtu.be" to setOf("si", "feature", "pp"),
    "x.com" to setOf("s", "t"),
    "twitter.com" to setOf("s", "t"),
    "open.spotify.com" to setOf("si", "nd"),
    "amazon.com" to setOf("tag", "ref_", "psc", "qid", "sr", "keywords", "dib", "dib_tag"),
    "amazon.co.jp" to setOf("tag", "ref_", "psc", "qid", "sr", "keywords", "dib", "dib_tag"),
    "reddit.com" to setOf("share_id", "utm_name"),
    "tiktok.com" to setOf("_r", "_t", "is_from_webapp", "sender_device")
  )

  private val EMBED_MIRRORS: Map<String, String> = mapOf(
    "fxtwitter.com" to "x.com",
    "vxtwitter.com" to "x.com",
    "fixupx.com" to "x.com",
    "fixvx.com" to "x.com",
    "twittpr.com" to "x.com",
    "ddinstagram.com" to "instagram.com",
    "instagramez.com" to "instagram.com",
    "rxddit.com" to "reddit.com",
    "vxreddit.com" to "reddit.com",
    "vxtiktok.com" to "tiktok.com"
  )

  private val SHORTENER_HOSTS = setOf(
    "bit.ly", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "amzn.to",
    "buff.ly", "rb.gy", "is.gd", "s.id", "t.ly", "v.gd", "shorturl.at",
    "lnkd.in", "youtu.be", "fb.me", "dlvr.it", "ift.tt", "ht.ly"
  )

  private val DOWNLOAD_EXTENSIONS = setOf(
    "apk", "zip", "tar", "gz", "7z", "rar", "pdf", "epub", "mobi",
    "mp3", "m4a", "flac", "wav", "ogg", "mp4", "mkv", "webm",
    "exe", "dmg", "pkg", "deb", "rpm", "iso", "img", "bin",
    "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "json"
  )

  data class LibRedirectRule(
    val serviceId: String,
    val displayName: String,
    val sourceHosts: Set<String>,
    val defaultInstance: String
  )

  val LIBREDIRECT_RULES = listOf(
    LibRedirectRule(
      serviceId = "youtube",
      displayName = "YouTube (Piped)",
      sourceHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be", "music.youtube.com"),
      defaultInstance = "https://piped.video"
    ),
    LibRedirectRule(
      serviceId = "twitter",
      displayName = "X / Twitter (Nitter)",
      sourceHosts = setOf("twitter.com", "www.twitter.com", "mobile.twitter.com", "x.com", "www.x.com"),
      defaultInstance = "https://xcancel.com"
    ),
    LibRedirectRule(
      serviceId = "reddit",
      displayName = "Reddit (Redlib)",
      sourceHosts = setOf("reddit.com", "www.reddit.com", "old.reddit.com", "new.reddit.com"),
      defaultInstance = "https://redlib.catsarch.com"
    ),
    LibRedirectRule(
      serviceId = "medium",
      displayName = "Medium (Scribe)",
      sourceHosts = setOf("medium.com", "www.medium.com"),
      defaultInstance = "https://scribe.rip"
    ),
    LibRedirectRule(
      serviceId = "wikipedia",
      displayName = "Wikipedia (Wikiless)",
      sourceHosts = setOf("wikipedia.org", "en.wikipedia.org", "ja.wikipedia.org"),
      defaultInstance = "https://wikiless.org"
    ),
    LibRedirectRule(
      serviceId = "fandom",
      displayName = "Fandom (BreezeWiki)",
      sourceHosts = setOf("fandom.com", "www.fandom.com"),
      defaultInstance = "https://breezewiki.com"
    )
  )

  fun processOffline(context: Context, inputUrl: String): ProcessedLink {
    var current = inputUrl
    var fastForwarded = false
    var embedResolved = false
    var cleanedCount = 0
    var libRedirectService: String? = null
    var urlBeforeLibRedirect: String? = null
    var ampResolved = false

    if (LinkPreferences.isFastForwardEnabled(context)) {
      val bypassed = applyFastForward(current)
      if (bypassed != null && bypassed != current) {
        current = bypassed
        fastForwarded = true
      }
    }

    if (LinkPreferences.isEmbedResolveEnabled(context)) {
      val unembedded = resolveEmbedMirror(current)
      if (unembedded != null && unembedded != current) {
        current = unembedded
        embedResolved = true
      }
    }

    if (LinkPreferences.isAmp2HtmlEnabled(context)) {
      val deamped = stripAmpPattern(current)
      if (deamped != null && deamped != current) {
        current = deamped
        ampResolved = true
      }
    }

    if (LinkPreferences.isClearUrlsEnabled(context)) {
      val (cleaned, count) = cleanTrackingParams(current)
      current = cleaned
      cleanedCount = count
    }

    if (LinkPreferences.isLibRedirectEnabled(context)) {
      val redirected = applyLibRedirect(context, current)
      if (redirected != null && redirected.first != current) {
        urlBeforeLibRedirect = current
        current = redirected.first
        libRedirectService = redirected.second
      }
    }

    val downloadable = isLikelyDownloadUrl(current)
    return ProcessedLink(
      originalUrl = inputUrl,
      finalUrl = current,
      fastForwarded = fastForwarded,
      embedResolved = embedResolved,
      cleanedCount = cleanedCount,
      libRedirectService = libRedirectService,
      urlBeforeLibRedirect = urlBeforeLibRedirect,
      ampResolved = ampResolved,
      isDownloadable = downloadable
    )
  }

  fun applyFastForward(url: String): String? {
    val uri = try { Uri.parse(url) } catch (_: Exception) { return null }
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val path = uri.path.orEmpty()
    val paramCandidate: String? = when {
      (host == "l.facebook.com" || host == "lm.facebook.com") && path.startsWith("/l.php") ->
        uri.getQueryParameter("u")
      host == "l.instagram.com" ->
        uri.getQueryParameter("u")
      (host == "google.com" || host.startsWith("google.")) && path == "/url" ->
        uri.getQueryParameter("q") ?: uri.getQueryParameter("url")
      host == "youtube.com" && path == "/redirect" ->
        uri.getQueryParameter("q")
      host == "out.reddit.com" ->
        uri.getQueryParameter("url")
      host == "t.umblr.com" && path == "/redirect" ->
        uri.getQueryParameter("z")
      host == "vk.com" && path == "/away.php" ->
        uri.getQueryParameter("to")
      host == "steamcommunity.com" && path.startsWith("/linkfilter") ->
        uri.getQueryParameter("u") ?: uri.getQueryParameter("url")
      host == "slack-redir.net" && path == "/link" ->
        uri.getQueryParameter("url")
      host == "getpocket.com" && path == "/redirect" ->
        uri.getQueryParameter("url")
      host == "disq.us" && path == "/url" ->
        uri.getQueryParameter("url")
      else -> null
    }
    val decoded = paramCandidate?.let {
      try {
        URLDecoder.decode(it, StandardCharsets.UTF_8.name())
      } catch (_: Exception) {
        it
      }
    }?.trim() ?: return null
    return if (decoded.startsWith("http://") || decoded.startsWith("https://")) decoded else null
  }

  fun resolveEmbedMirror(url: String): String? {
    val uri = try { Uri.parse(url) } catch (_: Exception) { return null }
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val targetHost = EMBED_MIRRORS[host] ?: return null
    return uri.buildUpon().authority(targetHost).build().toString()
  }

  fun stripAmpPattern(url: String): String? {
    val uri = try { Uri.parse(url) } catch (_: Exception) { return null }
    val host = uri.host?.lowercase() ?: return null
    val path = uri.path.orEmpty()
    if ((host == "www.google.com" || host == "google.com") && path.startsWith("/amp/s/")) {
      val inner = path.removePrefix("/amp/s/")
      if (inner.contains('.')) {
        val query = uri.encodedQuery?.let { "?$it" }.orEmpty()
        return "https://$inner$query"
      }
    }
    if (host.endsWith(".cdn.ampproject.org") && path.startsWith("/c/s/")) {
      val inner = path.removePrefix("/c/s/")
      if (inner.contains('.')) {
        val query = uri.encodedQuery?.let { "?$it" }.orEmpty()
        return "https://$inner$query"
      }
    }
    // A bare "/amp" path suffix is not stripped here: repositories, tags and
    // articles can legitimately end in "amp" (github.com/ampproject/amp).
    // resolveAmpCanonical() reads the page's canonical link instead.
    return null
  }

  fun cleanTrackingParams(url: String): Pair<String, Int> {
    val uri = try { Uri.parse(url) } catch (_: Exception) { return url to 0 }
    val names = uri.queryParameterNames
    if (names.isEmpty()) return url to 0
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
    val hostParams = HOST_TRACKING_PARAMS.entries
      .firstOrNull { host == it.key || host.endsWith("." + it.key) }
      ?.value
      .orEmpty()

    var removed = 0
    val builder = uri.buildUpon().clearQuery()
    for (name in names) {
      val lower = name.lowercase()
      if (lower in GLOBAL_TRACKING_PARAMS || lower.startsWith("utm_") || lower in hostParams) {
        removed += uri.getQueryParameters(name).size.coerceAtLeast(1)
      } else {
        for (value in uri.getQueryParameters(name)) {
          builder.appendQueryParameter(name, value)
        }
      }
    }
    if (removed == 0) return url to 0
    return builder.build().toString() to removed
  }

  fun applyLibRedirect(context: Context, url: String): Pair<String, String>? {
    val uri = try { Uri.parse(url) } catch (_: Exception) { return null }
    val host = uri.host?.lowercase() ?: return null
    for (rule in LIBREDIRECT_RULES) {
      if (!LinkPreferences.isLibRedirectServiceEnabled(context, rule.serviceId)) continue
      val matches = host in rule.sourceHosts ||
        (rule.serviceId == "fandom" && host.endsWith(".fandom.com")) ||
        (rule.serviceId == "wikipedia" && host.endsWith(".wikipedia.org"))
      if (!matches) continue

      val instanceBase = LinkPreferences.getLibRedirectInstance(context, rule.serviceId)
        ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        ?: rule.defaultInstance
      val instanceUri = Uri.parse(instanceBase)
      val instanceAuthority = instanceUri.authority ?: continue
      val converted = if (rule.serviceId == "fandom") {
        // BreezeWiki: https://breezewiki.com/<wiki>/wiki/<Page>
        val wiki = host.removeSuffix(".fandom.com")
        if (wiki == host || wiki.isBlank() || wiki == "www") continue
        uri.buildUpon()
          .scheme(instanceUri.scheme ?: "https")
          .authority(instanceAuthority)
          .encodedPath("/" + wiki + (uri.encodedPath ?: ""))
          .build()
          .toString()
      } else if (rule.serviceId == "wikipedia") {
        // Wikiless keeps the language as ?lang=xx.
        val lang = host.removeSuffix(".wikipedia.org").removePrefix("m.").substringBefore('.')
        val b = uri.buildUpon()
          .scheme(instanceUri.scheme ?: "https")
          .authority(instanceAuthority)
        if (lang.isNotBlank() && lang != host && lang != "www" && uri.getQueryParameter("lang") == null) {
          b.appendQueryParameter("lang", lang)
        }
        b.build().toString()
      } else if (host == "youtu.be") {
        val videoId = uri.pathSegments.firstOrNull().orEmpty()
        if (videoId.isBlank()) {
          uri.buildUpon().scheme(instanceUri.scheme ?: "https").authority(instanceAuthority).build().toString()
        } else {
          uri.buildUpon()
            .scheme(instanceUri.scheme ?: "https")
            .authority(instanceAuthority)
            .path("/watch")
            .appendQueryParameter("v", videoId)
            .build()
            .toString()
        }
      } else {
        uri.buildUpon()
          .scheme(instanceUri.scheme ?: "https")
          .authority(instanceAuthority)
          .build()
          .toString()
      }
      return converted to rule.displayName
    }
    return null
  }

  fun isShortenerHost(url: String): Boolean {
    val host = try { Uri.parse(url).host?.lowercase()?.removePrefix("www.") } catch (_: Exception) { null }
    return host != null && host in SHORTENER_HOSTS
  }

  fun isAmpCandidate(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("/amp") || lower.contains("ampproject.org") || lower.contains("amp=1")
  }

  fun isLikelyDownloadUrl(url: String): Boolean {
    val uri = try { Uri.parse(url) } catch (_: Exception) { return false }
    val path = uri.path?.lowercase().orEmpty()
    val ext = path.substringAfterLast('.', "")
    return ext in DOWNLOAD_EXTENSIONS
  }

  private fun isSafePublicHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val lower = host.lowercase()
    if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".onion")) return false
    return try {
      val addr = InetAddress.getByName(lower)
      val ula = addr is java.net.Inet6Address && (addr.address[0].toInt() and 0xFE) == 0xFC
      !addr.isLoopbackAddress && !addr.isSiteLocalAddress && !addr.isLinkLocalAddress &&
        !addr.isAnyLocalAddress && !ula
    } catch (_: Exception) {
      false
    }
  }

  suspend fun followRedirects(
    context: Context,
    url: String,
    maxHops: Int = 5
  ): String = withContext(Dispatchers.IO) {
    val incognito = LinkPreferences.isIncognitoKillSwitch(context)
    if (!incognito) {
      redirectCache.get(url)?.let { return@withContext it }
    }
    var current = url
    try {
      for (hop in 0 until maxHops) {
        val parsed = URL(current)
        if (!isSafePublicHost(parsed.host)) break
        val conn = (parsed.openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          requestMethod = "HEAD"
          connectTimeout = 2500
          readTimeout = 2500
          setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
        }
        val code = conn.responseCode
        val location = conn.getHeaderField("Location")
        conn.disconnect()
        if (code in 300..399 && !location.isNullOrBlank()) {
          val resolved = URL(parsed, location).toString()
          if (resolved == current) break
          current = resolved
        } else {
          break
        }
      }
      if (LinkPreferences.isClearUrlsEnabled(context)) {
        current = cleanTrackingParams(current).first
      }
      if (!incognito && current != url) {
        redirectCache.put(url, current)
      }
    } catch (_: Exception) {
    }
    current
  }

  suspend fun resolveAmpCanonical(context: Context, url: String): String? = withContext(Dispatchers.IO) {
    val incognito = LinkPreferences.isIncognitoKillSwitch(context)
    if (!incognito) {
      ampCache.get(url)?.let { return@withContext it }
    }
    stripAmpPattern(url)?.let { patternResult ->
      if (patternResult != url) {
        if (!incognito) ampCache.put(url, patternResult)
        return@withContext patternResult
      }
    }
    try {
      val conn = openSafe(url, "GET") ?: return@withContext null
      val html = conn.inputStream.bufferedReader().use { reader ->
        // read() returns whatever arrived in one packet; keep reading
        // until the head (and its canonical link) is in the buffer.
        val buf = CharArray(24576)
        var total = 0
        while (total < buf.size) {
          val n = reader.read(buf, total, buf.size - total)
          if (n <= 0) break
          total += n
          if (String(buf, 0, total).contains("</head>", ignoreCase = true)) break
        }
        String(buf, 0, total)
      }
      conn.disconnect()
      val canonical = Regex(
        """<link[^>]*rel=["']canonical["'][^>]*href=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
      ).find(html)?.groupValues?.get(1)
        ?: Regex(
          """<link[^>]*href=["']([^"']+)["'][^>]*rel=["']canonical["']""",
          RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.get(1)
      if (!canonical.isNullOrBlank() &&
        (canonical.startsWith("http://") || canonical.startsWith("https://")) &&
        canonical != url
      ) {
        if (!incognito) ampCache.put(url, canonical)
        return@withContext canonical
      }
    } catch (_: Exception) {
    }
    null
  }

  suspend fun checkDownloadable(url: String): Boolean = withContext(Dispatchers.IO) {
    if (isLikelyDownloadUrl(url)) return@withContext true
    try {
      val conn = openSafe(url, "HEAD") ?: return@withContext false
      val code = conn.responseCode
      val disp = conn.getHeaderField("Content-Disposition")?.lowercase().orEmpty()
      val type = conn.contentType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
      conn.disconnect()
      if (code !in 200..299) return@withContext false
      // Images, video, audio, text and API responses open fine in a
      // browser; only an attachment or a binary/archive type is a download.
      disp.contains("attachment") ||
        (type.startsWith("application/") && type !in BROWSER_APP_TYPES &&
          !type.endsWith("+xml") && !type.endsWith("+json"))
    } catch (_: Exception) {
      false
    }
  }

  private val BROWSER_APP_TYPES = setOf(
    "application/xhtml", "application/json", "application/xml",
    "application/javascript", "application/x-javascript", "application/ecmascript"
  )

  /**
   * Opens [url] following up to 5 redirects by hand, re-checking every hop
   * with [isSafePublicHost]. HttpURLConnection's own redirect following
   * would skip that check and could be sent to a LAN address.
   */
  private fun openSafe(url: String, method: String): HttpURLConnection? {
    var current = url
    for (hop in 0 until 5) {
      val parsed = URL(current)
      if (parsed.protocol != "http" && parsed.protocol != "https") return null
      if (!isSafePublicHost(parsed.host)) return null
      val conn = (parsed.openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        requestMethod = method
        connectTimeout = 2500
        readTimeout = 2500
        setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
      }
      val code = conn.responseCode
      if (code in 300..399) {
        val location = conn.getHeaderField("Location")
        conn.disconnect()
        if (location.isNullOrBlank()) return null
        current = URL(parsed, location).toString()
        continue
      }
      return conn
    }
    return null
  }
}
