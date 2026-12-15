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

package arun.com.chromer.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import arun.com.chromer.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import arun.com.chromer.apps.AppRulesActivity
import arun.com.chromer.apps.ChooserItemsActivity
import arun.com.chromer.apps.SiteRulesActivity
import arun.com.chromer.apps.VerifiedLinksActivity
import arun.com.chromer.customtab.CustomTabProviders
import arun.com.chromer.customtab.LinkPreferences
import arun.com.chromer.customtab.LocaleHelper
import arun.com.chromer.history.HistoryStore
import arun.com.chromer.tabs.TabStore
import arun.com.chromer.theme.LynketTheme
import arun.com.chromer.ui.GlassOption
import arun.com.chromer.ui.rememberAppIcon
import arun.com.chromer.ui.GlassSelectPopup
import arun.com.chromer.ui.GlassSelectRow
import arun.com.chromer.ui.HirakuBottomBar
import arun.com.chromer.ui.HirakuToggle
import arun.com.chromer.ui.openHomeTab

/**
 * All the fine-grained settings in one place: display, browsing,
 * language, notifications and data. The home screen stays simple;
 * everything tweakable lives here.
 */
class SettingsActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      LynketTheme {
        SettingsScreen(onBack = { finish() }, showBottomBar = true)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  onBack: () -> Unit,
  showBack: Boolean = true,
  showBottomBar: Boolean = false
) {
  val context = LocalContext.current
  var barOnTop by remember { mutableStateOf(LinkPreferences.isBarOnTop(context)) }
  var blurEnabled by remember { mutableStateOf(LinkPreferences.isOverlayBlurEnabled(context)) }
  var hideBar by remember { mutableStateOf(LinkPreferences.getHideBarOnScroll(context)) }
  var adBlock by remember { mutableStateOf(LinkPreferences.isAdBlockEnabled(context)) }
  var preview by remember { mutableStateOf(LinkPreferences.isPreviewEnabled(context)) }
  var language by remember { mutableStateOf(LinkPreferences.getLanguage(context)) }
  var glassEnabled by remember { mutableStateOf(LinkPreferences.isGlassEnabled(context)) }
  var glassStrength by remember { mutableStateOf(LinkPreferences.getGlassStrength(context)) }
  var dynamicColor by remember { mutableStateOf(LinkPreferences.isDynamicColor(context)) }
  var downloadApp by remember { mutableStateOf(LinkPreferences.getDownloadApp(context)) }
  var selectPopup by remember { mutableStateOf<String?>(null) }
  var securityCheck by remember { mutableStateOf(LinkPreferences.isSecurityCheckEnabled(context)) }
  var secretGlobal by remember { mutableStateOf(LinkPreferences.isSecretGlobal(context)) }
  var bubbleRemember by remember { mutableStateOf(LinkPreferences.isBubbleRememberPos(context)) }
  var animLevel by remember { mutableStateOf(LinkPreferences.getAnimLevel(context)) }
  var textZoom by remember { mutableStateOf(LinkPreferences.getTextZoom(context)) }
  var desktopDefault by remember { mutableStateOf(LinkPreferences.isDesktopDefault(context)) }
  var forceDark by remember { mutableStateOf(LinkPreferences.isForceDark(context)) }
  var freeResize by remember { mutableStateOf(LinkPreferences.isOverlayFreeResize(context)) }
  var overlayRemember by remember { mutableStateOf(LinkPreferences.isOverlayRemember(context)) }
  var passthroughTap by remember { mutableStateOf(LinkPreferences.isPassthroughTapEnabled(context)) }
  var clearUrls by remember { mutableStateOf(LinkPreferences.isClearUrlsEnabled(context)) }
  var fastForward by remember { mutableStateOf(LinkPreferences.isFastForwardEnabled(context)) }
  var embedResolve by remember { mutableStateOf(LinkPreferences.isEmbedResolveEnabled(context)) }
  var followRedirects by remember { mutableStateOf(LinkPreferences.isFollowRedirectsEnabled(context)) }
  var amp2Html by remember { mutableStateOf(LinkPreferences.isAmp2HtmlEnabled(context)) }
  var libRedirect by remember { mutableStateOf(LinkPreferences.isLibRedirectEnabled(context)) }
  var chooserGrid by remember { mutableStateOf(LinkPreferences.isChooserGridMode(context)) }
  var showPackages by remember { mutableStateOf(LinkPreferences.isShowPackageNames(context)) }
  var disableToasts by remember { mutableStateOf(LinkPreferences.isDisableToasts(context)) }
  var incognitoKill by remember { mutableStateOf(LinkPreferences.isIncognitoKillSwitch(context)) }
  var forceExternal by remember { mutableStateOf(LinkPreferences.isForceDisableInAppBrowser(context)) }

  val exportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(LinkPreferences.exportAll(context).toByteArray())
        }
      } catch (_: Exception) {
      }
    }
  }
  val importLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      val ok = try {
        val text = context.contentResolver.openInputStream(uri)
          ?.bufferedReader()
          ?.use { it.readText() }
        text != null && LinkPreferences.importAll(context, text)
      } catch (_: Exception) {
        false
      }
      Toast.makeText(
        context,
        context.getString(
          if (ok) R.string.settings_imported else R.string.settings_import_failed
        ),
        Toast.LENGTH_SHORT
      ).show()
      if (ok) {
        (context as? Activity)?.recreate()
      }
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.settings_title)) },
        navigationIcon = {
          if (showBack) {
            IconButton(onClick = onBack) {
              Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.act_back))
            }
          }
        }
      )
    },
    bottomBar = {
      if (showBottomBar) {
        HirakuBottomBar(
          selectedIndex = 3,
          onSelect = { index ->
            if (index != 3) {
              openHomeTab(context, index)
              (context as? Activity)?.finish()
            }
          }
        )
      }
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      SettingsCard(title = stringResource(R.string.settings_display)) {
        GlassSelectRow(
          label = stringResource(R.string.settings_bar_position),
          value = stringResource(
            if (barOnTop) R.string.settings_bar_top else R.string.settings_bar_bottom
          ),
          onClick = { selectPopup = "bar" }
        )
        GlassSelectRow(
          label = stringResource(R.string.settings_animation),
          description = stringResource(R.string.settings_animation_desc),
          value = stringResource(
            when (animLevel) {
              LinkPreferences.ANIM_OFF -> R.string.anim_off
              LinkPreferences.ANIM_WEAK -> R.string.anim_weak
              else -> R.string.anim_strong
            }
          ),
          onClick = { selectPopup = "anim" }
        )
        SwitchRow(
          title = stringResource(R.string.settings_blur),
          description = stringResource(R.string.settings_blur_desc),
          checked = blurEnabled,
          onCheckedChange = {
            LinkPreferences.setOverlayBlurEnabled(context, it)
            blurEnabled = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_hide_bar),
          description = stringResource(R.string.settings_hide_bar_desc),
          checked = hideBar,
          onCheckedChange = {
            LinkPreferences.setHideBarOnScroll(context, it)
            hideBar = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_bubble_remember),
          description = stringResource(R.string.settings_bubble_remember_desc),
          checked = bubbleRemember,
          onCheckedChange = {
            LinkPreferences.setBubbleRememberPos(context, it)
            bubbleRemember = it
          }
        )
      }

      SettingsCard(title = stringResource(R.string.settings_appearance)) {
        SwitchRow(
          title = stringResource(R.string.settings_dynamic_color),
          description = stringResource(R.string.settings_dynamic_color_desc),
          checked = dynamicColor,
          onCheckedChange = {
            LinkPreferences.setDynamicColor(context, it)
            dynamicColor = it
            (context as? Activity)?.recreate()
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_glass),
          description = stringResource(R.string.settings_glass_desc),
          checked = glassEnabled,
          onCheckedChange = {
            LinkPreferences.setGlassEnabled(context, it)
            glassEnabled = it
            (context as? Activity)?.recreate()
          }
        )
        if (glassEnabled) {
          GlassSelectRow(
            label = stringResource(R.string.settings_glass_strength),
            description = stringResource(R.string.settings_glass_strength_desc),
            value = stringResource(
              when (glassStrength) {
                LinkPreferences.GLASS_WEAK -> R.string.glass_weak
                LinkPreferences.GLASS_STRONG -> R.string.glass_strong
                else -> R.string.glass_medium
              }
            ),
            onClick = { selectPopup = "glassStrength" }
          )
        }
      }

      SettingsCard(title = stringResource(R.string.settings_browsing)) {
        SwitchRow(
          title = stringResource(R.string.adblock_title),
          description = stringResource(R.string.settings_adblock_desc),
          checked = adBlock,
          onCheckedChange = {
            LinkPreferences.setAdBlockEnabled(context, it)
            adBlock = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_preview),
          description = stringResource(R.string.settings_preview_desc),
          checked = preview,
          onCheckedChange = {
            LinkPreferences.setPreviewEnabled(context, it)
            preview = it
          }
        )
        GlassSelectRow(
          label = stringResource(R.string.text_size),
          description = stringResource(R.string.settings_text_size_desc),
          value = "$textZoom%",
          onClick = { selectPopup = "zoom" }
        )
        SwitchRow(
          title = stringResource(R.string.settings_desktop_default),
          description = stringResource(R.string.settings_desktop_default_desc),
          checked = desktopDefault,
          onCheckedChange = {
            LinkPreferences.setDesktopDefault(context, it)
            desktopDefault = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.force_dark),
          description = stringResource(R.string.force_dark_desc),
          checked = forceDark,
          onCheckedChange = {
            LinkPreferences.setForceDark(context, it)
            forceDark = it
          }
        )
      }

      SettingsCard(title = stringResource(R.string.settings_overlay)) {
        SwitchRow(
          title = stringResource(R.string.settings_free_resize),
          description = stringResource(R.string.settings_free_resize_desc),
          checked = freeResize,
          onCheckedChange = {
            LinkPreferences.setOverlayFreeResize(context, it)
            freeResize = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_overlay_remember),
          description = stringResource(R.string.settings_overlay_remember_desc),
          checked = overlayRemember,
          onCheckedChange = {
            LinkPreferences.setOverlayRemember(context, it)
            overlayRemember = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_passthrough_tap),
          description = stringResource(R.string.settings_passthrough_tap_desc),
          checked = passthroughTap,
          onCheckedChange = {
            LinkPreferences.setPassthroughTapEnabled(context, it)
            passthroughTap = it
          }
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            context.startActivity(Intent(context, SiteRulesActivity::class.java))
          }
        ) {
          Text(stringResource(R.string.site_rules_title))
        }
      }

      SettingsCard(title = stringResource(R.string.settings_privacy)) {
        SwitchRow(
          title = stringResource(R.string.settings_security_check),
          description = stringResource(R.string.settings_security_check_desc),
          checked = securityCheck,
          onCheckedChange = {
            LinkPreferences.setSecurityCheckEnabled(context, it)
            securityCheck = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.secret_global),
          description = stringResource(R.string.secret_global_desc),
          checked = secretGlobal,
          onCheckedChange = {
            LinkPreferences.setSecretGlobal(context, it)
            secretGlobal = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_incognito_kill),
          description = stringResource(R.string.settings_incognito_kill_desc),
          checked = incognitoKill,
          onCheckedChange = {
            LinkPreferences.setIncognitoKillSwitch(context, it)
            incognitoKill = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_force_external),
          description = stringResource(R.string.settings_force_external_desc),
          checked = forceExternal,
          onCheckedChange = {
            LinkPreferences.setForceDisableInAppBrowser(context, it)
            forceExternal = it
          }
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            context.startActivity(
              AppRulesActivity.createIntent(context, AppRulesActivity.MODE_SECRET)
            )
          }
        ) {
          Text(stringResource(R.string.secret_apps_title))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.secret_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      SettingsCard(title = stringResource(R.string.settings_link_processing)) {
        SwitchRow(
          title = stringResource(R.string.settings_clearurls),
          description = stringResource(R.string.settings_clearurls_desc),
          checked = clearUrls,
          onCheckedChange = {
            LinkPreferences.setClearUrlsEnabled(context, it)
            clearUrls = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_fastforward),
          description = stringResource(R.string.settings_fastforward_desc),
          checked = fastForward,
          onCheckedChange = {
            LinkPreferences.setFastForwardEnabled(context, it)
            fastForward = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_embed_resolve),
          description = stringResource(R.string.settings_embed_resolve_desc),
          checked = embedResolve,
          onCheckedChange = {
            LinkPreferences.setEmbedResolveEnabled(context, it)
            embedResolve = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_follow_redirects),
          description = stringResource(R.string.settings_follow_redirects_desc),
          checked = followRedirects,
          onCheckedChange = {
            LinkPreferences.setFollowRedirectsEnabled(context, it)
            followRedirects = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_amp2html),
          description = stringResource(R.string.settings_amp2html_desc),
          checked = amp2Html,
          onCheckedChange = {
            LinkPreferences.setAmp2HtmlEnabled(context, it)
            amp2Html = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_libredirect),
          description = stringResource(R.string.settings_libredirect_desc),
          checked = libRedirect,
          onCheckedChange = {
            LinkPreferences.setLibRedirectEnabled(context, it)
            libRedirect = it
          }
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            context.startActivity(Intent(context, VerifiedLinksActivity::class.java))
          },
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(stringResource(R.string.verified_links_title))
        }
      }

      SettingsCard(title = stringResource(R.string.settings_chooser)) {
        Text(
          text = stringResource(R.string.settings_chooser_desc),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SwitchRow(
          title = stringResource(R.string.settings_chooser_grid),
          description = stringResource(R.string.settings_chooser_grid_desc),
          checked = chooserGrid,
          onCheckedChange = {
            LinkPreferences.setChooserGridMode(context, it)
            chooserGrid = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_show_packages),
          description = stringResource(R.string.settings_show_packages_desc),
          checked = showPackages,
          onCheckedChange = {
            LinkPreferences.setShowPackageNames(context, it)
            showPackages = it
          }
        )
        SwitchRow(
          title = stringResource(R.string.settings_disable_toasts),
          description = stringResource(R.string.settings_disable_toasts_desc),
          checked = disableToasts,
          onCheckedChange = {
            LinkPreferences.setDisableToasts(context, it)
            disableToasts = it
          }
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            context.startActivity(Intent(context, ChooserItemsActivity::class.java))
          }
        ) {
          Text(stringResource(R.string.chooser_items_title))
        }
      }

      SettingsCard(title = stringResource(R.string.settings_language)) {
        GlassSelectRow(
          label = stringResource(R.string.settings_language),
          value = when (language) {
            "ja" -> stringResource(R.string.lang_ja)
            "en" -> "English"
            "pt" -> "Português"
            "es" -> "Español"
            "zh-CN" -> "简体中文"
            "ko" -> "한국어"
            "de" -> "Deutsch"
            "fr" -> "Français"
            else -> stringResource(R.string.lang_system)
          },
          onClick = { selectPopup = "lang" }
        )
        Text(
          text = stringResource(R.string.settings_language_desc_v2),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      SettingsCard(title = stringResource(R.string.settings_notifications)) {
        Text(
          text = stringResource(R.string.settings_notifications_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            try {
              val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
              context.startActivity(intent)
            } catch (_: Exception) {
              try {
                context.startActivity(
                  Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName)
                  )
                )
              } catch (_: Exception) {
              }
            }
          }
        ) {
          Text(stringResource(R.string.settings_open_notification_settings))
        }
      }

      SettingsCard(title = stringResource(R.string.settings_download)) {
        val downloadProviders = remember { CustomTabProviders.findDownloadApps(context) }
        GlassSelectRow(
          label = stringResource(R.string.settings_download_app),
          description = stringResource(R.string.settings_download_app_desc),
          value = downloadApp?.let { pkg ->
            downloadProviders.firstOrNull { it.packageName == pkg }?.label ?: pkg
          } ?: stringResource(R.string.download_app_system),
          onClick = { selectPopup = "download" }
        )
      }

      SettingsCard(title = stringResource(R.string.settings_data)) {
        OutlinedButton(
          onClick = {
            HistoryStore.clear(context)
            TabStore.clear(context)
            Toast.makeText(context, context.getString(R.string.settings_data_cleared), Toast.LENGTH_SHORT).show()
          }
        ) {
          Text(stringResource(R.string.settings_clear_data))
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = stringResource(R.string.settings_backup),
          style = MaterialTheme.typography.bodyLarge
        )
        Text(
          text = stringResource(R.string.settings_backup_desc_v2),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { exportLauncher.launch("hiraku-settings.json") },
            modifier = Modifier.weight(1f)
          ) {
            Text(stringResource(R.string.settings_export))
          }
          OutlinedButton(
            onClick = {
              importLauncher.launch(arrayOf("application/json", "text/plain"))
            },
            modifier = Modifier.weight(1f)
          ) {
            Text(stringResource(R.string.settings_import))
          }
        }
      }

      // Clearance so the last card is never hidden behind the
      // floating bottom bar (v2.3.0).
      Spacer(modifier = Modifier.height(84.dp))
    }

    // v2.3.0: glass selection popups (replacing segmented controls).
    when (selectPopup) {
      "bar" -> GlassSelectPopup(
        options = listOf(
          GlassOption(label = stringResource(R.string.settings_bar_bottom)),
          GlassOption(label = stringResource(R.string.settings_bar_top))
        ),
        selectedIndex = if (barOnTop) 1 else 0,
        onSelect = { index ->
          val onTop = index == 1
          LinkPreferences.setBarOnTop(context, onTop)
          barOnTop = onTop
          selectPopup = null
        },
        onDismiss = { selectPopup = null }
      )
      "glassStrength" -> GlassSelectPopup(
        options = listOf(
          GlassOption(label = stringResource(R.string.glass_weak)),
          GlassOption(label = stringResource(R.string.glass_medium)),
          GlassOption(label = stringResource(R.string.glass_strong))
        ),
        selectedIndex = glassStrength,
        onSelect = { index ->
          LinkPreferences.setGlassStrength(context, index)
          glassStrength = index
          selectPopup = null
          (context as? Activity)?.recreate()
        },
        onDismiss = { selectPopup = null }
      )
      "anim" -> GlassSelectPopup(
        options = listOf(
          GlassOption(label = stringResource(R.string.anim_off)),
          GlassOption(label = stringResource(R.string.anim_weak)),
          GlassOption(label = stringResource(R.string.anim_strong))
        ),
        selectedIndex = animLevel,
        onSelect = { index ->
          LinkPreferences.setAnimLevel(context, index)
          animLevel = index
          selectPopup = null
        },
        onDismiss = { selectPopup = null }
      )
      "zoom" -> GlassSelectPopup(
        options = listOf(75, 100, 125, 150).map { GlassOption(label = "$it%") },
        selectedIndex = listOf(75, 100, 125, 150).indexOf(textZoom).coerceAtLeast(0),
        onSelect = { index ->
          val zoom = listOf(75, 100, 125, 150)[index]
          LinkPreferences.setTextZoom(context, zoom)
          textZoom = zoom
          selectPopup = null
        },
        onDismiss = { selectPopup = null }
      )
      "lang" -> GlassSelectPopup(
        options = listOf(
          GlassOption(label = stringResource(R.string.lang_system)),
          GlassOption(label = stringResource(R.string.lang_ja)),
          GlassOption(label = "English"),
          GlassOption(label = "Português"),
          GlassOption(label = "Español"),
          GlassOption(label = "简体中文"),
          GlassOption(label = "한국어"),
          GlassOption(label = "Deutsch"),
          GlassOption(label = "Français")
        ),
        selectedIndex = LocaleHelper.SUPPORTED_LANGUAGES.indexOf(language).coerceAtLeast(0),
        onSelect = { index ->
          val value = LocaleHelper.SUPPORTED_LANGUAGES[index]
          LinkPreferences.setLanguage(context, value)
          language = value
          applyLanguage(context, value)
          selectPopup = null
          (context as? Activity)?.recreate()
        },
        onDismiss = { selectPopup = null }
      )
      "download" -> {
        val providers = CustomTabProviders.findDownloadApps(context)
        // Each row shows its app's icon on the left (item 77).
        val options = mutableListOf(
          GlassOption(label = stringResource(R.string.download_app_system))
        )
        for (provider in providers) {
          options += GlassOption(
            label = provider.label,
            iconBitmap = rememberAppIcon(provider.packageName)
          )
        }
        GlassSelectPopup(
          options = options,
          selectedIndex = if (downloadApp == null) {
            0
          } else {
            providers.indexOfFirst { it.packageName == downloadApp } + 1
          },
          onSelect = { index ->
            val pkg = if (index == 0) null else providers.getOrNull(index - 1)?.packageName
            LinkPreferences.setDownloadApp(context, pkg)
            downloadApp = pkg
            selectPopup = null
          },
          onDismiss = { selectPopup = null }
        )
      }
    }
  }
}

@Composable
private fun SettingsCard(
  title: String,
  content: @Composable () -> Unit
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium
      )
      Spacer(modifier = Modifier.height(8.dp))
      content()
    }
  }
}

@Composable
private fun RadioRow(
  label: String,
  selected: Boolean,
  onSelect: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onSelect),
    verticalAlignment = Alignment.CenterVertically
  ) {
    RadioButton(selected = selected, onClick = onSelect)
    Text(text = label)
  }
}

@Composable
private fun SwitchRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title)
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    HirakuToggle(checked = checked, onCheckedChange = onCheckedChange)
  }
}

private fun applyLanguage(context: android.content.Context, language: String) {
  LocaleHelper.apply(context, language)
}
