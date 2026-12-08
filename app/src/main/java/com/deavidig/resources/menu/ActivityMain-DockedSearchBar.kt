package com.deavidig.resources.menu

import android.content.Context
import android.view.Menu
import com.deavidig.sketch.mod.res.menu.builder.ComponentMenuBuilder
import com.deavidig.sketch.project.R

/**
 * ```xml
 * <menu xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto">
 * 	<item
 * 		android:icon="@drawable/ic_person_off_24"
 * 		android:title="Profile"
 * 		app:showAsAction="always">
 * 		<menu>
 * 			<!-- <item android:title="Change Account" /> -->
 * 			<item android:title="Logout" android:icon="@drawable/ic_logout_24" />
 * 		</menu>
 * 	</item>
 * </menu>
 * ```
 */
fun AvatarMenu(context: Context): Menu = ComponentMenuBuilder.menu(context) {
	item(R.id.profile) {
		icon(R.drawable.ic_person_off_24)
		showAsAction = ComponentMenuBuilder.ShowAsAction.ALWAYS

		menu {
			// item(title = "Change Account")
			item(title = context.getString(R.string.logout)) { icon(R.drawable.ic_logout_24) }
		}
	}
}

/**
 * ```xml
 * <menu xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto">
 * 	<item android:id="@+id/menu_options" android:icon="@drawable/list_sort_descending_24" app:showAsAction="always" />
 * </menu>
 * ```
 */
fun FilterMenu(context: Context): Menu = ComponentMenuBuilder.menu(context) {
	item(R.id.menu_options) {
		icon(R.drawable.list_sort_descending_24)
		showAsAction = ComponentMenuBuilder.ShowAsAction.ALWAYS
	}
}