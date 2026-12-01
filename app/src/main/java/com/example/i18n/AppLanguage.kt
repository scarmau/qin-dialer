package com.example.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

enum class LanguageGroup {
    SYSTEM,
    EUROPEAN,
    ASIAN,
    MIDDLE_EAST,
}

/**
 * Supported application languages, grouped by region (System default, Europe, Asia, Middle East).
 *
 * Adding another language requires only:
 * 1. Adding a translated `res/values-<bcp47>/strings.xml` resource file.
 * 2. Adding a new enum entry here with its BCP-47 [languageTag], [nativeName], and [group].
 */
enum class AppLanguage(
    val storageKey: String,
    val languageTag: String?,
    val nativeName: String,
    val group: LanguageGroup,
) {
    SYSTEM(
        storageKey = "system",
        languageTag = null,
        nativeName = "",
        group = LanguageGroup.SYSTEM,
    ),

    // Europe
    ENGLISH(
        storageKey = "en",
        languageTag = "en",
        nativeName = "English",
        group = LanguageGroup.EUROPEAN,
    ),
    ITALIAN(
        storageKey = "it",
        languageTag = "it",
        nativeName = "Italiano",
        group = LanguageGroup.EUROPEAN,
    ),
    SPANISH(
        storageKey = "es",
        languageTag = "es",
        nativeName = "Español",
        group = LanguageGroup.EUROPEAN,
    ),
    FRENCH(
        storageKey = "fr",
        languageTag = "fr",
        nativeName = "Français",
        group = LanguageGroup.EUROPEAN,
    ),
    GERMAN(
        storageKey = "de",
        languageTag = "de",
        nativeName = "Deutsch",
        group = LanguageGroup.EUROPEAN,
    ),
    PORTUGUESE(
        storageKey = "pt",
        languageTag = "pt",
        nativeName = "Português",
        group = LanguageGroup.EUROPEAN,
    ),

    // Asia
    CHINESE_SIMPLIFIED(
        storageKey = "zh-CN",
        languageTag = "zh-CN",
        nativeName = "简体中文",
        group = LanguageGroup.ASIAN,
    ),
    JAPANESE(
        storageKey = "ja",
        languageTag = "ja",
        nativeName = "日本語",
        group = LanguageGroup.ASIAN,
    ),
    KOREAN(
        storageKey = "ko",
        languageTag = "ko",
        nativeName = "한국어",
        group = LanguageGroup.ASIAN,
    ),

    // Middle East
    ARABIC(
        storageKey = "ar",
        languageTag = "ar",
        nativeName = "العربية",
        group = LanguageGroup.MIDDLE_EAST,
    ),
    ;

    fun toLocale(): Locale? = languageTag?.let { Locale.forLanguageTag(it) }

    companion object {
        val europeanLanguages: List<AppLanguage>
            get() = entries.filter { it.group == LanguageGroup.EUROPEAN }

        val asianLanguages: List<AppLanguage>
            get() = entries.filter { it.group == LanguageGroup.ASIAN }

        val middleEastLanguages: List<AppLanguage>
            get() = entries.filter { it.group == LanguageGroup.MIDDLE_EAST }

        /**
         * Canonical UI selection order: System default at top, then Europe, Asia, Middle East.
         */
        val orderedOptions: List<AppLanguage>
            get() = buildList {
                add(SYSTEM)
                addAll(europeanLanguages)
                addAll(asianLanguages)
                addAll(middleEastLanguages)
            }

        val supportedLanguages: List<AppLanguage>
            get() = entries.filter { it != SYSTEM }

        fun fromStorageKey(key: String?): AppLanguage {
            val normalized = key?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.storageKey.equals(normalized, ignoreCase = true) }
                ?: SYSTEM
        }

        /**
         * Matches a device [locale] against supported languages.
         * Handles Chinese Simplified (`zh-CN`, `zh-SG`, `zh-Hans`, generic `zh`) while leaving
         * Traditional Chinese (`zh-TW`, `zh-HK`, `zh-MO`, `zh-Hant`) unmatched so it falls back
         * cleanly to English until Traditional Chinese is explicitly added.
         */
        fun matchLocale(locale: Locale): AppLanguage? {
            val baseLanguage = normalizeIsoLanguage(locale.language)
            val country = locale.country.lowercase(Locale.ROOT)
            val script = locale.script.lowercase(Locale.ROOT)

            if (baseLanguage == "zh") {
                val isTraditional = script == "hant" ||
                    country == "tw" ||
                    country == "hk" ||
                    country == "mo"
                return if (isTraditional) null else CHINESE_SIMPLIFIED
            }

            val supported = supportedLanguages
            val rawTag = locale.toLanguageTag().lowercase(Locale.ROOT)
            if (rawTag.isNotBlank() && rawTag != "und") {
                supported.firstOrNull { lang ->
                    lang.languageTag?.lowercase(Locale.ROOT) == rawTag
                }?.let { return it }

                if (baseLanguage.isNotEmpty() && country.isNotEmpty()) {
                    val langRegion = "$baseLanguage-$country"
                    supported.firstOrNull { lang ->
                        lang.languageTag?.lowercase(Locale.ROOT) == langRegion
                    }?.let { return it }
                }

                if (baseLanguage.isNotEmpty() && script.isNotEmpty()) {
                    val langScript = "$baseLanguage-$script"
                    supported.firstOrNull { lang ->
                        lang.languageTag?.lowercase(Locale.ROOT) == langScript
                    }?.let { return it }
                }
            }

            if (baseLanguage.isEmpty()) return null

            return supported.firstOrNull { lang ->
                val tag = lang.languageTag?.lowercase(Locale.ROOT) ?: return@firstOrNull false
                tag == baseLanguage || tag.substringBefore('-') == baseLanguage
            }
        }

        /**
         * Resolves the best matching supported language from the device's ordered locale list.
         * Falls back to [ENGLISH] whenever none of the device locales are supported yet.
         */
        fun resolveSystemLanguage(deviceLocales: List<Locale>): AppLanguage {
            for (locale in deviceLocales) {
                matchLocale(locale)?.let { return it }
            }
            return ENGLISH
        }

        private fun normalizeIsoLanguage(code: String?): String {
            return when (code?.trim()?.lowercase(Locale.ROOT).orEmpty()) {
                "iw" -> "he"
                "in" -> "id"
                "ji" -> "yi"
                else -> code?.trim()?.lowercase(Locale.ROOT).orEmpty()
            }
        }
    }
}

object AppLanguageManager {

    private const val PREFS_NAME = "qin_dialer_language_prefs"
    private const val KEY_SELECTED_LANGUAGE = "selected_language_tag"

    fun getSystemLocales(): List<Locale> {
        return try {
            val localeList = Resources.getSystem()?.configuration?.locales
            if (localeList != null && !localeList.isEmpty) {
                List(localeList.size()) { idx -> localeList[idx] }
            } else {
                listOf(Locale.getDefault())
            }
        } catch (_: Exception) {
            listOf(Locale.getDefault())
        }
    }

    fun loadSelectedLanguage(context: Context): AppLanguage {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            AppLanguage.fromStorageKey(prefs.getString(KEY_SELECTED_LANGUAGE, AppLanguage.SYSTEM.storageKey))
        } catch (_: Exception) {
            AppLanguage.SYSTEM
        }
    }

    fun saveSelectedLanguage(context: Context, language: AppLanguage) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_SELECTED_LANGUAGE, language.storageKey).apply()
        } catch (_: Exception) {
            // Ignore preference storage errors
        }
    }

    fun resolveEffectiveLanguage(
        selected: AppLanguage,
        deviceLocales: List<Locale> = getSystemLocales(),
    ): AppLanguage {
        return if (selected == AppLanguage.SYSTEM) {
            AppLanguage.resolveSystemLanguage(deviceLocales)
        } else {
            selected
        }
    }

    fun resolveEffectiveLocale(
        selected: AppLanguage,
        deviceLocales: List<Locale> = getSystemLocales(),
    ): Locale {
        val effective = resolveEffectiveLanguage(selected, deviceLocales)
        return effective.toLocale() ?: Locale.ENGLISH
    }

    fun createLocalizedContext(baseContext: Context, selected: AppLanguage): Context {
        val effectiveLocale = resolveEffectiveLocale(selected)
        Locale.setDefault(effectiveLocale)
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(effectiveLocale)
        config.setLocales(LocaleList(effectiveLocale))
        return baseContext.createConfigurationContext(config)
    }

    fun wrapBaseContext(newBase: Context): Context {
        val saved = loadSelectedLanguage(newBase)
        return createLocalizedContext(newBase, saved)
    }
}
