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

package arun.com.chromer.customtab

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import android.widget.Toast
import arun.com.chromer.R
import arun.com.chromer.browser.BrowserActivity
import arun.com.chromer.bubbles.BubbleService
import arun.com.chromer.overlay.OverlayService

/**
 * Executes an [OpenMethod] for a URL. Browser-based methods need an
 * [Activity] for Custom Tabs; when called without one (from a service),
 * Custom Tab methods fall back to the browser's normal mode.
 */
object LinkDispatcher {

  private fun overlayPermissionMessage(context: Context): String =
    context.getString(R.string.overlay_permission_required)

  private fun showToast(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
    if (!LinkPreferences.isDisableToasts(context)) {
      Toast.makeText(context, message, duration).show()
    }
  }

  private val CUSTOM_TAB_METHODS = setOf(
    OpenMethod.CUSTOM_TAB_PRIMARY, OpenMethod.CUSTOM_TAB_SECONDARY, OpenMethod.CUSTOM_TAB_SYSTEM
  )

  fun open(activity: Activity, url: String, requested: OpenMethod, secret: Boolean = false) {
    // "Disable in-app browser": Custom Tab requests open as normal links,
    // with the same provider (the context variant does exactly that).
    if (LinkPreferences.isForceDisableInAppBrowser(activity) && requested in CUSTOM_TAB_METHODS) {
      open(activity as Context, url, requested, secret)
      return
    }
    val method = requested
    when (method) {
      OpenMethod.CUSTOM_TAB_PRIMARY -> {
        val pkg = CustomTabProviders.resolveProvider(activity)
        if (pkg == null || !CustomTabProviders.launchCustomTab(activity, url, pkg)) {
          openInApp(activity, url, secret)
        }
      }
      OpenMethod.CUSTOM_TAB_SECONDARY -> {
        val secondary = LinkPreferences.getSecondaryProviderPackage(activity)
        if (secondary == null ||
          !CustomTabProviders.launchCustomTab(activity, url, secondary)
        ) {
          val pkg = CustomTabProviders.resolveProvider(activity)
          if (pkg == null || !CustomTabProviders.launchCustomTab(activity, url, pkg)) {
            openInApp(activity, url, secret)
          }
        }
      }
      OpenMethod.NORMAL_PRIMARY -> {
        val pkg = CustomTabProviders.resolveProvider(activity)
        if (pkg == null || !CustomTabProviders.launchNormalBrowser(activity, url, pkg)) {
          openInApp(activity, url, secret)
        }
      }
      OpenMethod.NORMAL_SECONDARY -> {
        val secondary = LinkPreferences.getSecondaryProviderPackage(activity)
        if (secondary == null ||
          !CustomTabProviders.launchNormalBrowser(activity, url, secondary)
        ) {
          val pkg = CustomTabProviders.resolveProvider(activity)
          if (pkg == null || !CustomTabProviders.launchNormalBrowser(activity, url, pkg)) {
            openInApp(activity, url, secret)
          }
        }
      }
      OpenMethod.CUSTOM_TAB_SYSTEM -> {
        val pkg = CustomTabProviders.getSystemDefaultProvider(activity)
          ?.takeIf { it != activity.packageName }
          ?: CustomTabProviders.resolveProvider(activity)
        if (pkg == null || !CustomTabProviders.launchCustomTab(activity, url, pkg)) {
          openInApp(activity, url, secret)
        }
      }
      OpenMethod.STAY_OVERLAY -> openOverlay(activity, url, secret = secret)
      OpenMethod.BUBBLE -> openBubble(activity, url, secret)
      OpenMethod.SHARE -> share(activity, url)
      OpenMethod.CANCEL -> Unit
      OpenMethod.ASK -> openInApp(activity, url, secret)
    }
  }

  /** Context-only variant used from overlay / bubble services. */
  fun open(context: Context, url: String, method: OpenMethod, secret: Boolean = false) {
    when (method) {
      OpenMethod.STAY_OVERLAY -> openOverlay(context, url, secret = secret)
      OpenMethod.BUBBLE -> openBubble(context, url, secret)
      OpenMethod.SHARE -> share(context, url)
      OpenMethod.CANCEL -> Unit
      OpenMethod.ASK -> openInApp(context, url, secret)
      else -> {
        // Browser methods need an activity for Custom Tabs; use the
        // browser's normal mode instead when there is none.
        val pkg = when (method) {
          OpenMethod.CUSTOM_TAB_SECONDARY, OpenMethod.NORMAL_SECONDARY ->
            LinkPreferences.getSecondaryProviderPackage(context)
              ?: CustomTabProviders.resolveProvider(context)
          OpenMethod.CUSTOM_TAB_SYSTEM ->
            CustomTabProviders.getSystemDefaultProvider(context)
              ?.takeIf { it != context.packageName }
              ?: CustomTabProviders.resolveProvider(context)
          else -> CustomTabProviders.resolveProvider(context)
        }
        if (pkg == null || !CustomTabProviders.launchNormalBrowser(context, url, pkg)) {
          openInApp(context, url, secret)
        }
      }
    }
  }

  fun openInApp(context: Context, url: String, secret: Boolean = false) {
    try {
      context.startActivity(
        BrowserActivity.createDirectIntent(context, url, secret)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    } catch (_: Exception) {
    }
  }

  fun openOverlay(
    context: Context,
    url: String,
    peek: Boolean = false,
    secret: Boolean = false
  ) {
    if (OverlayService.open(context, url, peek, secret)) {
      return
    }
    showToast(context, overlayPermissionMessage(context), Toast.LENGTH_LONG)
    try {
      context.startActivity(
        OverlayService.createPermissionIntent(context)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    } catch (_: Exception) {
    }
    openInApp(context, url, secret)
  }

  fun openBubble(context: Context, url: String, secret: Boolean = false) {
    if (BubbleService.open(context, url, secret)) {
      return
    }
    showToast(context, overlayPermissionMessage(context), Toast.LENGTH_LONG)
    try {
      context.startActivity(
        OverlayService.createPermissionIntent(context)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    } catch (_: Exception) {
    }
    openInApp(context, url, secret)
  }

  fun share(context: Context, url: String) {
    // v2.3.0: quick share is gone — share-target apps are picked
    // directly in the chooser sheet instead. Sharing from inside a
    // page always uses the system chooser.
    shareSystem(context, url)
  }

  /**
   * A download link was tapped (v2.3.0): hand it to the app chosen
   * in Settings, or fall back to the system DownloadManager.
   */
  fun handleDownload(
    context: Context,
    url: String,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?
  ) {
    val downloadApp = LinkPreferences.getDownloadApp(context)
    if (downloadApp != null) {
      try {
        // 1DM/1DM+/1DM Lite take downloads through their explicit
        // Downloader component (official developer FAQ); a plain
        // package VIEW would just open their browser instead.
        val intent = if (downloadApp.startsWith("idm.internet.download.manager")) {
          Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            component = android.content.ComponentName(
              downloadApp,
              "idm.internet.download.manager.Downloader"
            )
            if (!userAgent.isNullOrBlank()) {
              putExtra("extra_useragent", userAgent)
            }
          }
        } else {
          Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(downloadApp)
        }
        context.startActivity(
          intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        showToast(context, context.getString(R.string.download_started))
        return
      } catch (_: Exception) {
      }
    }
    val parsed = Uri.parse(url)
    val scheme = parsed.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") {
      showToast(context, context.getString(R.string.download_failed))
      return
    }
    try {
      val manager = context.getSystemService(DownloadManager::class.java)
      val request = DownloadManager.Request(parsed)
      request.setMimeType(mimeType)
      if (!userAgent.isNullOrBlank()) {
        request.addRequestHeader("User-Agent", userAgent)
      }
      val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
      request.setDestinationInExternalPublicDir(
        Environment.DIRECTORY_DOWNLOADS,
        fileName
      )
      request.setNotificationVisibility(
        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
      )
      manager.enqueue(request)
      showToast(context, context.getString(R.string.download_started))
    } catch (_: Exception) {
      showToast(context, context.getString(R.string.download_failed))
    }
  }

  /** The plain system share chooser. */
  fun shareSystem(context: Context, url: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, url)
    }
    try {
      context.startActivity(
        Intent.createChooser(sendIntent, null)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    } catch (_: Exception) {
    }
  }
}
