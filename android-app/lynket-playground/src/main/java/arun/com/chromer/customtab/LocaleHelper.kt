package arun.com.chromer.customtab

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.os.Bundle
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

  /**
   * Called when the user picks a language in Settings. On API 33+ the
   * system stores the per-app locale itself; below that it is applied to
   * every activity by [installLegacy].
   */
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
    applyLegacy(context.applicationContext, language)
  }

  /**
   * App start. On API 33+ nothing is written: re-applying "system" on every
   * launch would wipe a language the user set in Android's own per-app
   * language screen. Below 33, updating only the Application's resources
   * does not reach activities (each has its own Resources), so every
   * activity is updated as it is created, before it inflates anything.
   */
  fun installLegacy(app: Application) {
    if (Build.VERSION.SDK_INT >= 33) return
    applyLegacy(app, LinkPreferences.getLanguage(app))
    app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
      override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        applyLegacy(activity, LinkPreferences.getLanguage(activity))
      }
      override fun onActivityStarted(activity: Activity) {}
      override fun onActivityResumed(activity: Activity) {}
      override fun onActivityPaused(activity: Activity) {}
      override fun onActivityStopped(activity: Activity) {}
      override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
      override fun onActivityDestroyed(activity: Activity) {}
    })
  }

  @Suppress("DEPRECATION")
  fun applyLegacy(context: Context, language: String) {
    val locale = if (language == "system") {
      android.content.res.Resources.getSystem().configuration.locales.get(0) ?: Locale.getDefault()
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
