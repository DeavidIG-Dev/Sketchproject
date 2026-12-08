package com.deavidig.sketch.mod.res.menu.builder

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.MenuItemCompat

/** Keeps a nested block from silently calling functions of an outer one. */
@DslMarker
annotation class ComponentMenuDsl

/**
 * Declares a [Menu] in Kotlin with the same shape as a `res/menu` XML file:
 * `menu { item { } group { item { } } }`, including nested sub menus.
 *
 * ### XML
 * ```xml
 * <menu>
 *     <item android:id="@+id/action_search" android:title="Search"
 *         android:icon="@drawable/ic_search" app:showAsAction="always" />
 *     <group android:id="@+id/group_sort" android:checkableBehavior="single">
 *         <item android:id="@+id/sort_name" android:title="Name" android:checked="true" />
 *         <item android:id="@+id/sort_date" android:title="Date" />
 *     </group>
 * </menu>
 * ```
 *
 * ### Kotlin
 * ```kotlin
 * val menu = ComponentMenuBuilder.menu(context) {
 *     item(R.id.action_search) {
 *         title = "Search"
 *         icon = searchDrawable
 *         showAsAction = ShowAsAction.ALWAYS
 *     }
 *     group(R.id.group_sort, CheckableBehavior.SINGLE) {
 *         item(R.id.sort_name, "Name") { checked = true }
 *         item(R.id.sort_date, "Date")
 *     }
 *     item(R.id.action_more, "More") {
 *         menu {
 *             item(R.id.action_help, "Help")
 *         }
 *     }
 * }
 * searchBar.setPillRightMenu(menu)
 * ```
 *
 * To fill a menu that already exists (a toolbar's, a `PopupMenu`'s...), use [inflate].
 *
 * @author DeanielIG, DeavidIG
 */
object ComponentMenuBuilder {

	/** Equivalent of `app:showAsAction`. */
	enum class ShowAsAction(internal val flag: Int) {
		NEVER(MenuItem.SHOW_AS_ACTION_NEVER),
		IF_ROOM(MenuItem.SHOW_AS_ACTION_IF_ROOM),
		ALWAYS(MenuItem.SHOW_AS_ACTION_ALWAYS)
	}

	/** Equivalent of `android:checkableBehavior`. */
	enum class CheckableBehavior { NONE, ALL, SINGLE }

	/**
	 * Creates a new [Menu] and fills it with [block].
	 *
	 * @param context context used to create the menu and to resolve resources.
	 */
	fun menu(context: Context, block: MenuScope.() -> Unit): Menu {
		val menu = PopupMenu(context, View(context)).menu
		inflate(context, menu, block)
		return menu
	}

	/** Appends the items declared in [block] to an existing [menu]. */
	fun inflate(context: Context, menu: Menu, block: MenuScope.() -> Unit) {
		MenuScope(context).apply(block).applyTo(menu)
	}

	/** Content of a `<menu>` element. */
	@ComponentMenuDsl
	class MenuScope internal constructor(private val context: Context) {

		private val nodes = mutableListOf<(Menu) -> Unit>()

		/**
		 * Declares an `<item>` outside any group.
		 *
		 * @param id item id; give a unique one to every item you need to tell apart.
		 * @param title item title; it can also be set inside [block].
		 */
		fun item(
			id: Int = Menu.NONE,
			title: CharSequence? = null,
			block: ItemScope.() -> Unit = {}
		) {
			val item = ItemScope(context, id, title).apply(block)
			nodes.add { menu -> item.applyChecked(item.addTo(menu, Menu.NONE)) }
		}

		/**
		 * Declares a `<group>`.
		 *
		 * @param id group id; required (non zero) for [CheckableBehavior.SINGLE] to be exclusive.
		 * @param checkableBehavior how the items of the group can be checked.
		 * @param visible `false` hides every item of the group.
		 * @param enabled `false` disables every item of the group.
		 */
		fun group(
			id: Int,
			checkableBehavior: CheckableBehavior = CheckableBehavior.NONE,
			visible: Boolean = true,
			enabled: Boolean = true,
			block: GroupScope.() -> Unit
		) {
			val items = GroupScope(context).apply(block).items
			nodes.add { menu ->
				val added = items.map { it to it.addTo(menu, id) }
				if (checkableBehavior != CheckableBehavior.NONE) {
					menu.setGroupCheckable(id, true, checkableBehavior == CheckableBehavior.SINGLE)
				}
				// Checked state goes last: it only sticks once the item is checkable.
				added.forEach { (scope, item) ->
					scope.applyChecked(item)
					if (!visible) item.isVisible = false
					if (!enabled) item.isEnabled = false
				}
			}
		}

		internal fun applyTo(menu: Menu) {
			nodes.forEach { it(menu) }
		}
	}

	/** Content of a `<group>` element: only items, exactly like in XML. */
	@ComponentMenuDsl
	class GroupScope internal constructor(private val context: Context) {

		internal val items = mutableListOf<ItemScope>()

		/** @see MenuScope.item */
		fun item(
			id: Int = Menu.NONE,
			title: CharSequence? = null,
			block: ItemScope.() -> Unit = {}
		) {
			items.add(ItemScope(context, id, title).apply(block))
		}
	}

	/** Attributes of an `<item>` element. */
	@ComponentMenuDsl
	class ItemScope internal constructor(
		private val context: Context,
		private val id: Int,
		/** `android:title`. */
		var title: CharSequence?
	) {
		/** `android:titleCondensed`. */
		var titleCondensed: CharSequence? = null

		/** `android:icon`, as an instance. */
		var icon: Drawable? = null

		/** `app:iconTint`. */
		var iconTint: ColorStateList? = null

		/** `app:showAsAction`. */
		var showAsAction: ShowAsAction = ShowAsAction.NEVER

		/** The `withText` flag of `app:showAsAction`. */
		var withText: Boolean = false

		/** `android:orderInCategory`. */
		var order: Int = 0

		/** `android:visible`. */
		var visible: Boolean = true

		/** `android:enabled`. */
		var enabled: Boolean = true

		/** `android:checkable`. */
		var checkable: Boolean = false

		/** `android:checked`; needs [checkable] or a checkable group. */
		var checked: Boolean = false

		private var subMenu: MenuScope? = null

		/** `android:title`, from a string resource. */
		fun title(@StringRes resId: Int) {
			title = context.getString(resId)
		}

		/** `android:icon`, from a drawable resource. */
		fun icon(@DrawableRes resId: Int) {
			icon = ContextCompat.getDrawable(context, resId)
		}

		/** A nested `<menu>`: turns this item into a sub menu. */
		fun menu(block: MenuScope.() -> Unit) {
			subMenu = MenuScope(context).apply(block)
		}

		internal fun addTo(menu: Menu, groupId: Int): MenuItem {
			val child = subMenu
			val item = if (child == null) {
				menu.add(groupId, id, order, title ?: "")
			} else {
				val created = menu.addSubMenu(groupId, id, order, title ?: "")
				child.applyTo(created)
				created.item
			}
			titleCondensed?.let { item.titleCondensed = it }
			icon?.let { item.icon = it }
			iconTint?.let { MenuItemCompat.setIconTintList(item, it) }
			val textFlag = if (withText) MenuItem.SHOW_AS_ACTION_WITH_TEXT else 0
			item.setShowAsAction(showAsAction.flag or textFlag)
			// Only ever switched on: menu hosts such as NavigationBarView make items checkable on their own.
			if (checkable) item.isCheckable = true
			item.isVisible = visible
			item.isEnabled = enabled
			return item
		}

		internal fun applyChecked(item: MenuItem) {
			if (checked) item.isChecked = true
		}
	}
}