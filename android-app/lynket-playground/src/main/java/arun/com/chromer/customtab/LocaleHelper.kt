package arun.com.chromer.customtab

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Applies the user's chosen language across all supported Android versions
 * (API 28 through API 34+), fixing the API < 33 no-op bug.
 */
object LocaleHelper {

  val SUPPORTED_LANGUAGES = listOf(
    "system",
    "ja",
    "en",
    "pt",
    "es",
    "zh-CN",
    "ko",
    "de",
    "fr"
  )

  fun apply(context: Context, language: String = LinkPreferences.getLanguage(context)) {
    if (Build.VERSION.SDK_INT >= 33) {
      try {
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager != null) {
          manager.applicationLocales = if (language == "system") {
            LocaleList.getEmptyLocaleList()
          } else {
            LocaleList.forLanguageTags(language)
          }
          return
        }
      } catch (_: Exception) {
      }
    }
    applyLegacy(context, language)
  }

  @Suppress("DEPRECATION")
  fun applyLegacy(context: Context, language: String) {
    val locale = if (language == "system") {
      LocaleList.getDefault().get(0) ?: Locale.getDefault()
    } else {
      Locale.forLanguageTag(language)
    }
    Locale.setDefault(locale)
    val res = context.resources
    val config = Configuration(res.configuration)
    config.setLocale(locale)
    res.updateConfiguration(config, res.displayMetrics)
  }
}
