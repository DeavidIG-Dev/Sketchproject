package com.deavidig.sketch.mod.app

import android.app.Application
import android.content.res.Resources
import com.deavidig.sketch.mod.res.string.ComponentStringBuilder

open class ComponentApplication : Application() {

	private val stringsHost = ComponentStringBuilder.ResourcesHost { onCreateStrings() }

	/**
	 * Declares the strings of the app. Called once, the first time resources are requested: do not use
	 * `getString` or `getResources` inside it.
	 */
	protected open fun onCreateStrings(): ComponentStringBuilder.StringResources? = null

	/** The declared strings, for `strings[R.string.x]`, `strings.format(...)` or to change `forcedLocale`. */
	val strings: ComponentStringBuilder.StringResources?
		get() = stringsHost.strings

	override fun getResources(): Resources = stringsHost.resources(super.getResources())
}