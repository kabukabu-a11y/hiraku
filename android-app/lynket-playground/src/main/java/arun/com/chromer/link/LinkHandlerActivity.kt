/*
 *
 *  Lynket
 *
 *  Copyright (C) 2023 Arunkumar
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package arun.com.chromer.link

import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import arun.com.chromer.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import arun.com.chromer.browser.BrowserActivity
import arun.com.chromer.customtab.ChooserItem
import arun.com.chromer.customtab.LinkDispatcher
import arun.com.chromer.customtab.LinkPipeline
import arun.com.chromer.customtab.LinkPreferences
import arun.com.chromer.customtab.OpenMethod
import arun.com.chromer.customtab.UrlSafety
import arun.com.chromer.customtab.displayLabel
import arun.com.chromer.customtab.iconPackage
import arun.com.chromer.history.HistoryStore
import arun.com.chromer.theme.LynketTheme
import arun.com.chromer.ui.HirakuToggle
import arun.com.chromer.ui.appLabel
import arun.com.chromer.ui.GlassContent
import arun.com.chromer.ui.GlassContentSecondary
import arun.com.chromer.ui.glassBackground
import arun.com.chromer.ui.IosMotion
import arun.com.chromer.ui.rememberAppIcon
import com.qmdeve.liquidglass.widget.LiquidGlassView
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Entry point for links from other apps (the default-browser target).
 * Resolves the open method from the per-app rule / default, dispatches,
 * and finishes, so Back from wherever the link opened returns to the
 * app the user came from. When the method is ASK, shows the chooser
 * sheet with a page preview instead.
 *
 * v2.1.0: an on-device URL safety check can warn before opening, and
 * secret mode (global or per source app) suppresses history records.
 */
class LinkHandlerActivity : ComponentActivity() {

  // v2.3.10 (item 101): real liquid glass for the chooser's
  // finger-follow pill (layered setup in proceed()).
  private var chooserGlassView: LiquidGlassView? = null
  private var chooserRoot: FrameLayout? = null
  private var chooserPreDraw: ViewTreeObserver.OnPreDrawListener? = null
  private var chooserGlassRect: android.graphics.Rect? = null
  private var chooserGlassActive = false
  // v2.3.15 (item 111): the glass pill's size is locked for
  // the length of a drag; only its translation moves.
  private var chooserGlassLockW = -1
  private var chooserGlassLockH = -1

  /**
   * Positions the chooser's glass pill from the placeholder's
   * last reported window rect; called on every pre-draw.
   */
  private fun syncChooserGlass() {
    val glass = chooserGlassView ?: return
    val root = chooserRoot ?: return
    val rect = chooserGlassRect
    if (!chooserGlassActive || rect == null) {
      if (glass.visibility != View.GONE) glass.visibility = View.GONE
      chooserGlassLockW = -1
      chooserGlassLockH = -1
      return
    }
    // v2.3.15 (item 111): on-device the pill wobbled and
    // smeared. Two causes: the placeholder's size changes
    // every frame while its two spring edges travel, and
    // resizing a LiquidGlassView makes it re-layout and
    // re-record constantly. The glass now locks its size
    // when a drag starts (rows are uniform, so the resting
    // size is the right size) and from then on only its
    // translation follows the placeholder's center — no
    // relayout, no re-record churn.
    if (chooserGlassLockW < 0) {
      chooserGlassLockW = rect.width()
      chooserGlassLockH = rect.height()
      val lp = glass.layoutParams as FrameLayout.LayoutParams
      if (lp.width != chooserGlassLockW || lp.height != chooserGlassLockH) {
        lp.width = chooserGlassLockW
        lp.height = chooserGlassLockH
        glass.layoutParams = lp
      }
    }
    val rootLoc = IntArray(2)
    root.getLocationInWindow(rootLoc)
    glass.translationX = (rect.left - rootLoc[0]).toFloat()
    glass.translationY =
      (rect.centerY() - chooserGlassLockH / 2 - rootLoc[1]).toFloat()
    if (glass.visibility != View.VISIBLE) glass.visibility = View.VISIBLE
  }

  override fun onDestroy() {
    val root = chooserRoot
    val listener = chooserPreDraw
    if (root != null && listener != null) {
      root.viewTreeObserver.removeOnPreDrawListener(listener)
    }
    chooserPreDraw = null
    super.onDestroy()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val url = extractUrl(intent)
    if (url.isNullOrBlank()) {
      finish()
      return
    }
    val normalized = BrowserActivity.normalizeUrl(url)
    if (normalized.isEmpty()) {
      finish()
      return
    }
    val pipelineResult = LinkPipeline.processOffline(this, normalized)
    val processedUrl = pipelineResult.finalUrl

    val forced = OpenMethod.fromName(intent.getStringExtra(EXTRA_METHOD))
    val referrer = referrerPackage()
    val secret = intent.getBooleanExtra(EXTRA_SECRET, false) ||
      LinkPreferences.isIncognitoKillSwitch(this) ||
      LinkPreferences.isSecretForUrl(this, referrer, normalized) ||
      LinkPreferences.isSecretForUrl(this, referrer, processedUrl)

    // Safety check: only for links arriving from other apps, not for
    // Hiraku's own internal dispatches.
    if (forced == null &&
      (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND) &&
      LinkPreferences.isSecurityCheckEnabled(this)
    ) {
      val warnings = UrlSafety.warnings(processedUrl)
      if (warnings.isNotEmpty()) {
        setContent {
          LynketTheme {
            SafetyScreen(
              url = processedUrl,
              warnings = warnings,
              onProceed = { proceed(normalized, processedUrl, forced, referrer, secret) },
              onCancel = { finish() }
            )
          }
        }
        return
      }
    }

    proceed(normalized, processedUrl, forced, referrer, secret)
  }

  /** Drops trailing sentence punctuation and an unbalanced closing paren. */
  private fun trimSharedUrl(raw: String): String {
    var u = raw
    while (u.isNotEmpty()) {
      val c = u.last()
      if (c in ".,;:!?'\"") { u = u.dropLast(1); continue }
      if (c == ')' && u.count { it == ')' } > u.count { it == '(' }) { u = u.dropLast(1); continue }
      break
    }
    return u
  }

  /**
   * [normalized] is the link as it arrived; [processed] is after the offline
   * pipeline. Rules and the chooser use the original (the chooser runs the
   * pipeline itself so its badges and "ignore LibRedirect" work); a direct
   * dispatch opens the processed link.
   */
  private fun proceed(
    normalized: String,
    processed: String,
    forced: OpenMethod?,
    referrer: String?,
    secret: Boolean
  ) {
    val method = forced ?: LinkPreferences.resolveMethodForUrl(this, referrer, normalized)

    if (method == OpenMethod.ASK && forced == null) {
      val referrerLabel = referrer?.let { appLabel(it) }
      if (Build.VERSION.SDK_INT >= 33 &&
        LinkPreferences.isGlassEnabled(this)
      ) {
        // Item 101 layered setup: a real LiquidGlassView sits
        // over the ComposeView and renders the follow pill's
        // refraction (the library samples the ComposeView
        // below it). The composition keeps a transparent
        // placeholder pill that reports its window rect, and
        // the glass is non-clickable so the rows underneath
        // keep receiving the drag.
        val root = FrameLayout(this)
        val composeView = ComposeView(this)
        val glass = LiquidGlassView(this).apply {
          layoutParams = FrameLayout.LayoutParams(0, 0)
          visibility = View.GONE
          isClickable = false
          isFocusable = false
          setCornerRadius(16 * resources.displayMetrics.density)
          setTintColorRed(1f)
          setTintColorGreen(1f)
          setTintColorBlue(1f)
          setTintAlpha(0.13f)
          // v2.3.15 (item 111): this pill exists only while
          // the finger is dragging, and any refraction or
          // dispersion samples the rows mid-motion — the
          // icon smears into a rainbow streak no matter how
          // the values are tuned (v2.3.13 item 106 tried).
          // While tracking, the pill is a plain frosted
          // capsule: blur + tint only, nothing to smear.
          setBlurRadius(8f)
          setRefractionHeight(0f)
          setRefractionOffset(0f)
          setDispersion(0f)
        }
        root.addView(composeView)
        root.addView(glass)
        chooserGlassView = glass
        chooserRoot = root
        setContentView(root)
        composeView.setContent {
          LynketTheme {
            ChooserScreen(
              url = normalized,
              referrerPackage = referrer,
              referrerLabel = referrerLabel,
              secret = secret
            )
          }
        }
        root.post { glass.bind(composeView) }
        val listener = ViewTreeObserver.OnPreDrawListener {
          syncChooserGlass()
          true
        }
        chooserPreDraw = listener
        root.viewTreeObserver.addOnPreDrawListener(listener)
      } else {
        setContent {
          LynketTheme {
            ChooserScreen(
              url = normalized,
              referrerPackage = referrer,
              referrerLabel = referrerLabel,
              secret = secret
            )
          }
        }
      }
      return
    }

    if (method != OpenMethod.CANCEL && !secret) {
      HistoryStore.record(this, processed, processed)
    }
    LinkDispatcher.open(this, processed, method, secret)
    finish()
  }

  private fun extractUrl(intent: Intent?): String? {
    if (intent == null) return null
    val extra = intent.getStringExtra(EXTRA_URL)
    if (!extra.isNullOrBlank()) return extra
    if (intent.action == Intent.ACTION_SEND) {
      val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
      if (!shared.isNullOrBlank()) {
        val match = Regex("https?://[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+").find(shared)
        if (match != null) return trimSharedUrl(match.value)
      }
    }
    return intent.dataString
  }

  private fun referrerPackage(): String? {
    return try {
      val ref = referrer
      if (ref != null && ref.scheme == "android-app") ref.host else null
    } catch (_: Exception) {
      null
    }
  }

  private fun appLabel(packageName: String): String? {
    return try {
      packageManager
        .getApplicationLabel(packageManager.getApplicationInfo(packageName, 0))
        .toString()
    } catch (_: Exception) {
      null
    }
  }

  @Composable
  private fun SafetyScreen(
    url: String,
    warnings: List<Int>,
    onProceed: () -> Unit,
    onCancel: () -> Unit
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0x99000000))
        .clickable { onCancel() },
      contentAlignment = Alignment.BottomCenter
    ) {
      val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp)
          .widthIn(max = 600.dp)
          .glassBackground(sheetShape)
          .clickable(enabled = false) { }
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
          Text(
            text = stringResource(R.string.safety_title),
            style = MaterialTheme.typography.titleMedium,
            color = GlassContent
          )
          for (warning in warnings) {
            Text(
              text = "• " + stringResource(warning),
              style = MaterialTheme.typography.bodyMedium,
              color = GlassContent
            )
          }
          Text(
            text = url,
            style = MaterialTheme.typography.bodySmall,
            color = GlassContentSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            OutlinedButton(
              onClick = onCancel,
              modifier = Modifier.weight(1f)
            ) {
              Text(stringResource(R.string.method_cancel))
            }
            Button(
              onClick = onProceed,
              modifier = Modifier.weight(1f)
            ) {
              Text(stringResource(R.string.safety_open_anyway))
            }
          }
      }
    }
  }

  @Composable
  private fun ChooserScreen(
    url: String,
    referrerPackage: String?,
    referrerLabel: String?,
    secret: Boolean
  ) {
    val context = LocalContext.current
    val activity = this@LinkHandlerActivity
    val previewEnabled = remember { LinkPreferences.isPreviewEnabled(context) }
    val animLevel = remember { LinkPreferences.getAnimLevel(context) }
    val glassOn = remember { LinkPreferences.isGlassEnabled(context) }
    val incognitoKill = remember { LinkPreferences.isIncognitoKillSwitch(context) }
    val gridMode = remember { LinkPreferences.isChooserGridMode(context) }
    val showPackages = remember { LinkPreferences.isShowPackageNames(context) }
    val pipelineInitial = remember(url) { LinkPipeline.processOffline(context, url) }
    var activeUrl by remember(url) { mutableStateOf(pipelineInitial.finalUrl) }
    var isRedirected by remember { mutableStateOf(false) }
    var isAmped by remember { mutableStateOf(pipelineInitial.ampResolved) }
    var isDownloadable by remember { mutableStateOf(pipelineInitial.isDownloadable) }
    var libRedirectIgnored by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf<String?>(null) }
    var favicon by remember { mutableStateOf<Bitmap?>(null) }
    var fixForApp by remember { mutableStateOf(false) }
    var fixForSite by remember { mutableStateOf(false) }
    var secretOn by remember { mutableStateOf(secret) }
    var sheetShown by remember {
      mutableStateOf(animLevel == LinkPreferences.ANIM_OFF)
    }

    val host = remember(url) {
      try {
        Uri.parse(url).host
      } catch (_: Exception) {
        null
      }
    }
    val safetyWarnings = remember(activeUrl) {
      if (LinkPreferences.isSecurityCheckEnabled(context)) {
        UrlSafety.warnings(activeUrl)
      } else {
        emptyList()
      }
    }
    val securityCheckOn = remember { LinkPreferences.isSecurityCheckEnabled(context) }

    // v2.3.0: one unified list — open methods and share-target apps
    // in the user's own order, Cancel pinned to the bottom.
    val items = remember { LinkPreferences.getChooserDisplayItems(context) }

    LaunchedEffect(url) {
      sheetShown = true
      if (!incognitoKill && LinkPreferences.isFollowRedirectsEnabled(context) && LinkPipeline.isShortenerHost(activeUrl)) {
        val expanded = LinkPipeline.followRedirects(context, activeUrl)
        if (expanded != activeUrl) {
          activeUrl = expanded
          isRedirected = true
        }
      }
      if (!incognitoKill && LinkPreferences.isAmp2HtmlEnabled(context) && LinkPipeline.isAmpCandidate(activeUrl)) {
        val canonical = LinkPipeline.resolveAmpCanonical(context, activeUrl)
        if (canonical != null && canonical != activeUrl) {
          activeUrl = canonical
          isAmped = true
        }
      }
      if (!incognitoKill && previewEnabled) {
        isDownloadable = LinkPipeline.checkDownloadable(activeUrl)
      }
      if (previewEnabled && !incognitoKill) {
        val activeHost = try { Uri.parse(activeUrl).host } catch (_: Exception) { host }
        if (!activeHost.isNullOrBlank()) {
          favicon = loadFavicon(activeHost)
        }
        pageTitle = fetchPageTitle(activeUrl)
      }
    }

    // Real backdrop blur behind the sheet window (API 31+).
    DisposableEffect(Unit) {
      if (Build.VERSION.SDK_INT >= 31 && glassOn) {
        try {
          window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
          window.attributes = window.attributes.apply { blurBehindRadius = 64 }
        } catch (_: Exception) {
        }
      }
      onDispose {
        try {
          window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
          window.attributes = window.attributes.apply { blurBehindRadius = 0 }
        } catch (_: Exception) {
        }
      }
    }

    fun choose(item: ChooserItem) {
      when (item) {
        is ChooserItem.MethodItem -> {
          val method = item.method
          if (method != OpenMethod.CANCEL && method != OpenMethod.ASK) {
            if (fixForApp && referrerPackage != null) {
              LinkPreferences.setAppRule(context, referrerPackage, method)
            }
            if (fixForSite && !host.isNullOrBlank()) {
              LinkPreferences.setSiteRule(context, host, method)
            }
          }
          if (method != OpenMethod.CANCEL && !secretOn) {
            HistoryStore.record(context, activeUrl, pageTitle ?: activeUrl)
          }
          LinkDispatcher.open(activity, activeUrl, method, secretOn)
          finish()
        }
        is ChooserItem.ShareItem -> {
          if (!secretOn) {
            HistoryStore.record(context, activeUrl, pageTitle ?: activeUrl)
          }
          val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, activeUrl)
            setPackage(item.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
          try {
            context.startActivity(send)
          } catch (_: Exception) {
            LinkDispatcher.shareSystem(context, activeUrl)
          }
          finish()
        }
      }
    }

    // Continuous expand / collapse: the handle drag moves the
    // fraction directly, and releasing springs to the nearer end.
    val scope = rememberCoroutineScope()
    // The sheet starts fully expanded (preview URL/title visible);
    // it no longer slides in from a small strip at the bottom.
    val expandAnim = remember { Animatable(1f) }
    // Backdrop blur is off only while the sheet is being swiped
    // down (closing); normal display keeps the blur.
    var sheetSwipeDown by remember { mutableStateOf(false) }
    LaunchedEffect(sheetSwipeDown, glassOn) {
      if (Build.VERSION.SDK_INT >= 31 && glassOn) {
        try {
          if (sheetSwipeDown) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 0 }
          } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 64 }
          }
        } catch (_: Exception) {
        }
      }
    }
    var expandTarget by remember { mutableStateOf(1f) }
    var fullExtraPx by remember { mutableStateOf(1) }
    fun settleExpand(target: Float) {
      expandTarget = target
      scope.launch {
        if (animLevel == LinkPreferences.ANIM_OFF) {
          expandAnim.snapTo(target)
        } else {
          // Glasmio's sheet spring (1, 300) (v2.3.2 item 78c).
          expandAnim.animateTo(target, IosMotion.SHEET)
        }
      }
    }

    val rowHeight = 54.dp
    val density = LocalDensity.current
    val rowHeightPx = with(density) { rowHeight.toPx() }
    var hoverIndex by remember { mutableStateOf<Int?>(null) }
    // Item 101: with the layered glass in place, the pill
    // below is a transparent placeholder that only reports
    // its rect; the LiquidGlassView renders it.
    val externalPill = remember { chooserGlassView != null }
    SideEffect { chooserGlassActive = hoverIndex != null }
    // The follow pill has two edges (v2.3.1 item 68): a fast edge
    // and a slower edge, so it stretches a little while travelling
    // and settles back to exactly one row — an in-between liquid
    // feel, softer than the rigid v2.3.0 pill but never as extreme
    // as a gooey blob. The stretch is capped at 0.4 rows.
    // v2.3.2 (item 78c): the two edges run on the response-based
    // stiffnesses of Glasmio's LiquidMenuMorphMotion springs —
    // fast edge = BlurOut (damping 0.8, response 0.45), slow edge
    // = EjectLensOff (damping 1, response 0.6).
    val pillFast = remember { Animatable(0f) }
    val pillSlow = remember { Animatable(0f) }
    LaunchedEffect(hoverIndex) {
      val target = hoverIndex
      if (target != null) {
        if (animLevel == LinkPreferences.ANIM_OFF) {
          pillFast.snapTo(target.toFloat())
          pillSlow.snapTo(target.toFloat())
        } else {
          launch {
            pillFast.animateTo(
              target.toFloat(),
              spring(
                dampingRatio = 0.8f,
                stiffness = IosMotion.stiffnessForResponse(0.45f)
              )
            )
          }
          launch {
            pillSlow.animateTo(
              target.toFloat(),
              spring(
                dampingRatio = 1f,
                stiffness = IosMotion.stiffnessForResponse(0.6f)
              )
            )
          }
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0x66000000))
        .clickable { finish() },
      contentAlignment = Alignment.BottomCenter
    ) {
      AnimatedVisibility(
        visible = sheetShown,
        enter = when (animLevel) {
          LinkPreferences.ANIM_OFF -> EnterTransition.None
          LinkPreferences.ANIM_WEAK -> fadeIn(tween(150))
          // No slide-in: the sheet appears at its full height
          // (URL/title visible) right away instead of rising
          // from a small strip at the bottom edge.
          else -> fadeIn(tween(200))
        },
        // The sheet previously vanished instantly on dismiss;
        // give it the same sourced spring on the way out
        // (v2.3.2 item 78c).
        exit = when (animLevel) {
          LinkPreferences.ANIM_OFF -> ExitTransition.None
          LinkPreferences.ANIM_WEAK -> fadeOut(tween(120))
          else -> slideOutVertically(
            animationSpec = IosMotion.SHEET_OFFSET,
            targetOffsetY = { it }
          ) + fadeOut(tween(160))
        },
        modifier = Modifier
          .padding(horizontal = 10.dp)
          .widthIn(max = 600.dp)
      ) {
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(
              min = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
            )
            .glassBackground(sheetShape)
            .clickable(enabled = false) { }
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
        ) {
          // Drag handle at the very top: drag follows the finger,
          // release springs open or shut.
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(30.dp)
              .pointerInput(Unit) {
                detectVerticalDragGestures(
                  onDragStart = { },
                  onVerticalDrag = { _, dragAmount ->
                    if (dragAmount > 0f) sheetSwipeDown = true
                    val delta = -dragAmount / fullExtraPx.coerceAtLeast(1)
                    val next = (expandAnim.value + delta).coerceIn(0f, 1f)
                    scope.launch { expandAnim.snapTo(next) }
                  },
                  onDragEnd = {
                    sheetSwipeDown = false
                    settleExpand(if (expandAnim.value > 0.5f) 1f else 0f)
                  },
                  onDragCancel = {
                    sheetSwipeDown = false
                    settleExpand(expandTarget)
                  }
                )
              }
              .clickable { settleExpand(if (expandTarget == 1f) 0f else 1f) },
            contentAlignment = Alignment.Center
          ) {
            Box(
              modifier = Modifier
                .width(96.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(50))
                .background(GlassContentSecondary.copy(alpha = 0.55f))
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = stringResource(R.string.chooser_title),
              style = MaterialTheme.typography.titleMedium,
              color = GlassContent,
              modifier = Modifier.weight(1f)
            )
            Text(
              text = stringResource(R.string.secret_mode),
              style = MaterialTheme.typography.bodyMedium,
              color = GlassContent
            )
            Spacer(modifier = Modifier.width(8.dp))
            HirakuToggle(
              checked = secretOn,
              onCheckedChange = { secretOn = it }
            )
          }
          ExpandableSection(
            fraction = expandAnim.value,
            onFullHeight = { fullExtraPx = it }
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Spacer(modifier = Modifier.height(10.dp))
              // Link preview card: glass like the rest of the
              // sheet (v2.3.3 item 83). It used to be the one
              // solid area — a flat Material surface that stayed
              // pitch black in dark mode while everything around
              // it was glass, with its title inheriting a dark
              // theme color that was unreadable on it. The text
              // below now names the glass content colors
              // explicitly; the security line keeps its
              // primary/error colors.
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .glassBackground(RoundedCornerShape(16.dp))
                  .padding(12.dp)
              ) {
                Column {
                  if (previewEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      if (favicon != null) {
                        Image(
                          bitmap = favicon!!.asImageBitmap(),
                          contentDescription = null,
                          modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = pageTitle?.takeIf { it.isNotBlank() } ?: activeUrl,
                          style = MaterialTheme.typography.bodyLarge,
                          color = GlassContent,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis
                        )
                        Text(
                          text = activeUrl,
                          style = MaterialTheme.typography.bodySmall,
                          color = GlassContentSecondary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                    }
                  } else {
                    Text(
                      text = activeUrl,
                      style = MaterialTheme.typography.bodySmall,
                      color = GlassContentSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  // v2.4.0 LinkSheet pipeline badges & quick action bar
                  if (pipelineInitial.cleanedCount > 0 || pipelineInitial.fastForwarded || (pipelineInitial.libRedirectService != null && !libRedirectIgnored) || isRedirected || isAmped) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      if (pipelineInitial.cleanedCount > 0) {
                        Text(stringResource(R.string.badge_clearurls, pipelineInitial.cleanedCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                      }
                      if (pipelineInitial.fastForwarded) {
                        Text(stringResource(R.string.badge_fastforward), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                      }
                      if (pipelineInitial.libRedirectService != null && !libRedirectIgnored) {
                        Text(stringResource(R.string.badge_libredirect), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                      }
                      if (isRedirected) {
                        Text(stringResource(R.string.badge_redirected), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                      }
                      if (isAmped) {
                        Text(stringResource(R.string.badge_amp2html), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                      }
                    }
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Text(
                      text = stringResource(R.string.action_copy_url),
                      style = MaterialTheme.typography.labelMedium,
                      color = GlassContent,
                      modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                          val cm = context.getSystemService(ClipboardManager::class.java)
                          cm?.setPrimaryClip(ClipData.newPlainText("url", activeUrl))
                          if (!LinkPreferences.isDisableToasts(context)) {
                            Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                          }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                    if (isDownloadable) {
                      Text(
                        text = stringResource(R.string.action_download),
                        style = MaterialTheme.typography.labelMedium,
                        color = GlassContent,
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .background(Color.White.copy(alpha = 0.14f))
                          .clickable {
                            LinkDispatcher.handleDownload(context, activeUrl, null, null, null)
                            finish()
                          }
                          .padding(horizontal = 10.dp, vertical = 6.dp)
                      )
                    }
                    if (pipelineInitial.urlBeforeLibRedirect != null && !libRedirectIgnored) {
                      Text(
                        text = stringResource(R.string.action_ignore_libredirect),
                        style = MaterialTheme.typography.labelMedium,
                        color = GlassContent,
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .background(Color.White.copy(alpha = 0.14f))
                          .clickable {
                            activeUrl = pipelineInitial.urlBeforeLibRedirect
                            libRedirectIgnored = true
                          }
                          .padding(horizontal = 10.dp, vertical = 6.dp)
                      )
                    }
                    if (!isRedirected && LinkPipeline.isShortenerHost(activeUrl)) {
                      Text(
                        text = stringResource(R.string.action_follow_redirect),
                        style = MaterialTheme.typography.labelMedium,
                        color = GlassContent,
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .background(Color.White.copy(alpha = 0.14f))
                          .clickable {
                            scope.launch {
                              val expanded = LinkPipeline.followRedirects(context, activeUrl)
                              if (expanded != activeUrl) {
                                activeUrl = expanded
                                isRedirected = true
                              }
                            }
                          }
                          .padding(horizontal = 10.dp, vertical = 6.dp)
                      )
                    }
                    if (!isAmped && LinkPipeline.isAmpCandidate(activeUrl)) {
                      Text(
                        text = stringResource(R.string.action_amp2html),
                        style = MaterialTheme.typography.labelMedium,
                        color = GlassContent,
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .background(Color.White.copy(alpha = 0.14f))
                          .clickable {
                            scope.launch {
                              val canonical = LinkPipeline.resolveAmpCanonical(context, activeUrl)
                              if (canonical != null && canonical != activeUrl) {
                                activeUrl = canonical
                                isAmped = true
                              }
                            }
                          }
                          .padding(horizontal = 10.dp, vertical = 6.dp)
                      )
                    }
                  }
                  if (securityCheckOn) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (safetyWarnings.isEmpty()) {
                      Text(
                        text = "✓ " + stringResource(R.string.safety_ok),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                      )
                    } else {
                      Text(
                        text = "⚠ " + stringResource(R.string.safety_warn_short),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                      )
                      for (warning in safetyWarnings) {
                        Text(
                          text = "• " + stringResource(warning),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.error
                        )
                      }
                    }
                  }
                }
              }
              if (referrerPackage != null) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { fixForApp = !fixForApp }
                ) {
                  Checkbox(
                    checked = fixForApp,
                    onCheckedChange = { fixForApp = it },
                    colors = CheckboxDefaults.colors(
                      uncheckedColor = GlassContentSecondary
                    )
                  )
                  Text(
                    text = stringResource(
                      R.string.chooser_fix_for_app,
                      referrerLabel ?: referrerPackage
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassContent
                  )
                }
              }
              if (!host.isNullOrBlank()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { fixForSite = !fixForSite }
                ) {
                  Checkbox(
                    checked = fixForSite,
                    onCheckedChange = { fixForSite = it },
                    colors = CheckboxDefaults.colors(
                      uncheckedColor = GlassContentSecondary
                    )
                  )
                  Text(
                    text = stringResource(R.string.chooser_fix_for_site) + "（$host）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassContent
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              // Rows with a finger-following pill highlight: drag
              // over the list, release to open with that item.
              Box(modifier = Modifier.fillMaxWidth()) {
                if (hoverIndex != null) {
                  // Strong glass pill (item 68c): always rendered
                  // at the strongest glass level, whatever the
                  // global strength setting says.
                  val pillTop = minOf(pillFast.value, pillSlow.value)
                  val pillSpan = minOf(
                    kotlin.math.abs(pillFast.value - pillSlow.value),
                    0.4f
                  )
                  Box(
                    modifier = Modifier
                      .offset(y = rowHeight * pillTop)
                      .fillMaxWidth()
                      .height(rowHeight * (1f + pillSpan))
                      .padding(horizontal = 4.dp, vertical = 3.dp)
                      .onGloballyPositioned { coords ->
                        if (externalPill) {
                          val pos = coords.positionInWindow()
                          chooserGlassRect = android.graphics.Rect(
                            pos.x.toInt(),
                            pos.y.toInt(),
                            pos.x.toInt() + coords.size.width,
                            pos.y.toInt() + coords.size.height
                          )
                        }
                      }
                      .then(
                        if (externalPill) {
                          Modifier
                        } else {
                          Modifier.glassBackground(
                            shape = RoundedCornerShape(16.dp),
                            tint = Color.White.copy(alpha = 0.13f),
                            strength = LinkPreferences.GLASS_STRONG
                          )
                        }
                      )
                  )
                }
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    // No verticalScroll here: this list sits inside
                    // ExpandableSection, which measures with an
                    // infinite max height, and a scrollable child
                    // throws on that - the chooser crashed before it
                    // could appear (v2.4.0).
                    .pointerInput(items.size, gridMode) {
                      // Drag-to-pick maps one row per item; in grid
                      // mode a row holds two, so only taps are used.
                      if (gridMode) return@pointerInput
                      var startY = 0f
                      var totalDrag = 0f
                      detectVerticalDragGestures(
                        onDragStart = { offset ->
                          startY = offset.y
                          totalDrag = 0f
                          hoverIndex = (offset.y / rowHeightPx).toInt()
                            .coerceIn(0, items.lastIndex)
                        },
                        onVerticalDrag = { _, dragAmount ->
                          totalDrag += dragAmount
                          hoverIndex = ((startY + totalDrag) / rowHeightPx).toInt()
                            .coerceIn(0, items.lastIndex)
                        },
                        onDragEnd = {
                          val index = hoverIndex
                          hoverIndex = null
                          if (index != null && index in items.indices) {
                            choose(items[index])
                          }
                        },
                        onDragCancel = { hoverIndex = null }
                      )
                    }
                ) {
                  if (gridMode) {
                    items.chunked(2).forEach { pair ->
                      Row(modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { item ->
                          Box(modifier = Modifier.weight(1f)) {
                            ChooserRow(item = item, showPackage = showPackages, onClick = { choose(item) })
                          }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                      }
                    }
                  } else {
                    items.forEach { item ->
                      ChooserRow(item = item, showPackage = showPackages, onClick = { choose(item) })
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  @Composable
  private fun ChooserRow(item: ChooserItem, showPackage: Boolean = false, onClick: () -> Unit) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animLevel = remember { LinkPreferences.getAnimLevel(context) }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(54.dp)
        .scale(if (pressed && animLevel != LinkPreferences.ANIM_OFF) 0.97f else 1f)
        .clickable(
          interactionSource = interaction,
          indication = null,
          onClick = onClick
        )
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      when (item) {
        is ChooserItem.MethodItem -> {
          val method = item.method
          val icon = rememberAppIcon(method.iconPackage(context))
          if (icon != null) {
            Image(
              bitmap = icon,
              contentDescription = null,
              modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
            )
          } else {
            MethodGlyph(method)
          }
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = method.displayLabel(context),
              style = MaterialTheme.typography.bodyLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              color = if (method == OpenMethod.CANCEL) {
                Color(0xFFFF453A)
              } else {
                GlassContent
              }
            )
            val pkg = method.iconPackage(context)
            if (showPackage && !pkg.isNullOrBlank()) {
              Text(text = pkg, style = MaterialTheme.typography.labelSmall, color = GlassContentSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
        is ChooserItem.ShareItem -> {
          val icon = rememberAppIcon(item.packageName)
          if (icon != null) {
            Image(
              bitmap = icon,
              contentDescription = null,
              modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
            )
          } else {
            MethodGlyph(OpenMethod.SHARE)
          }
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = appLabel(context, item.packageName),
              style = MaterialTheme.typography.bodyLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              color = GlassContent
            )
            if (showPackage) {
              Text(text = item.packageName, style = MaterialTheme.typography.labelSmall, color = GlassContentSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }

  /**
   * A section whose visible height is [fraction] of its full
   * height, for the chooser's continuous expand / collapse.
   */
  @Composable
  private fun ExpandableSection(
    fraction: Float,
    onFullHeight: (Int) -> Unit,
    content: @Composable () -> Unit
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .layout { measurable, constraints ->
          val placeable = measurable.measure(
            constraints.copy(maxHeight = Constraints.Infinity)
          )
          onFullHeight(placeable.height)
          val visible = (placeable.height * fraction)
            .roundToInt()
            .coerceAtLeast(0)
          layout(placeable.width, visible) {
            placeable.placeRelative(0, 0)
          }
        }
        .clipToBounds()
    ) {
      content()
    }
  }

  /** Simple one-color glyphs for the function-style methods. */
  @Composable
  private fun MethodGlyph(method: OpenMethod) {
    // Fixed light palette: the glyphs sit on the glass sheet, so
    // their colors must not follow the theme (item 64).
    val tint = GlassContentSecondary
    Box(
      modifier = Modifier
        .size(30.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Color.White.copy(alpha = 0.12f)),
      contentAlignment = Alignment.Center
    ) {
      when (method) {
        OpenMethod.STAY_OVERLAY -> Canvas(modifier = Modifier.size(18.dp)) {
          val stroke = 2.dp.toPx()
          val r = 4.dp.toPx()
          drawRoundRect(
            color = tint,
            topLeft = androidx.compose.ui.geometry.Offset(1.dp.toPx(), 5.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(12.dp.toPx(), 12.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = Stroke(width = stroke)
          )
          drawRoundRect(
            color = tint,
            topLeft = androidx.compose.ui.geometry.Offset(5.dp.toPx(), 1.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(12.dp.toPx(), 12.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = Stroke(width = stroke)
          )
        }
        OpenMethod.BUBBLE -> Canvas(modifier = Modifier.size(18.dp)) {
          drawCircle(
            color = tint,
            radius = 7.dp.toPx(),
            style = Stroke(width = 2.dp.toPx())
          )
        }
        OpenMethod.SHARE -> Icon(
          imageVector = Icons.Filled.Share,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(18.dp)
        )
        OpenMethod.CANCEL -> Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = null,
          tint = Color(0xFFFF453A),
          modifier = Modifier.size(18.dp)
        )
        else -> Text(
          text = "•",
          color = tint,
          style = MaterialTheme.typography.bodyLarge
        )
      }
    }
  }

  companion object {
    const val EXTRA_URL = "arun.com.chromer.link.EXTRA_URL"
    const val EXTRA_METHOD = "arun.com.chromer.link.EXTRA_METHOD"
    const val EXTRA_SECRET = "arun.com.chromer.link.EXTRA_SECRET"

    fun createDispatchIntent(
      context: Context,
      url: String,
      method: OpenMethod,
      secret: Boolean = false
    ): Intent {
      return Intent(context, LinkHandlerActivity::class.java).apply {
        putExtra(EXTRA_URL, url)
        putExtra(EXTRA_METHOD, method.name)
        putExtra(EXTRA_SECRET, secret)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }

    /** Opens [url] using the resolved default / per-app method. */
    fun createOpenIntent(context: Context, url: String): Intent {
      return Intent(context, LinkHandlerActivity::class.java).apply {
        putExtra(EXTRA_URL, url)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
  }
}

private suspend fun loadFavicon(host: String): Bitmap? =
  withContext(Dispatchers.IO) {
    try {
      val connection = URL(
        "https://www.google.com/s2/favicons?domain=$host&sz=128"
      ).openConnection() as HttpURLConnection
      connection.connectTimeout = 2500
      connection.readTimeout = 2500
      connection.inputStream.use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) {
      null
    }
  }

private suspend fun fetchPageTitle(url: String): String? =
  withContext(Dispatchers.IO) {
    try {
      val connection = URL(url).openConnection() as HttpURLConnection
      connection.connectTimeout = 2500
      connection.readTimeout = 2500
      connection.instanceFollowRedirects = true
      connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
      val text = connection.inputStream.bufferedReader().use { reader ->
        val buffer = CharArray(16384)
        val read = reader.read(buffer)
        if (read > 0) String(buffer, 0, read) else ""
      }
      connection.disconnect()
      val match = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
        .find(text)
      match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
      null
    }
  }
