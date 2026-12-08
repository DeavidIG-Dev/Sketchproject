package com.deavidig.sketch.mod.app.appcompat

import android.content.res.Resources
import android.view.View
import android.view.ViewGroup
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.get
import androidx.drawerlayout.widget.DrawerLayout
import com.deavidig.sketch.mod.app.ComponentApplication
import com.deavidig.sketch.mod.res.string.ComponentStringBuilder

open class ComponentAppCompatActivity : AppCompatActivity {

	constructor() : super()

	constructor(@LayoutRes contentLayoutId: Int) : super(contentLayoutId)

	private val stringsHost = ComponentStringBuilder.ResourcesHost {
		onCreateStrings() ?: (application as? ComponentApplication)?.strings
	}

	/**
	 * Strings that only this activity uses, in addition to nothing else: when it returns something, it replaces
	 * the ones of the application. `null` (the default) uses the application's. Called once, lazily.
	 */
	protected open fun onCreateStrings(): ComponentStringBuilder.StringResources? = null

	/** The strings in use by this activity. */
	val strings: ComponentStringBuilder.StringResources?
		get() = stringsHost.strings

	override fun getResources(): Resources = stringsHost.resources(super.getResources())
}