package com.deavidig.resources.menu

import android.content.Context
import com.deavidig.sketch.mod.res.menu.builder.ComponentMenuBuilder
import com.deavidig.sketch.project.R
import com.google.android.material.navigation.NavigationView

/**
 * ```xml
 * <menu xmlns:android="http://schemas.android.com/apk/res/android">
 *
 * 	<item>
 * 		<menu />
 * 	</item>
 *
 * 	<item android:title="Options">
 * 		<menu>
 * 			<item
 * 				android:id="@+id/changelog"
 * 				android:title="Changelog"
 * 				android:icon="@drawable/ic_history_24" />
 * 			<item
 * 				android:id="@+id/settings"
 * 				android:title="Settings"
 * 				android:icon="@drawable/ic_setting_bolt_24" />
 * 			<item
 * 				android:id="@+id/application_information"
 * 				android:title="Application Information"
 * 				android:icon="@drawable/ic_android_24" />
 * 		</menu>
 * 	</item>
 *
 * 	<item android:title="Related Links">
 * 		<menu>
 * 			<item
 * 				android:id="@+id/discord"
 * 				android:title="Discord"
 * 				android:icon="@drawable/ic_discord_24" />
 * 			<item
 * 				android:id="@+id/github"
 * 				android:title="Github"
 * 				android:icon="@drawable/ic_github_24" />
 * 		</menu>
 * 	</item>
 *
 * 	<item android:title="Legal">
 * 		<menu>
 * 			<item
 * 				android:title="Licence"
 * 				android:icon="@drawable/ic_legal_24" />
 * 			<item
 * 				android:title="Credits"
 * 				android:icon="@drawable/ic_copyright_24" />
 * 		</menu>
 * 	</item>
 *
 * </menu>
 * ```
 */
fun NavigationMenu(context: Context, view: NavigationView) = ComponentMenuBuilder.inflate(context, view.menu) {
	item { menu {  } }

	item(title = context.getString(R.string.options)) {
		menu {
			item(id = R.id.changelog, title = context.getString(R.string.changelog)) { icon(R.drawable.ic_history_24) }
			item(id = R.id.settings, title = context.getString(R.string.settings)) { icon(R.drawable.ic_setting_bolt_24) }
			item(id = R.id.application_information, title = context.getString(R.string.application_information)) { icon(R.drawable.ic_android_24) }
		}
	}

	item(title = context.getString(R.string.related_links)) {
		menu {
			item(id = R.id.discord, title = "Discord" /* context.getString(R.string.discord) */) { icon(R.drawable.ic_discord_24) }
			item(id = R.id.github, title = "Github" /* context.getString(R.string.github) */) { icon(R.drawable.ic_github_24) }
		}
	}

	item(title = "Legal" /* context.getString(R.string.legal) */) {
		menu {
			item(title = context.getString(R.string.licence)) { icon(R.drawable.ic_legal_24) }
			item(title = context.getString(R.string.credits)) { icon(R.drawable.ic_copyright_24) }
		}
	}
}