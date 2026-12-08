package com.deavidig.resources.menu

import android.content.Context
import com.deavidig.sketch.mod.res.menu.builder.ComponentMenuBuilder
import com.deavidig.sketch.project.R

/**
 * ```xml
 * <menu xmlns:android="http://schemas.android.com/apk/res/android"
 * 	xmlns:app="http://schemas.android.com/apk/res-auto">
 * 	<item
 * 		android:id="@+id/menu_restore"
 * 		android:title="Restore"
 * 		android:titleCondensed="Recover Project"
 * 		android:icon="@drawable/ic_settings_backup_restore_24"
 * 		app:showAsAction="always" />
 *
 * 	<item
 * 		android:id="@id/menu_add"
 * 		android:title="Create"
 * 		android:titleCondensed="New Project"
 * 		android:icon="@drawable/ic_add_24"
 * 		app:showAsAction="always" />
 * </menu>
 * ```
 */
fun FloatingActionMenu(context: Context) = ComponentMenuBuilder.menu(context) {
	item(id = R.id.menu_restore, title = context.getString(R.string.restore)) {
		titleCondensed = "Recover Project"
		icon(R.drawable.ic_settings_backup_restore_24)
		showAsAction = ComponentMenuBuilder.ShowAsAction.ALWAYS
	}

	item(id = R.id.menu_create, title = context.getString(R.string.create)) {
		titleCondensed = "New Project"
		icon(R.drawable.ic_add_24)
		showAsAction = ComponentMenuBuilder.ShowAsAction.ALWAYS
	}
}