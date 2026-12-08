package com.deavidig.sketch.mod.res.string

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.core.os.ConfigurationCompat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KProperty

/** Keeps a nested block from silently calling functions of an outer one. */
@DslMarker
annotation class ComponentStringDsl

/**
 * Declares translated strings in Kotlin, keyed by the ids of `R.string`, in any language and with regional
 * variants, and makes `context.getString(R.string.x)` return them everywhere (see [ComponentApplication] and
 * [ComponentAppCompatActivity]).
 *
 * Every id still has to exist in `res/values/strings.xml` (an empty `<string name="x"/>` is enough): ids are
 * generated from the XML, this builder only replaces the text.
 *
 * Resolution order for every string, for a device in `es-MX`:
 * 1. `spanish { mexico = ... }` (the exact language + region);
 * 2. `spanish { native = ... }` or `spanish = ...` (the language alone);
 * 3. the top level `native` (the default text of the app);
 * 4. the string of the same id in `res/values`.
 *
 * ### Kotlin
 * ```kotlin
 * fun Language(context: Context) = ComponentStringBuilder.resources(context) {
 *     string(name = R.string.app_name) {
 *         native = "Sketchproject"
 *     }
 *
 *     string(name = R.string.search_project) {
 *         native = "Search Project"
 *         spanish {
 *             native = "Buscar proyecto..."
 *             mexico = "Encontrar proyecto"
 *         }
 *         english = "Search Project"
 *         language("fr", "Chercher un projet")      // any other language
 *         language("pt-BR") {                        // ...or with its own block
 *             native = "Buscar projeto..."
 *         }
 *     }
 *
 *     string(name = R.string.welcome) {
 *         native = "Welcome, %1\$s"
 *         spanish = "Bienvenido, %1\$s"
 *     }
 * }
 *
 * class App : ComponentApplication() {
 *     override fun onCreateStrings() = Language(this)
 * }
 *
 * // Anywhere:
 * context.getString(R.string.search_project)
 * context.getString(R.string.welcome, userName)
 * textView.setText(R.string.app_name)
 * ```
 *
 * @author DeanielIG, DeavidIG
 */
object ComponentStringBuilder {

	/**
	 * Declares the strings with [block] and returns the object that holds and resolves them.
	 *
	 * @param context any context; only its application context is kept.
	 * @param locale language to force; `null` (the default) follows the device.
	 */
	fun resources(
		context: Context,
		locale: Locale? = null,
		block: StringsScope.() -> Unit
	): StringResources {
		val scope = StringsScope().apply(block)
		val appContext = context.applicationContext ?: context
		return StringResources(appContext, scope.entries.toMap()).also { it.forcedLocale = locale }
	}

	/** The preferred [Locale] of the device. */
	fun currentLocale(context: Context): Locale =
		ConfigurationCompat.getLocales(context.resources.configuration).get(0) ?: Locale.getDefault()

	internal fun normalize(tag: String): String = tag.lowercase(Locale.ROOT).replace('_', '-')

	internal class StringEntry(val translations: Map<String, String>, val native: String?)

	/** Property that reads and writes one language (or language + region) of the string being declared. */
	internal class EntryProperty(
		private val translations: MutableMap<String, String>,
		private val key: String
	) {
		operator fun getValue(thisRef: Any?, property: KProperty<*>): String? = translations[key]

		operator fun setValue(thisRef: Any?, property: KProperty<*>, value: String?) {
			if (value == null) translations.remove(key) else translations[key] = value
		}
	}

	/** Content of the `resources { }` block. */
	@ComponentStringDsl
	class StringsScope internal constructor() {

		internal val entries = LinkedHashMap<Int, StringEntry>()

		/**
		 * Declares the texts of one string.
		 *
		 * @param name the id of the string, e.g. `R.string.app_name`.
		 */
		fun string(@StringRes name: Int, block: StringScope.() -> Unit) {
			require(!entries.containsKey(name)) { "String $name is declared twice." }
			entries[name] = StringScope().apply(block).toEntry(name)
		}
	}

	/** The texts of one string, one per language. */
	@ComponentStringDsl
	class StringScope internal constructor() {

		internal val translations = HashMap<String, String>()

		/** The default text: used when there is no translation for the language of the device. */
		var native: String? = null

		/** English as a single text (`en`). */
		var english: String? by EntryProperty(translations, "en")

		/** Spanish as a single text (`es`). */
		var spanish: String? by EntryProperty(translations, "es")

		/** Portuguese as a single text (`pt`). */
		var portuguese: String? by EntryProperty(translations, "pt")

		/** French as a single text (`fr`). */
		var french: String? by EntryProperty(translations, "fr")

		/** German as a single text (`de`). */
		var german: String? by EntryProperty(translations, "de")

		/** Italian as a single text (`it`). */
		var italian: String? by EntryProperty(translations, "it")

		/** Japanese as a single text (`ja`). */
		var japanese: String? by EntryProperty(translations, "ja")

		/** Chinese as a single text (`zh`). */
		var chinese: String? by EntryProperty(translations, "zh")

		/** Korean as a single text (`ko`). */
		var korean: String? by EntryProperty(translations, "ko")

		/** Russian as a single text (`ru`). */
		var russian: String? by EntryProperty(translations, "ru")

		/** Arabic as a single text (`ar`). */
		var arabic: String? by EntryProperty(translations, "ar")

		/** English with regional variants. */
		fun english(block: EnglishScope.() -> Unit) {
			EnglishScope(translations).apply(block)
		}

		/** Spanish with regional variants. */
		fun spanish(block: SpanishScope.() -> Unit) {
			SpanishScope(translations).apply(block)
		}

		/** Portuguese with regional variants. */
		fun portuguese(block: PortugueseScope.() -> Unit) {
			PortugueseScope(translations).apply(block)
		}

		/** French with regional variants. */
		fun french(block: FrenchScope.() -> Unit) {
			FrenchScope(translations).apply(block)
		}

		/** German with regional variants. */
		fun german(block: GermanScope.() -> Unit) {
			GermanScope(translations).apply(block)
		}

		/** Chinese with regional and script variants. */
		fun chinese(block: ChineseScope.() -> Unit) {
			ChineseScope(translations).apply(block)
		}

		/** Italian with regional variants. */
		fun italian(block: LanguageScope.() -> Unit) {
			LanguageScope("it", translations).apply(block)
		}

		/** Japanese with regional variants. */
		fun japanese(block: LanguageScope.() -> Unit) {
			LanguageScope("ja", translations).apply(block)
		}

		/** Korean with regional variants. */
		fun korean(block: LanguageScope.() -> Unit) {
			LanguageScope("ko", translations).apply(block)
		}

		/** Russian with regional variants. */
		fun russian(block: LanguageScope.() -> Unit) {
			LanguageScope("ru", translations).apply(block)
		}

		/** Arabic with regional variants. */
		fun arabic(block: LanguageScope.() -> Unit) {
			LanguageScope("ar", translations).apply(block)
		}

		/** Any language as a single text. [tag] is a BCP 47 tag: `"fr"`, `"pt-BR"`, `"zh-Hant-TW"`. */
		fun language(tag: String, text: String) {
			translations[normalize(tag)] = text
		}

		/** Any language, with its own block. */
		fun language(tag: String, block: LanguageScope.() -> Unit) {
			LanguageScope(tag, translations).apply(block)
		}

		internal fun toEntry(name: Int): StringEntry {
			require(native != null || translations.isNotEmpty()) {
				"String $name needs native or at least one translation."
			}
			return StringEntry(translations.toMap(), native)
		}
	}

	/** The texts of one language: its default one plus its regions. Subclasses add named regions. */
	@ComponentStringDsl
	open class LanguageScope internal constructor(
		language: String,
		internal val translations: MutableMap<String, String>
	) {
		internal val code = normalize(language)

		/** The text for this language when there is none for the region of the device. */
		var native: String? by EntryProperty(translations, code)

		/** A region (or script) of this language that has no named property: `region("CO", "...")`. */
		fun region(regionCode: String, text: String) {
			translations[normalize("$code-$regionCode")] = text
		}

		internal fun regionProperty(regionCode: String) =
			EntryProperty(translations, normalize("$code-$regionCode"))
	}

	/** Regions of English. */
	@ComponentStringDsl
	class EnglishScope internal constructor(translations: MutableMap<String, String>) :
		LanguageScope("en", translations) {
		var unitedStates: String? by regionProperty("US")
		var unitedKingdom: String? by regionProperty("GB")
		var canada: String? by regionProperty("CA")
		var australia: String? by regionProperty("AU")
		var india: String? by regionProperty("IN")
	}

	/** Regions of Spanish. */
	@ComponentStringDsl
	class SpanishScope internal constructor(translations: MutableMap<String, String>) :
		LanguageScope("es", translations) {
		var mexico: String? by regionProperty("MX")
		var spain: String? by regionProperty("ES")
		var argentina: String? by regionProperty("AR")
		var colombia: String? by regionProperty("CO")
		var chile: String? by regionProperty("CL")
		var peru: String? by regionProperty("PE")
		var venezuela: String? by regionProperty("VE")
		var unitedStates: String? by regionProperty("US")
	}

	/** Regions of Portuguese. */
	@ComponentStringDsl
	class PortugueseScope internal constructor(translations: MutableMap<String, String>) :
		LanguageScope("pt", translations) {
		var brazil: String? by regionProperty("BR")
		var portugal: String? by regionProperty("PT")
	}

	/** Regions of French. */
	@ComponentStringDsl
	class FrenchScope internal constructor(translations: MutableMap<String, String>) :
		LanguageScope("fr", translations) {
		var france: String? by regionProperty("FR")
		var canada: String? by regionProperty("CA")
		var belgium: String? by regionProperty("BE")
		var switzerland: String? by regionProperty("CH")
	}

	/** Regions of German. */
	@ComponentStringDsl
	class GermanScope internal constructor(translations: MutableMap<String, String>) :
		LanguageScope("de", translations) {
		var germany: String? by regionProperty("DE")
		var austria: String? by regionProperty("AT")
		var switzerland: String? by regionProperty("CH")
	}

	/** Regions and scripts of Chinese. */
	@ComponentStringDsl
	class ChineseScope internal constructor(translations: MutableMap<String, String>) :
		LanguageScope("zh", translations) {
		var simplified: String? by regionProperty("Hans")
		var traditional: String? by regionProperty("Hant")
		var china: String? by regionProperty("CN")
		var taiwan: String? by regionProperty("TW")
		var hongKong: String? by regionProperty("HK")
	}

	/** Holds the declared strings and resolves them for a [Locale]. Get it from [resources]. */
	class StringResources internal constructor(
		private val context: Context,
		private val entries: Map<Int, StringEntry>
	) {

		/**
		 * Language to force; `null` follows the device. [ComponentApplication] and [ComponentAppCompatActivity]
		 * read it live, so after changing it call `recreate()` on the visible activity.
		 */
		@Volatile
		var forcedLocale: Locale? = null

		/** The language used right now: [forcedLocale] or the device's. */
		val locale: Locale
			get() = forcedLocale ?: currentLocale(context)

		private val candidatesCache = ConcurrentHashMap<Locale, List<String>>()

		/** The text of [id] for [locale]; throws if there is no text for it anywhere. */
		operator fun get(@StringRes id: Int): String = resolve(id, locale) ?: context.getString(id)

		/** Same as [get]: `lang(R.string.app_name)`. */
		operator fun invoke(@StringRes id: Int): String = get(id)

		/** The text of [id] with its `%s`/`%1$s` placeholders replaced by [args]. */
		fun format(@StringRes id: Int, vararg args: Any?): String = get(id).format(locale, *args)

		/** A copy of these strings that is forced to [locale]. */
		fun withLocale(locale: Locale): StringResources =
			StringResources(context, entries).also { it.forcedLocale = locale }

		/** The declared text of [id] for [locale], or `null` if the id was not declared. Never touches resources. */
		internal fun resolve(@StringRes id: Int, locale: Locale): String? {
			val entry = entries[id] ?: return null
			for (tag in candidates(locale)) {
				entry.translations[tag]?.let { return it }
			}
			return entry.native
		}

		private fun candidates(locale: Locale): List<String> = candidatesCache.getOrPut(locale) {
			val language = locale.language
			val script = locale.script
			val country = locale.country
			listOf(
				listOf(language, script, country),
				listOf(language, script),
				listOf(language, country),
				listOf(language)
			)
				.map { parts -> parts.filter { it.isNotEmpty() }.joinToString("-") }
				.filter { it.isNotEmpty() }
				.map(::normalize)
				.distinct()
		}
	}

	/**
	 * The [Resources] that answers `getString`/`getText` with the declared strings and defers to [base]
	 * for everything else.
	 */
	@Suppress("DEPRECATION")
	internal class ComponentResources(
		val base: Resources,
		val table: StringResources
	) : Resources(base.assets, base.displayMetrics, base.configuration) {

		val snapshot = Configuration(base.configuration)

		private fun locale(): Locale =
			table.forcedLocale ?: ConfigurationCompat.getLocales(snapshot).get(0) ?: Locale.getDefault()

		override fun getText(id: Int): CharSequence = table.resolve(id, locale()) ?: super.getText(id)

		override fun getText(id: Int, def: CharSequence?): CharSequence? =
			table.resolve(id, locale()) ?: super.getText(id, def)

		override fun getString(id: Int): String = getText(id).toString()

		override fun getString(id: Int, vararg formatArgs: Any?): String =
			getString(id).format(locale(), *formatArgs)
	}

	/**
	 * Creates the strings once (lazily) and hands out the [Resources] that serve them. Use it from a
	 * `getResources()` override to support any other class that has resources:
	 * ```kotlin
	 * private val host = ComponentStringBuilder.ResourcesHost { (application as? ComponentApplication)?.strings }
	 * override fun getResources(): Resources = host.resources(super.getResources())
	 * ```
	 *
	 * @param create builds the strings; it is called at most once, and `getResources()` must not be needed inside it.
	 */
	class ResourcesHost(private val create: () -> StringResources?) {

		private var table: StringResources? = null
		private var created = false
		private var creating = false
		private var wrapper: ComponentResources? = null

		/** The strings, created on first use; `null` when there are none. */
		val strings: StringResources?
			get() = synchronized(this) {
				if (!created && !creating) {
					creating = true
					try {
						table = create()
					} finally {
						creating = false
					}
					created = true
				}
				table
			}

		/** [base] wrapped so that it serves the strings; [base] itself when there are none. */
		fun resources(base: Resources): Resources = synchronized(this) {
			if (creating) return base
			val current = strings ?: return base
			val cached = wrapper
			if (cached != null &&
				cached.base === base &&
				cached.table === current &&
				cached.snapshot.diff(base.configuration) == 0
			) {
				return cached
			}
			ComponentResources(base, current).also { wrapper = it }
		}
	}
}