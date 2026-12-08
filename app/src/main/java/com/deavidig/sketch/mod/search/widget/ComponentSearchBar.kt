package com.deavidig.sketch.mod.search.widget

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.TypedArray
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.Parcel
import android.os.Parcelable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.MenuRes
import androidx.annotation.Px
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.TextViewCompat
import com.deavidig.sketch.project.R
import com.google.android.material.appbar.AppBarLayout
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Adds an item to this [Menu] in a single call.
 *
 * @param itemId unique id of the item.
 * @param title item title, also used as tooltip and content description.
 * @param icon item icon, or `null` for a text button.
 * @param showAsAction one of the `MenuItem.SHOW_AS_ACTION_*` flags; overflow by default.
 */
fun Menu.addItem(
	itemId: Int,
	title: CharSequence,
	showAsAction: Int = MenuItem.SHOW_AS_ACTION_NEVER
): MenuItem {
	val item = add(Menu.NONE, itemId, Menu.NONE, title)
	item.setShowAsAction(showAsAction)
	return item
}

/**
 * A custom Material Design 3 **SearchBar** built from scratch on top of
 * [ViewGroup] -exactly the same philosophy as `ComponentToolbar`- with four
 * menu *positions* instead of the usual two, each one with its own INACTIVE
 * and ACTIVE variant -**eight menus** in total, see [MenuSide]:
 *
 * - **Outer left menu** / **outer right menu**: rendered OUTSIDE the rounded
 *   pill, framing it -the same mechanics `ComponentToolbar` already has
 *   (showAsAction/overflow/reactive items/selection lifecycle), just reused
 *   here for two extra slots.
 * - **Pill left menu** / **pill right menu**: rendered INSIDE the pill,
 *   leading and trailing the query field respectively -the "avatar / quick
 *   actions" row a real M3 SearchBar shows on its edges. Both share 100% of
 *   the outer menus' engine (see [MenuSideState]); only the container each
 *   one lives in changes.
 *
 * On top of that:
 * - **Navigation icon** (outer, outside the pill) and **Search navigation
 *   icon** (inner, leading icon INSIDE the pill) are fully independent:
 *   separate drawables, separate tints, separate click/long-click listeners.
 * - The pill has two mutually-exclusive, toggleable contents -see
 *   [setSearchActive]: **inactive** (the default) shows the **title/
 *   subtitle** heading centered in the pill, with the query field hidden;
 *   **active** hides title/subtitle and shows the query field instead,
 *   focused and ready to type. Tapping the search navigation icon toggles
 *   between the two, which is also what swaps its own drawable between
 *   [setSearchNavigationIcon] (a magnifier by default, inactive) and
 *   [setSearchNavigationActiveIcon] (a back arrow by default, active) -so
 *   tapping it again while active deactivates the search field.
 * - Optional **title/subtitle**, laid out INSIDE the pill, with the same
 *   per-line [HorizontalAlignment] `ComponentToolbar` offers.
 * - Optional **clear ("x") icon**, auto-shown inside the pill only while
 *   there is query text, positioned right before the pill right menu.
 *
 * ### Inactive / active menus
 * Every position owns TWO independent menus: the one inflated through the
 * regular `inflate*Menu` functions is shown while the search is INACTIVE
 * (title/subtitle heading), and its `*Active` twin is shown while it is
 * ACTIVE (query field open). What the ACTIVE side shows is an [ActiveMenuMode]
 * per position: [ActiveMenuMode.NONE] (default, the slot goes empty),
 * [ActiveMenuMode.RECYCLE] (keeps the INACTIVE menu as is) or
 * [ActiveMenuMode.CUSTOM] (its own `*Active` menu -picked automatically as soon
 * as one is inflated). In XML: `app:pillMenuLeftActive="recycle"`, `"none"` or a
 * `@menu/...`. The two menus of a position share one physical slot; toggling
 * [setSearchActive] swaps its content in three steps: the old menus fade out,
 * the layout then resizes -the pill grows or shrinks to the width the new
 * menus need- while they are gone, and the new menus fade in -see
 * [setMenuTransitionEnabled]. The inner search navigation icon can swap with its
 * own animation on that same timeline: `app:navigationTransition="true"` (off by
 * default) -see [setNavigationTransitionEnabled]. Each menu keeps its own
 * items, listeners, selection and overflow icon. To react to both states from
 * ONE place use [OnItemMenuClickedListener] / [OnItemMenuSelectionChangedListener],
 * which report separate `...Active...` and `...Inactive...` callbacks.
 *
 * ### CoordinatorLayout behavior
 * The bar implements [CoordinatorLayout.AttachedBehavior]: as a DIRECT child
 * of a [CoordinatorLayout] it receives [HideOnScrollBehavior] on its own (no
 * `app:layout_behavior` needed), which slides it out of view while the user
 * scrolls down and back in on any scroll up. Opt-in through
 * `app:enableHideOnScroll="true"` / [setEnableHideOnScroll]; it never hides
 * while the search is ACTIVE. Inside an `AppBarLayout` nothing changes: the
 * `AppBarLayout` keeps resolving scrolling through its `scrollFlags`.
 *
 * ### Internal structure
 * Unlike `ComponentToolbar` (every child manually positioned in
 * [onLayout]), the pill itself is a plain [LinearLayout] -there is no
 * value in hand-rolling horizontal flex math a `LinearLayout` already does
 * correctly for a single row of icon/content/icon. The title/subtitle pair
 * and the query field are stacked vertically inside their own flexible
 * [LinearLayout] cell of that row (`pillContentContainer`), so the pill
 * grows taller automatically whenever a title or subtitle is set. This
 * class still manually lays out the OUTER row (navigation icon, outer
 * menus, the pill as one flexible block), the same way `ComponentToolbar`
 * does.
 *
 * ### Basic usage (XML)
 * ```xml
 * <com.google.android.material.appbar.AppBarLayout
 *     android:layout_width="match_parent"
 *     android:layout_height="wrap_content">
 *
 *     <com.deavidig.mod.deanielig.search.widget.ComponentSearchBar
 *         android:id="@+id/searchBar"
 *         android:layout_width="match_parent"
 *         android:layout_height="wrap_content"
 *         app:layout_scrollFlags="scroll|enterAlways"
 *         app:title="Inbox"
 *         app:subtitle="3 new messages"
 *         app:queryHint="Type here to Search Project"
 *         app:navigationIcon="@drawable/ic_menu_hamburger_24"
 *         app:searchNavigationIcon="@drawable/ic_search_24"
 *         app:searchNavigationActiveIcon="@drawable/ic_arrow_back_24"
 *         app:pillMenuLeft="@menu/menu_search_pill_left"
 *         app:pillMenuRight="@menu/menu_search_pill_right"
 *         app:rightMenu="@menu/menu_search_outer_right"
 *         app:leftMenuActive="@menu/menu_search_outer_left_active"
 *         app:rightMenuActive="@menu/menu_search_outer_right_active"
 *         app:pillMenuLeftActive="@menu/menu_search_pill_left_active"
 *         app:pillMenuRightActive="@menu/menu_search_pill_right_active" />
 *
 * </com.google.android.material.appbar.AppBarLayout>
 * ```
 * (requires declaring the `ComponentSearchBar` styleable from
 * `attrs_component_toolbar.xml` under `res/values/` of your module.)
 *
 * ### Basic usage (Kotlin)
 * ```kotlin
 * searchBar.setOnQueryTextChangeListener { text -> adapter.filter(text) }
 * searchBar.setOnQueryTextSubmitListener { text -> search(text); true }
 *
 * searchBar.inflatePillRightMenu(R.menu.menu_search_pill_right)
 * searchBar.setOnPillRightItemMenuClickListener { item ->
 *     if (item.itemId == R.id.action_avatar) openProfile()
 * }
 *
 * searchBar.setSearchNavigationOnClickListener { searchBar.clearQuery() }
 *
 * // Menus shown only while the query field is ACTIVE
 * searchBar.inflatePillRightActiveMenu(R.menu.menu_search_pill_right_active)
 * searchBar.setOnPillRightActiveItemMenuClickListener { item -> onActiveAction(item) }
 *
 * // ...or one listener that tells both states apart
 * searchBar.setOnItemMenuClickedListener(object : ComponentSearchBar.OnItemMenuClickedListener {
 *     override fun onItemMenuActiveClicked(menu: MenuItem) { ... }
 *     override fun onItemMenuInactiveClicked(menu: MenuItem) { ... }
 * })
 * ```
 *
 * ### Code only (no XML at all)
 * ```kotlin
 * val searchBar = ComponentSearchBar(context).apply {
 *     id = R.id.search_bar // needed for state saving
 *     setTitle("Inbox")
 *     setNavigationIcon(hamburgerDrawable)
 *     setSearchNavigationActiveIcon(backDrawable)
 *     setMenu(ComponentSearchBar.MenuSide.PILL_RIGHT) {
 *         addItem(R.id.action_avatar, "Profile", avatarDrawable, MenuItem.SHOW_AS_ACTION_ALWAYS)
 *     }
 *     setActiveMenuMode(ComponentSearchBar.MenuSide.PILL_LEFT, ComponentSearchBar.ActiveMenuMode.RECYCLE)
 *     setEnableHideOnScroll(true)
 * }
 * searchBar.attachToAppBarLayout(appBarLayout)
 * ```
 *
 * @constructor Sets up every internal child (title/subtitle and query field
 *   inside the pill, outer navigation icon, both outer menus, the pill with
 *   its inner navigation icon/clear icon/pill left menu/pill right menu),
 *   applies the Material 3 theme defaults, and finally parses [attrs]/
 *   [defStyleAttr] so any explicit XML attribute overrides those defaults.
 * @param context source context used to inflate drawables, resolve theme
 *   attributes and build child views.
 * @param attrs XML attributes for the component; see the
 *   `ComponentSearchBar` styleable in `attrs_component_toolbar.xml`.
 * @param defStyleAttr default style attribute resolved from the theme when
 *   an attribute isn't explicitly set in [attrs].
 *
 * @author DeanielIG, DeavidIG
 */
class ComponentSearchBar @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0
) : ViewGroup(context, attrs, defStyleAttr), CoordinatorLayout.AttachedBehavior {

	companion object {
		private const val NO_ITEM_ID = Menu.NONE
		private const val DISABLED_ALPHA = 0.38f
		private const val ENABLED_ALPHA = 1f
		private const val NO_WIDTH_OVERRIDE = -1
		private const val ACTIVE_MENU_ATTR_RECYCLE = 1
		private const val MENU_TRANSITION_MS = 400L

		// Fractions of the run: [0, FADE_OUT_END] old menus fade out, [FADE_OUT_END, RESIZE_END] the layout
		// resizes while they are gone, [RESIZE_END, 1] the new menus fade in.
		private const val MENU_FADE_OUT_END = 0.25f
		private const val MENU_RESIZE_END = 0.65f

		// Navigation transition: the search navigation icon shrinks while it fades out, is swapped, and grows back as it fades in.
		private const val NAVIGATION_TRANSITION_MIN_SCALE = 0.6f
	}

	/** Horizontal alignment available for the title and the subtitle, each configurable independently. */
	enum class HorizontalAlignment { START, CENTER, END }

	/**
	 * Identifies which of the eight menus a call refers to -see the class KDoc.
	 * The first four are shown while the search is INACTIVE (the default state,
	 * so every pre-existing call keeps working untouched); the `*_ACTIVE`
	 * twins are shown while it is ACTIVE.
	 */
	enum class MenuSide {
		LEFT, RIGHT, PILL_LEFT, PILL_RIGHT,
		LEFT_ACTIVE, RIGHT_ACTIVE, PILL_LEFT_ACTIVE, PILL_RIGHT_ACTIVE
	}

	/**
	 * What a menu position shows while the search is ACTIVE -see [setActiveMenuMode]:
	 * - [NONE] (default): nothing, the slot is empty while the query field is open.
	 * - [RECYCLE]: keeps showing the position's INACTIVE menu, untouched (same
	 *   views, same listeners, same selection).
	 * - [CUSTOM]: shows the position's own `*_ACTIVE` menu. Picked automatically
	 *   whenever a menu is inflated into an ACTIVE [MenuSide].
	 */
	enum class ActiveMenuMode { NONE, RECYCLE, CUSTOM }


	/** Invoked when the OUTER navigation icon (outside the pill) is tapped. */
	fun interface OnNavigationClickListener {
		fun onNavigationClick(view: View)
	}

	/** Long-press variant of [OnNavigationClickListener]. Return `true` if the event was consumed. */
	fun interface OnNavigationLongClickListener {
		fun onNavigationLongClick(view: View): Boolean
	}

	/** Invoked when the INNER search navigation icon (leading icon inside the pill) is tapped. Independent from [OnNavigationClickListener]. */
	fun interface OnSearchNavigationClickListener {
		fun onSearchNavigationClick(view: View)
	}

	/** Long-press variant of [OnSearchNavigationClickListener]. Return `true` if the event was consumed. */
	fun interface OnSearchNavigationLongClickListener {
		fun onSearchNavigationLongClick(view: View): Boolean
	}

	/** Invoked whenever [setSearchActive] actually changes state -see [setOnSearchActiveChangeListener]. */
	fun interface OnSearchActiveChangeListener {
		fun onSearchActiveChange(active: Boolean)
	}

	/** Invoked on every keystroke of the query field. */
	fun interface OnQueryTextChangeListener {
		fun onQueryTextChange(text: CharSequence)
	}

	/** Invoked when the query is submitted (IME "search" action or the hardware Enter key). Return `true` if handled. */
	fun interface OnQueryTextSubmitListener {
		fun onQueryTextSubmit(text: CharSequence): Boolean
	}

	/** Notifies a click on a specific item of one of the three menus (whether it was visible or inside the overflow). */
	fun interface OnItemMenuClickListener {
		fun onMenuItemClicked(item: MenuItem)
	}

	/** Long-press variant of [OnItemMenuClickListener]. Does not affect the item's "checked" state. */
	fun interface OnItemMenuLongClickListener {
		fun onMenuItemLongClicked(item: MenuItem): Boolean
	}

	/**
	 * `BottomNavigationView`-style selection lifecycle for the items of a
	 * menu: selecting a new item, deselecting the previous one, or tapping
	 * the one that was already selected again (reselect).
	 */
	interface OnItemMenuChangedListener {
		fun onMenuSelect(item: MenuItem)
		fun onMenuUnselect(item: MenuItem)
		fun onMenuReselect(item: MenuItem)
	}

	/** Same lifecycle as [OnItemMenuChangedListener], but as an independent channel driven by long-press. */
	interface OnItemMenuLongChangedListener {
		fun onMenuLongSelect(item: MenuItem)
		fun onMenuLongUnselect(item: MenuItem)
		fun onMenuLongReselect(item: MenuItem)
	}

	/**
	 * Click listener that tells apart taps made while the search is INACTIVE from
	 * those made while it is ACTIVE, so ONE object covers both states of a menu
	 * position -see [setOnItemMenuClickedListener]. Every callback has an empty
	 * default body: override only the state(s) you care about.
	 *
	 * "Active"/"Inactive" is the search state WHEN the tap happened, not which
	 * menu owns the item: a position set to [ActiveMenuMode.RECYCLE] keeps
	 * showing its INACTIVE items while the field is open, and their taps are
	 * reported as Active. The per-menu listeners
	 * ([OnItemMenuClickListener]) keep working as before and are unaffected.
	 */
	interface OnItemMenuClickedListener {
		fun onItemMenuInactiveClicked(menu: MenuItem) {}
		fun onItemMenuActiveClicked(menu: MenuItem) {}
	}

	/**
	 * [OnItemMenuChangedListener]'s select / unselect / reselect lifecycle, split
	 * by search state exactly like [OnItemMenuClickedListener] -same meaning of
	 * Active/Inactive, same empty defaults -see [setOnItemMenuSelectionChangedListener].
	 */
	interface OnItemMenuSelectionChangedListener {
		fun onItemMenuInactiveSelect(menu: MenuItem) {}
		fun onItemMenuInactiveUnselect(menu: MenuItem) {}
		fun onItemMenuInactiveReselect(menu: MenuItem) {}
		fun onItemMenuActiveSelect(menu: MenuItem) {}
		fun onItemMenuActiveUnselect(menu: MenuItem) {}
		fun onItemMenuActiveReselect(menu: MenuItem) {}
	}


	// region Views -------------------------------------------------------

	/** Title/subtitle now live INSIDE the pill -stacked above the query field, see [pillContentContainer]. */
	private val titleView: AppCompatTextView = AppCompatTextView(context)
	private val subtitleView: AppCompatTextView = AppCompatTextView(context)

	private val navigationIconView: AppCompatImageButton = AppCompatImageButton(context)
	private val leftMenuView: MenuSlotLayout = MenuSlotLayout(context)
	private val rightMenuView: MenuSlotLayout = MenuSlotLayout(context)
	private val leftOverflowButton: AppCompatImageButton = AppCompatImageButton(context)
	private val rightOverflowButton: AppCompatImageButton = AppCompatImageButton(context)

	/** The rounded "pill" -a plain LinearLayout; see the class KDoc for why. */
	private val pillContainer: LinearLayout = LinearLayout(context)
	private val pillMenuLeftView: MenuSlotLayout = MenuSlotLayout(context)
	private val pillMenuLeftOverflowButton: AppCompatImageButton = AppCompatImageButton(context)
	private val searchNavigationIconView: AppCompatImageButton = AppCompatImageButton(context)

	/** Vertical cell of [pillContainer] holding [titleView]/[subtitleView] stacked above [queryEditText]; grows the pill's height on its own. */
	private val pillContentContainer: LinearLayout = LinearLayout(context)
	private val queryEditText: AppCompatEditText = AppCompatEditText(context)
	private val clearIconView: AppCompatImageButton = AppCompatImageButton(context)
	private val pillMenuRightView: MenuSlotLayout = MenuSlotLayout(context)
	private val pillMenuRightOverflowButton: AppCompatImageButton = AppCompatImageButton(context)

	/** Overflow buttons of the four ACTIVE-state menus -each ACTIVE menu keeps its own, independent from its INACTIVE twin's. */
	private val leftActiveOverflowButton: AppCompatImageButton = AppCompatImageButton(context)
	private val rightActiveOverflowButton: AppCompatImageButton = AppCompatImageButton(context)
	private val pillMenuLeftActiveOverflowButton: AppCompatImageButton =
		AppCompatImageButton(context)
	private val pillMenuRightActiveOverflowButton: AppCompatImageButton =
		AppCompatImageButton(context)

	// endregion


	// region Menu engine (shared by LEFT / RIGHT / PILL_LEFT / PILL_RIGHT) --

	/** [view] is either an AppCompatImageButton (item with an icon) or a text AppCompatButton (item without one). */
	private data class MenuButtonEntry(val item: MenuItem, val view: View)

	/**
	 * Everything a single menu slot needs to operate, grouped so the click/
	 * overflow/reactivity engine below can be written ONCE and reused by
	 * all eight menus -LEFT and RIGHT (outer, framing the pill) and
	 * PILL_LEFT/PILL_RIGHT (leading/trailing, inside the pill), each in its
	 * INACTIVE and its ACTIVE variant- instead of octuplicating every
	 * function. The INACTIVE and ACTIVE menus of one position share the same
	 * [container]; [activeMode] says which search state this one belongs to,
	 * and only the one the slot is displaying right now -see
	 * [displayedStateOf]- may touch the container.
	 */
	private class MenuSideState(
		val container: LinearLayout,
		val overflowButton: AppCompatImageButton,
		val activeMode: Boolean
	) {
		/** Only meaningful on ACTIVE states: what this position shows while the search is ACTIVE. */
		var menuMode: ActiveMenuMode = ActiveMenuMode.NONE
		var menu: Menu? = null
		/** Overflow icon supplied by the caller; `null` means the hand-drawn three dots. */
		var customOverflowIcon: Drawable? = null
		var entries: List<MenuButtonEntry> = emptyList()
		val forcedOverflowIds = mutableSetOf<Int>()
		var selectedItemId: Int = NO_ITEM_ID
		var longSelectedItemId: Int = NO_ITEM_ID
		var overflowPopup: PopupMenu? = null

		var clickListener: OnItemMenuClickListener? = null
		var longClickListener: OnItemMenuLongClickListener? = null
		var changedListener: OnItemMenuChangedListener? = null
		var longChangedListener: OnItemMenuLongChangedListener? = null
	}

	// INACTIVE-state menus (the original four).
	private val leftState = MenuSideState(leftMenuView, leftOverflowButton, activeMode = false)
	private val rightState = MenuSideState(rightMenuView, rightOverflowButton, activeMode = false)
	private val pillLeftState =
		MenuSideState(pillMenuLeftView, pillMenuLeftOverflowButton, activeMode = false)
	private val pillRightState =
		MenuSideState(pillMenuRightView, pillMenuRightOverflowButton, activeMode = false)

	// ACTIVE-state twins: same container as their INACTIVE counterpart, own overflow button.
	private val leftActiveState =
		MenuSideState(leftMenuView, leftActiveOverflowButton, activeMode = true)
	private val rightActiveState =
		MenuSideState(rightMenuView, rightActiveOverflowButton, activeMode = true)
	private val pillLeftActiveState =
		MenuSideState(pillMenuLeftView, pillMenuLeftActiveOverflowButton, activeMode = true)
	private val pillRightActiveState =
		MenuSideState(pillMenuRightView, pillMenuRightActiveOverflowButton, activeMode = true)

	private val allMenuStates = listOf(
		leftState, rightState, pillLeftState, pillRightState,
		leftActiveState, rightActiveState, pillLeftActiveState, pillRightActiveState
	)

	/** One physical menu slot: its container plus the INACTIVE menu and the ACTIVE twin that can feed it. */
	private class MenuSlot(
		val view: MenuSlotLayout,
		val inactive: MenuSideState,
		val active: MenuSideState
	) {
		// Position-wide listeners: they see the clicks of BOTH menus of the slot -see dispatchClicked.
		var clickedListener: OnItemMenuClickedListener? = null
		var selectionChangedListener: OnItemMenuSelectionChangedListener? = null
	}

	private val menuSlots = listOf(
		MenuSlot(leftMenuView, leftState, leftActiveState),
		MenuSlot(rightMenuView, rightState, rightActiveState),
		MenuSlot(pillMenuLeftView, pillLeftState, pillLeftActiveState),
		MenuSlot(pillMenuRightView, pillRightState, pillRightActiveState)
	)

	// Declared BEFORE `init` on purpose -see hideOnScrollEnabled.
	private var menuTransitionEnabled: Boolean = true
	private var menuTransition: ValueAnimator? = null

	// Same reason as above: set from XML inside init.
	private var navigationTransitionEnabled: Boolean = false
	private var navigationTransition: ValueAnimator? = null

	private fun stateFor(side: MenuSide): MenuSideState = when (side) {
		MenuSide.LEFT -> leftState
		MenuSide.RIGHT -> rightState
		MenuSide.PILL_LEFT -> pillLeftState
		MenuSide.PILL_RIGHT -> pillRightState
		MenuSide.LEFT_ACTIVE -> leftActiveState
		MenuSide.RIGHT_ACTIVE -> rightActiveState
		MenuSide.PILL_LEFT_ACTIVE -> pillLeftActiveState
		MenuSide.PILL_RIGHT_ACTIVE -> pillRightActiveState
	}

	/** Tint applied to ALL item icons (all eight menus) and all overflow buttons; `null` keeps each drawable's own color. */
	private var menuIconTint: Int? = null

	// endregion


	private var onNavigationClickListener: OnNavigationClickListener? = null
	private var onNavigationLongClickListener: OnNavigationLongClickListener? = null
	private var onSearchNavigationClickListener: OnSearchNavigationClickListener? = null
	private var onSearchNavigationLongClickListener: OnSearchNavigationLongClickListener? = null
	private var onSearchActiveChangeListener: OnSearchActiveChangeListener? = null
	private var onQueryTextChangeListener: OnQueryTextChangeListener? = null
	private var onQueryTextSubmitListener: OnQueryTextSubmitListener? = null


	private val iconTouchTargetSize: Int = dpToPx(48)
	private val iconDrawablePadding: Int = dpToPx(12)
	private val rippleInset: Int = dpToPx(6)
	private val menuItemSpacing: Int = dpToPx(4)
	private val searchBarHeight: Int = dpToPx(56)
	private val minPillReserve: Int = dpToPx(120)
	private val titleBlockMarginBottom: Int = dpToPx(8)
	private val pillHorizontalPadding: Int = dpToPx(4)

	private var contentInsetStart: Int = dpToPx(0)
	private var contentInsetEnd: Int = dpToPx(0)

	private var titleAlignment: HorizontalAlignment = HorizontalAlignment.START
	private var subtitleAlignment: HorizontalAlignment = HorizontalAlignment.START

	private var pillBackgroundColor: Int? = null
	private var pillCornerRadius: Float? = null
	private var pillElevation: Float = dpToPx(2).toFloat()
	private var clearIconEnabled: Boolean = true

	// Declared BEFORE `init` on purpose: `init` may call setEnableHideOnScroll() through
	// the XML attributes, and an initializer placed after it would silently reset it.
	private var hideOnScrollEnabled: Boolean = false
	private var hiddenByScroll: Boolean = false

	init {
		clipToPadding = false
		clipChildren = false
		minimumHeight = searchBarHeight

		setupTitleView()
		setupSubtitleView()
		setupNavigationIconView()
		setupMenuContainer(leftMenuView)
		setupMenuContainer(rightMenuView)
		setupMenuContainer(pillMenuLeftView)
		setupMenuContainer(pillMenuRightView)
		setupOverflowButton(leftOverflowButton)
		setupOverflowButton(rightOverflowButton)
		setupOverflowButton(pillMenuLeftOverflowButton)
		setupOverflowButton(pillMenuRightOverflowButton)
		setupOverflowButton(leftActiveOverflowButton)
		setupOverflowButton(rightActiveOverflowButton)
		setupOverflowButton(pillMenuLeftActiveOverflowButton)
		setupOverflowButton(pillMenuRightActiveOverflowButton)
		setupSearchNavigationIconView()
		setupQueryEditText()
		setupClearIconView()
		setupPillContentContainer()
		setupPillContainer()

		addView(navigationIconView)
		addView(leftMenuView)
		addView(pillContainer)
		addView(rightMenuView)

		navigationIconView.isClickable = false
		navigationIconView.isLongClickable = false
		navigationIconView.visibility = GONE

		updateTitleSubtitleVisibility()

		// Order matters: Material 3 theme defaults first, then any explicit
		// XML attributes -so XML always wins over the default, never the
		// other way around.
		applyMaterial3Defaults()
		attrs?.let { applyXmlAttributes(it, defStyleAttr) }
	}


	// region Child setup ---------------------------------------------------

	/** [titleView] lives inside [pillContentContainer], stacked above [subtitleView] and [queryEditText]. */
	private fun setupTitleView() {
		titleView.setSingleLine(true)
		titleView.ellipsize = TextUtils.TruncateAt.END
		titleView.gravity = Gravity.START or Gravity.CENTER_VERTICAL
		titleView.layoutParams = LinearLayout.LayoutParams(
			LinearLayout.LayoutParams.MATCH_PARENT,
			LinearLayout.LayoutParams.WRAP_CONTENT
		)
	}

	/**
	 * [subtitleView] lives inside [pillContentContainer], between [titleView]
	 * and [queryEditText]. Carries [titleBlockMarginBottom] as its own
	 * bottom margin -a GONE view never contributes margin, so this is a
	 * no-op whenever there's no subtitle to separate from the query field.
	 */
	private fun setupSubtitleView() {
		subtitleView.setSingleLine(true)
		subtitleView.ellipsize = TextUtils.TruncateAt.END
		subtitleView.gravity = Gravity.START or Gravity.CENTER_VERTICAL
		subtitleView.layoutParams = LinearLayout.LayoutParams(
			LinearLayout.LayoutParams.MATCH_PARENT,
			LinearLayout.LayoutParams.WRAP_CONTENT
		).apply {
			bottomMargin = titleBlockMarginBottom
		}
	}

	private fun setupNavigationIconView() {
		navigationIconView.scaleType = ImageView.ScaleType.CENTER_INSIDE
		navigationIconView.background = createCompactRipple()
		navigationIconView.setPadding(
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding
		)
		navigationIconView.setOnClickListener { view ->
			onNavigationClickListener?.onNavigationClick(
				view
			)
		}
		navigationIconView.setOnLongClickListener { view ->
			onNavigationLongClickListener?.onNavigationLongClick(
				view
			) ?: false
		}
	}

	private fun setupMenuContainer(container: LinearLayout) {
		container.orientation = LinearLayout.HORIZONTAL
		container.gravity = Gravity.CENTER_VERTICAL
	}

	private fun setupOverflowButton(button: AppCompatImageButton) {
		button.scaleType = ImageView.ScaleType.CENTER_INSIDE
		button.background = createCompactRipple()
		button.setPadding(
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding
		)
		button.setImageDrawable(ThreeDotsDrawable(resolveDefaultIconTintColor()))
		button.contentDescription = "More options"
		button.layoutParams = LinearLayout.LayoutParams(iconTouchTargetSize, iconTouchTargetSize)
	}

	/**
	 * Whether the pill is showing the query field ([true], "active") or the
	 * title/subtitle heading ([false], "inactive", the default). Drives
	 * [titleView]/[subtitleView] vs [queryEditText] visibility and which of
	 * [searchInactiveIcon]/[searchActiveIcon] the search navigation icon
	 * shows -see [setSearchActive].
	 */
	private var searchActive: Boolean = false

	/** Icon shown while INACTIVE -defaults to a hand-drawn magnifier. `null` means "use the default". See [setSearchNavigationIcon]. */
	private var searchInactiveIcon: Drawable? = null

	/** Icon shown while ACTIVE -defaults to a hand-drawn back arrow. `null` means "use the default". See [setSearchNavigationActiveIcon]. */
	private var searchActiveIcon: Drawable? = null

	/**
	 * The leading icon INSIDE the pill, always visible per the M3 spec.
	 * Tapping it toggles [searchActive] -see [setSearchActive]- which is
	 * what swaps its own drawable between [searchInactiveIcon] (magnifier)
	 * and [searchActiveIcon] (back arrow), and what shows/hides the title/
	 * subtitle heading versus [queryEditText]. Always clickable on its own,
	 * regardless of whether [onSearchNavigationClickListener] is set.
	 */
	private fun setupSearchNavigationIconView() {
		searchNavigationIconView.scaleType = ImageView.ScaleType.CENTER_INSIDE
		searchNavigationIconView.background = createCompactRipple()
		searchNavigationIconView.setPadding(
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding
		)
		searchNavigationIconView.contentDescription = "Search"
		searchNavigationIconView.isClickable = true
		searchNavigationIconView.setOnClickListener { view ->
			setSearchActive(!searchActive)
			onSearchNavigationClickListener?.onSearchNavigationClick(view)
		}
		searchNavigationIconView.setOnLongClickListener { view ->
			onSearchNavigationLongClickListener?.onSearchNavigationLongClick(
				view
			) ?: false
		}
		searchNavigationIconView.layoutParams =
			LinearLayout.LayoutParams(iconTouchTargetSize, iconTouchTargetSize)
		applySearchNavigationIconForState()
	}

	/** Applies whichever of [searchInactiveIcon]/[searchActiveIcon] matches [searchActive] -falling back to the hand-drawn defaults. */
	private fun applySearchNavigationIconForState() {
		val icon = if (searchActive) {
			searchActiveIcon ?: BackArrowGlyphDrawable(resolveDefaultIconTintColor())
		} else {
			searchInactiveIcon ?: SearchGlyphDrawable(resolveDefaultIconTintColor())
		}
		searchNavigationIconView.setImageDrawable(icon)
	}

	/**
	 * Swaps the search navigation icon for the current [searchActive] state: animated when
	 * [setNavigationTransitionEnabled] is on and the bar is laid out, immediate otherwise.
	 */
	private fun transitionSearchNavigationIcon() {
		if (!navigationTransitionEnabled || !ViewCompat.isLaidOut(this)) {
			navigationTransition?.cancel()
			applySearchNavigationIconForState()
			return
		}
		runNavigationTransition()
	}

	/**
	 * Same timeline as the menus' transition so both play together: (1) the icon fades out while it shrinks;
	 * (2) once invisible, the icon is swapped; (3) it fades back in while it grows to its normal size -finishing
	 * when the menus' resize does.
	 */
	private fun runNavigationTransition() {
		navigationTransition?.cancel()

		val icon = searchNavigationIconView
		var swapped = false
		val fadeOut = AccelerateInterpolator()
		val fadeIn = DecelerateInterpolator()
		val minScale = NAVIGATION_TRANSITION_MIN_SCALE

		val animator = ValueAnimator.ofFloat(0f, 1f)
		animator.duration = MENU_TRANSITION_MS
		animator.interpolator = LinearInterpolator()

		animator.addUpdateListener { va ->
			val t = va.animatedFraction

			// 1) Old icon fades out and shrinks.
			if (t < MENU_FADE_OUT_END) {
				val progress = fadeOut.getInterpolation(t / MENU_FADE_OUT_END)
				val scale = 1f - (1f - minScale) * progress
				icon.alpha = 1f - progress
				icon.scaleX = scale
				icon.scaleY = scale
				return@addUpdateListener
			}

			// 2) Fully invisible: swap the drawable.
			if (!swapped) {
				swapped = true
				applySearchNavigationIconForState()
			}

			// 3) New icon fades in and grows back.
			val progress = fadeIn.getInterpolation(
				((t - MENU_FADE_OUT_END) / (MENU_RESIZE_END - MENU_FADE_OUT_END)).coerceIn(0f, 1f)
			)
			val scale = minScale + (1f - minScale) * progress
			icon.alpha = progress
			icon.scaleX = scale
			icon.scaleY = scale
		}

		animator.addListener(object : AnimatorListenerAdapter() {
			// Also runs on cancel(): always leaves the icon in its final, consistent state.
			override fun onAnimationEnd(animation: Animator) {
				if (navigationTransition === animation) navigationTransition = null
				applySearchNavigationIconForState()
				icon.alpha = 1f
				icon.scaleX = 1f
				icon.scaleY = 1f
			}
		})

		navigationTransition = animator
		animator.start()
	}

	/**
	 * Toggles the pill between its two mutually-exclusive contents:
	 * - **Inactive** (`active = false`, the default): [titleView]/
	 *   [subtitleView] are shown -centered vertically in the pill- and
	 *   [queryEditText] is hidden. The search navigation icon shows
	 *   [searchInactiveIcon] (a magnifier by default).
	 * - **Active** (`active = true`): the exact opposite -title/subtitle
	 *   hidden, [queryEditText] shown and focused. The search navigation
	 *   icon shows [searchActiveIcon] (a back arrow by default); tapping it
	 *   again deactivates the search field, calling this same function with
	 *   `false`.
	 *
	 * Also swaps the menus: each of the four menu positions shows its
	 * `*_ACTIVE` [MenuSide] twin while active and its original menu while
	 * inactive -see [transitionMenus]. Activating also slides the
	 * bar back into view if hide-on-scroll had hidden it.
	 *
	 * Toggled automatically by tapping the search navigation icon -see
	 * [setupSearchNavigationIconView]- but can also be driven
	 * programmatically, e.g. to activate the search field from an outer
	 * menu action.
	 */
	fun setSearchActive(active: Boolean) {
		if (searchActive == active) return
		val displayedBefore = snapshotDisplayed()
		searchActive = active
		transitionSearchNavigationIcon()
		updateTitleSubtitleVisibility()
		queryEditText.visibility = if (active) VISIBLE else GONE
		transitionMenus(displayedBefore)
		if (active) {
			showSearchBar()
			queryEditText.requestFocus()
			ContextCompat.getSystemService(context, InputMethodManager::class.java)
				?.showSoftInput(queryEditText, InputMethodManager.SHOW_IMPLICIT)
			clearIconView.visibility = if (queryEditText.text.isNullOrEmpty()) GONE else VISIBLE
		} else {
			queryEditText.clearFocus()
			ContextCompat.getSystemService(context, InputMethodManager::class.java)
				?.hideSoftInputFromWindow(queryEditText.windowToken, 0)
			clearIconView.visibility = GONE
		}
		requestLayout()
		onSearchActiveChangeListener?.onSearchActiveChange(active)
	}

	/** @see setSearchActive */
	fun isSearchActive(): Boolean = searchActive

	// region Inactive/active menu switching -------------------------------------
	// Each of the four physical slots can be fed by its INACTIVE menu, by its
	// ACTIVE twin, or by nothing. The functions below decide WHAT a slot shows
	// for a given search state and animate the change (fade out, resize, fade in).

	/** What [slot] displays for the given search state, or `null` for an empty slot. */
	private fun displayedStateOf(slot: MenuSlot, searchIsActive: Boolean): MenuSideState? =
		if (!searchIsActive) slot.inactive else when (slot.active.menuMode) {
			ActiveMenuMode.NONE -> null
			ActiveMenuMode.RECYCLE -> slot.inactive
			ActiveMenuMode.CUSTOM -> slot.active
		}

	private fun slotOf(state: MenuSideState): MenuSlot =
		menuSlots.first { it.inactive === state || it.active === state }

	/** Whether [state]'s views are what its slot is showing right now. */
	private fun isDisplayed(state: MenuSideState): Boolean =
		displayedStateOf(slotOf(state), searchActive) === state

	/** What every slot shows right now -taken BEFORE changing the search state or a mode, to diff against afterwards. */
	private fun snapshotDisplayed(): List<MenuSideState?> =
		menuSlots.map { displayedStateOf(it, searchActive) }

	/** Indices of the slots whose displayed menu differs from [before]. */
	private fun changedSlots(before: List<MenuSideState?>): List<Int> =
		menuSlots.indices.filter { displayedStateOf(menuSlots[it], searchActive) !== before[it] }

	/** Puts into [slot]'s container whatever it is supposed to display now (nothing, for a [ActiveMenuMode.NONE] slot). */
	private fun showDisplayedMenu(slot: MenuSlot) {
		val shown = displayedStateOf(slot, searchActive)
		if (shown == null) {
			slot.view.removeAllViews()
			slot.inactive.overflowButton.visibility = GONE
			slot.active.overflowButton.visibility = GONE
		} else {
			populateMenuSide(shown, shown.menu)
		}
	}

	/**
	 * Applies the swap of every slot that changed since [before]: animated when
	 * enabled and laid out, immediate otherwise. Slots whose content stays the
	 * same -e.g. a [ActiveMenuMode.RECYCLE] slot- are never touched.
	 */
	private fun transitionMenus(before: List<MenuSideState?>) {
		val changed = changedSlots(before)
		if (changed.isEmpty()) return
		if (!menuTransitionEnabled || !ViewCompat.isLaidOut(this)) {
			menuTransition?.cancel()
			changed.forEach { showDisplayedMenu(menuSlots[it]) }
			requestLayout()
			return
		}
		runMenuTransition(changed)
	}

	/**
	 * Three steps, in order: (1) the old menus fade out; (2) once invisible, the
	 * content is swapped and the layout resizes -each slot's width eases from
	 * the old width to the new one, and since the outer slots reserve that width
	 * in [onMeasure] the pill itself grows or shrinks, while the inner slots
	 * resize inside the pill; (3) the new menus fade in. If no slot changes
	 * width, step 2 is skipped so nothing waits on an empty layout change.
	 */
	private fun runMenuTransition(changed: List<Int>) {
		menuTransition?.cancel()

		val slots = changed.map { menuSlots[it] }
		val fromWidths = slots.map { it.view.width }
		val toWidths = IntArray(slots.size)
		var swapped = false
		var fadeInStart = MENU_RESIZE_END
		val fadeOut = AccelerateInterpolator()
		val resize = AccelerateDecelerateInterpolator()
		val fadeIn = DecelerateInterpolator()

		val animator = ValueAnimator.ofFloat(0f, 1f)
		animator.duration = MENU_TRANSITION_MS
		animator.interpolator = LinearInterpolator()

		animator.addUpdateListener { va ->
			val t = va.animatedFraction

			// 1) Old menus fade out; the layout stays untouched.
			if (t < MENU_FADE_OUT_END) {
				val alpha = 1f - fadeOut.getInterpolation(t / MENU_FADE_OUT_END)
				slots.forEach { it.view.alpha = alpha }
				return@addUpdateListener
			}

			// 2) Fully invisible: swap the content and start from the old width.
			if (!swapped) {
				swapped = true
				slots.forEachIndexed { index, slot ->
					slot.view.widthOverride = NO_WIDTH_OVERRIDE
					showDisplayedMenu(slot)
					slot.view.measure(
						MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
						MeasureSpec.makeMeasureSpec(iconTouchTargetSize, MeasureSpec.EXACTLY)
					)
					toWidths[index] = slot.view.measuredWidth
					slot.view.widthOverride = fromWidths[index]
					slot.view.alpha = 0f
				}
				val widthChanges = slots.indices.any { fromWidths[it] != toWidths[it] }
				fadeInStart = if (widthChanges) MENU_RESIZE_END else MENU_FADE_OUT_END
			}

			val resizeProgress = if (fadeInStart > MENU_FADE_OUT_END) {
				resize.getInterpolation(
					((t - MENU_FADE_OUT_END) / (MENU_RESIZE_END - MENU_FADE_OUT_END)).coerceIn(
						0f,
						1f
					)
				)
			} else {
				1f
			}

			// 3) New menus fade in on the final layout.
			val fadeInProgress =
				fadeIn.getInterpolation(((t - fadeInStart) / (1f - fadeInStart)).coerceIn(0f, 1f))

			slots.forEachIndexed { index, slot ->
				slot.view.widthOverride =
					(fromWidths[index] + (toWidths[index] - fromWidths[index]) * resizeProgress).roundToInt()
				slot.view.alpha = fadeInProgress
				slot.view.requestLayout()
			}
		}

		animator.addListener(object : AnimatorListenerAdapter() {
			// Also runs on cancel(): always leaves every slot in its final, consistent state.
			override fun onAnimationEnd(animation: Animator) {
				if (menuTransition === animation) menuTransition = null
				slots.forEach { slot ->
					slot.view.widthOverride = NO_WIDTH_OVERRIDE
					slot.view.alpha = 1f
					if (!swapped) showDisplayedMenu(slot)
				}
				requestLayout()
			}
		})

		menuTransition = animator
		animator.start()
	}

	override fun onDetachedFromWindow() {
		menuTransition?.cancel()
		navigationTransition?.cancel()
		super.onDetachedFromWindow()
	}

	// endregion

	/** Invoked whenever [setSearchActive] actually changes state -e.g. to let a host container show/hide docked or expanded content. */
	fun setOnSearchActiveChangeListener(listener: OnSearchActiveChangeListener?) {
		onSearchActiveChangeListener = listener
	}

	/**
	 * Replaces the default hand-drawn back arrow shown while ACTIVE -tapping
	 * it deactivates the search field, see [setSearchActive].
	 */
	fun setSearchNavigationActiveIcon(icon: Drawable?) {
		searchActiveIcon = icon
		if (searchActive) applySearchNavigationIconForState()
	}

	/** @see setSearchNavigationActiveIcon */
	fun setSearchNavigationActiveIcon(@DrawableRes iconRes: Int) =
		setSearchNavigationActiveIcon(ContextCompat.getDrawable(context, iconRes))

	/** Returns the custom ACTIVE icon, or `null` if the default back arrow is in use. */
	fun getSearchNavigationActiveIcon(): Drawable? = searchActiveIcon

	private fun setupQueryEditText() {
		queryEditText.background = null
		queryEditText.setSingleLine(true)
		queryEditText.imeOptions = EditorInfo.IME_ACTION_SEARCH
		queryEditText.inputType = InputType.TYPE_CLASS_TEXT
		queryEditText.setPadding(dpToPx(4), 0, dpToPx(4), 0)
		queryEditText.hint = "Search…"
		// Hidden until the search navigation icon is tapped -see
		// setSearchActive- so a fresh SearchBar reads as the title/subtitle
		// heading, not as an already-active search field.
		queryEditText.visibility = GONE

		queryEditText.addTextChangedListener(object : TextWatcher {
			override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
			override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
			override fun afterTextChanged(editable: Editable?) {
				updateClearIconVisibility()
				onQueryTextChangeListener?.onQueryTextChange(editable ?: "")
			}
		})

		queryEditText.setOnEditorActionListener { _, actionId, event ->
			val isSubmit =
				actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE ||
						(event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
			if (isSubmit) onQueryTextSubmitListener?.onQueryTextSubmit(queryEditText.text ?: "")
				?: false else false
		}

		queryEditText.layoutParams = LinearLayout.LayoutParams(
			LinearLayout.LayoutParams.MATCH_PARENT,
			LinearLayout.LayoutParams.WRAP_CONTENT
		)
	}

	/** Auto-shown only while there is query text -see [updateClearIconVisibility]. */
	private fun setupClearIconView() {
		clearIconView.scaleType = ImageView.ScaleType.CENTER_INSIDE
		clearIconView.background = createCompactRipple()
		clearIconView.setPadding(
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding,
			iconDrawablePadding
		)
		clearIconView.contentDescription = "Clear search text"
		clearIconView.setImageDrawable(ClearGlyphDrawable(resolveDefaultIconTintColor()))
		clearIconView.setOnClickListener { clearQuery() }
		clearIconView.visibility = GONE
		clearIconView.layoutParams =
			LinearLayout.LayoutParams(iconTouchTargetSize, iconTouchTargetSize)
	}

	/**
	 * Vertical cell that stacks [titleView] and [subtitleView] above
	 * [queryEditText] -this is what puts the title/subtitle block INSIDE
	 * the pill instead of above it. Being a plain [LinearLayout], its
	 * `wrap_content` height is exactly what lets the pill grow taller on
	 * its own whenever a title or subtitle is set -see [layoutPill].
	 */
	private fun setupPillContentContainer() {
		pillContentContainer.orientation = LinearLayout.VERTICAL
		pillContentContainer.gravity = Gravity.CENTER_VERTICAL
		pillContentContainer.addView(titleView)
		pillContentContainer.addView(subtitleView)
		pillContentContainer.addView(queryEditText)
		pillContentContainer.layoutParams =
			LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
	}

	private fun setupPillContainer() {
		pillContainer.orientation = LinearLayout.HORIZONTAL
		pillContainer.gravity = Gravity.CENTER_VERTICAL
		pillContainer.clipToPadding = false
		pillContainer.clipChildren = false
		pillContainer.setPadding(pillHorizontalPadding, 0, pillHorizontalPadding, 0)
		pillContainer.background = createPillBackground()
		ViewCompat.setElevation(pillContainer, pillElevation)

		pillContainer.addView(pillMenuLeftView)
		pillContainer.addView(searchNavigationIconView)
		pillContainer.addView(pillContentContainer)
		pillContainer.addView(clearIconView)
		pillContainer.addView(pillMenuRightView)
	}

	private fun createPillBackground(): Drawable = GradientDrawable().apply {
		shape = GradientDrawable.RECTANGLE
		cornerRadius = pillCornerRadius ?: (searchBarHeight / 2f)
		setColor(
			pillBackgroundColor ?: resolveThemeColor(
				com.google.android.material.R.attr.colorSurfaceContainerHigh,
				resolveThemeColor(
					com.google.android.material.R.attr.colorSurfaceVariant,
					Color.LTGRAY
				)
			)
		)
	}

	private fun refreshPillBackground() {
		pillContainer.background = createPillBackground()
	}

	// endregion


	// region Outer navigation icon (public API) -----------------------------

	/** Sets the OUTER navigation icon drawable (outside the pill), or `null` to hide it. */
	fun setNavigationIcon(icon: Drawable?) {
		navigationIconView.setImageDrawable(icon)
		navigationIconView.visibility = if (icon != null) VISIBLE else GONE
		requestLayout()
	}

	/** @see setNavigationIcon */
	fun setNavigationIcon(@DrawableRes iconRes: Int) =
		setNavigationIcon(ContextCompat.getDrawable(context, iconRes))

	/** Returns the current OUTER navigation icon drawable, or `null` if none is set. */
	fun getNavigationIcon(): Drawable? = navigationIconView.drawable

	/** Tints the OUTER navigation icon with a single color. */
	fun setNavigationIconTint(@ColorInt color: Int) {
		ImageViewCompat.setImageTintList(navigationIconView, ColorStateList.valueOf(color))
	}

	/** Tints the OUTER navigation icon with a full [ColorStateList]. */
	fun setNavigationIconTintList(tint: ColorStateList?) {
		ImageViewCompat.setImageTintList(navigationIconView, tint)
	}

	/** Sets the accessibility content description and tooltip text for the OUTER navigation icon. */
	fun setNavigationContentDescription(description: CharSequence?) {
		navigationIconView.contentDescription = description
		if (!description.isNullOrEmpty()) TooltipCompat.setTooltipText(
			navigationIconView,
			description
		)
	}

	/** @see setNavigationContentDescription */
	fun setNavigationContentDescription(@StringRes resId: Int) =
		setNavigationContentDescription(context.getString(resId))

	/** The view only becomes clickable once both a listener and an icon are set. */
	fun setNavigationOnClickListener(listener: OnNavigationClickListener?) {
		onNavigationClickListener = listener
		navigationIconView.isClickable = listener != null && navigationIconView.drawable != null
	}

	/** The view only becomes long-clickable once both a listener and an icon are set. */
	fun setNavigationOnLongClickListener(listener: OnNavigationLongClickListener?) {
		onNavigationLongClickListener = listener
		navigationIconView.isLongClickable = listener != null && navigationIconView.drawable != null
	}

	// endregion


	// region Inner search navigation icon (public API) -----------------------
	// Independent from the OUTER navigation icon above: separate drawable,
	// separate tint, separate click channel. This is what lets you keep a
	// hamburger OUTSIDE the pill while swapping the magnifier INSIDE the
	// pill for a back arrow once the search becomes "active", without the
	// two ever fighting over the same state.

	/** Sets the INNER search navigation icon shown while INACTIVE. Pass `null` to fall back to the default magnifier. */
	fun setSearchNavigationIcon(icon: Drawable?) {
		searchInactiveIcon = icon
		if (!searchActive) applySearchNavigationIconForState()
		requestLayout()
	}

	/** @see setSearchNavigationIcon */
	fun setSearchNavigationIcon(@DrawableRes iconRes: Int) =
		setSearchNavigationIcon(ContextCompat.getDrawable(context, iconRes))

	/** Returns the current INNER search navigation icon drawable. */
	fun getSearchNavigationIcon(): Drawable? = searchNavigationIconView.drawable

	/** Tints the INNER search navigation icon with a single color. */
	fun setSearchNavigationIconTint(@ColorInt color: Int) {
		ImageViewCompat.setImageTintList(searchNavigationIconView, ColorStateList.valueOf(color))
	}

	/** Tints the INNER search navigation icon with a full [ColorStateList]. */
	fun setSearchNavigationIconTintList(tint: ColorStateList?) {
		ImageViewCompat.setImageTintList(searchNavigationIconView, tint)
	}

	/** Sets the accessibility content description and tooltip text for the INNER search navigation icon. */
	fun setSearchNavigationContentDescription(description: CharSequence?) {
		searchNavigationIconView.contentDescription = description
		if (!description.isNullOrEmpty()) TooltipCompat.setTooltipText(
			searchNavigationIconView,
			description
		)
	}

	/** @see setSearchNavigationContentDescription */
	fun setSearchNavigationContentDescription(@StringRes resId: Int) =
		setSearchNavigationContentDescription(context.getString(resId))

	/** The INNER icon is always clickable on its own -see [setSearchActive]- independently of whether a [listener] is assigned. */
	fun setSearchNavigationOnClickListener(listener: OnSearchNavigationClickListener?) {
		onSearchNavigationClickListener = listener
	}

	/** The INNER icon only becomes long-clickable once a listener is assigned. */
	fun setSearchNavigationOnLongClickListener(listener: OnSearchNavigationLongClickListener?) {
		onSearchNavigationLongClickListener = listener
		searchNavigationIconView.isLongClickable = listener != null
	}

	// endregion


	// region Query field (public API) ---------------------------------------

	/** Sets the query text; pass `submit = true` to also fire [OnQueryTextSubmitListener] right away. */
	fun setQuery(text: CharSequence?, submit: Boolean = false) {
		queryEditText.setText(text)
		queryEditText.setSelection(queryEditText.text?.length ?: 0)
		if (submit) onQueryTextSubmitListener?.onQueryTextSubmit(text ?: "")
	}

	/** Returns the current query text. */
	fun getQuery(): CharSequence = queryEditText.text ?: ""

	/** Clears the query text (also triggered by tapping the clear icon). */
	fun clearQuery() = queryEditText.setText("")

	/**
	 * Sets the placeholder shown while the query field is empty. The field
	 * itself is only visible while [searchActive] -see [setSearchActive]-
	 * so setting a hint doesn't make anything appear on its own.
	 */
	fun setQueryHint(hint: CharSequence?) {
		queryEditText.hint = hint
	}

	/** @see setQueryHint */
	fun setQueryHint(@StringRes resId: Int) = setQueryHint(context.getString(resId))

	/** Returns the current placeholder text. */
	fun getQueryHint(): CharSequence? = queryEditText.hint

	/** Sets the query field's text color. */
	fun setQueryTextColor(@ColorInt color: Int) = queryEditText.setTextColor(color)

	/** Sets the query field's text size, in SP. */
	fun setQueryTextSize(sizeSp: Float) =
		queryEditText.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)

	/** Sets the query field's typeface and style. */
	fun setQueryTypeface(typeface: Typeface?, style: Int = Typeface.NORMAL) =
		queryEditText.setTypeface(typeface, style)

	/** Applies a text appearance style resource to the query field. */
	fun setQueryTextAppearance(@StyleRes resId: Int) =
		TextViewCompat.setTextAppearance(queryEditText, resId)

	fun setOnQueryTextChangeListener(listener: OnQueryTextChangeListener?) {
		onQueryTextChangeListener = listener
	}

	fun setOnQueryTextSubmitListener(listener: OnQueryTextSubmitListener?) {
		onQueryTextSubmitListener = listener
	}

	/**
	 * Direct reference to the real query [AppCompatEditText] living inside
	 * the pill. Exists so a host component -e.g. `ComponentSearchView`- can
	 * attach its own focus listener, read its on-screen position to anchor a
	 * docked dropdown, or otherwise integrate deeply with the SAME field the
	 * user is typing into, instead of creating a second, disconnected one.
	 * Prefer [getQuery]/[setQuery]/[setOnQueryTextChangeListener] for
	 * anything that only needs the text itself.
	 */
	fun getQueryEditText(): AppCompatEditText = queryEditText

	/** Requests input focus on the query field and opens the keyboard. */
	fun requestSearchFocus() {
		queryEditText.requestFocus()
		val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
		imm?.showSoftInput(queryEditText, InputMethodManager.SHOW_IMPLICIT)
	}

	/** Clears input focus from the query field and hides the keyboard. */
	fun clearSearchFocus() {
		val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
		imm?.hideSoftInputFromWindow(windowToken, 0)
		queryEditText.clearFocus()
	}

	/** Whether the built-in "x" icon should appear inside the pill while there is query text. `true` by default. */
	fun setClearIconEnabled(enabled: Boolean) {
		clearIconEnabled = enabled
		updateClearIconVisibility()
	}

	/** Replaces the default "x" clear icon drawable. */
	fun setClearIcon(icon: Drawable?) {
		clearIconView.setImageDrawable(icon ?: ClearGlyphDrawable(resolveDefaultIconTintColor()))
	}

	/** @see setClearIcon */
	fun setClearIcon(@DrawableRes iconRes: Int) =
		setClearIcon(ContextCompat.getDrawable(context, iconRes))

	/** Tints the clear icon with a full [ColorStateList]. */
	fun setClearIconTintList(tint: ColorStateList?) {
		ImageViewCompat.setImageTintList(clearIconView, tint)
	}

	/** Tints the clear icon. */
	fun setClearIconTint(@ColorInt color: Int) {
		ImageViewCompat.setImageTintList(clearIconView, ColorStateList.valueOf(color))
	}

	private fun updateClearIconVisibility() {
		clearIconView.visibility =
			if (clearIconEnabled && !queryEditText.text.isNullOrEmpty()) VISIBLE else GONE
	}

	// endregion


	// region Title / subtitle (public API) -----------------------------------
	// Rendered as an optional block INSIDE the pill, stacked right above the
	// query field -a page heading sitting where the user is about to type.
	// Same per-line HorizontalAlignment ComponentToolbar offers, each
	// independent from the other. See pillContentContainer for how the
	// stacking itself works.

	/** Sets the title text, or `null`/empty to hide it. Hidden regardless while [searchActive] -see [setSearchActive]. */
	fun setTitle(title: CharSequence?) {
		titleView.text = title
		updateTitleSubtitleVisibility()
		requestLayout()
	}

	/** @see setTitle */
	fun setTitle(@StringRes resId: Int) = setTitle(context.getString(resId))

	/** Returns the current title text, or `null` if none is set. */
	fun getTitle(): CharSequence? = titleView.text

	/** Sets the title's text color. */
	fun setTitleTextColor(@ColorInt color: Int) = titleView.setTextColor(color)

	/** Sets the title's text color from a [ColorStateList]. */
	fun setTitleTextColor(colors: ColorStateList) = titleView.setTextColor(colors)

	/** Sets the title's text size, in SP. */
	fun setTitleTextSize(sizeSp: Float) = titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)

	/** Sets the title's typeface and style. */
	fun setTitleTypeface(typeface: Typeface?, style: Int = Typeface.NORMAL) =
		titleView.setTypeface(typeface, style)

	/** Applies a text appearance style resource to the title. */
	fun setTitleTextAppearance(@StyleRes resId: Int) =
		TextViewCompat.setTextAppearance(titleView, resId)

	/** Title alignment: START (default), CENTER or END. Independent from the subtitle's. */
	fun setTitleAlignment(alignment: HorizontalAlignment) {
		titleAlignment = alignment
		titleView.gravity = resolveGravity(alignment) or Gravity.CENTER_VERTICAL
	}

	/** Returns the current title alignment. */
	fun getTitleAlignment(): HorizontalAlignment = titleAlignment

	/** Sets the subtitle text, or `null`/empty to hide it. Hidden regardless while [searchActive] -see [setSearchActive]. */
	fun setSubtitle(subtitle: CharSequence?) {
		subtitleView.text = subtitle
		updateTitleSubtitleVisibility()
		requestLayout()
	}

	/** Applies [searchActive] on top of whether each TextView actually has text -both must hold for it to be VISIBLE. */
	private fun updateTitleSubtitleVisibility() {
		titleView.visibility =
			if (!searchActive && !titleView.text.isNullOrEmpty()) VISIBLE else GONE
		subtitleView.visibility =
			if (!searchActive && !subtitleView.text.isNullOrEmpty()) VISIBLE else GONE
	}

	/** @see setSubtitle */
	fun setSubtitle(@StringRes resId: Int) = setSubtitle(context.getString(resId))

	/** Returns the current subtitle text, or `null` if none is set. */
	fun getSubtitle(): CharSequence? = subtitleView.text

	/** Sets the subtitle's text color. */
	fun setSubtitleTextColor(@ColorInt color: Int) = subtitleView.setTextColor(color)

	/** Sets the subtitle's text color from a [ColorStateList]. */
	fun setSubtitleTextColor(colors: ColorStateList) = subtitleView.setTextColor(colors)

	/** Sets the subtitle's text size, in SP. */
	fun setSubtitleTextSize(sizeSp: Float) =
		subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)

	/** Sets the subtitle's typeface and style. */
	fun setSubtitleTypeface(typeface: Typeface?, style: Int = Typeface.NORMAL) =
		subtitleView.setTypeface(typeface, style)

	/** Applies a text appearance style resource to the subtitle. */
	fun setSubtitleTextAppearance(@StyleRes resId: Int) =
		TextViewCompat.setTextAppearance(subtitleView, resId)

	/** Subtitle alignment: START (default), CENTER or END. Independent from the title's. */
	fun setSubtitleAlignment(alignment: HorizontalAlignment) {
		subtitleAlignment = alignment
		subtitleView.gravity = resolveGravity(alignment) or Gravity.CENTER_VERTICAL
	}

	/** Returns the current subtitle alignment. */
	fun getSubtitleAlignment(): HorizontalAlignment = subtitleAlignment

	// endregion


	// region Pill appearance (public API) ------------------------------------

	/** Overrides the pill's fill color; `null` restores the theme-derived M3 default (`colorSurfaceContainerHigh`). */
	fun setPillBackgroundColor(@ColorInt color: Int?) {
		pillBackgroundColor = color; refreshPillBackground()
	}

	/** Overrides the pill's corner radius -`null` restores the default, fully-rounded M3 pill. Used by `ComponentSearchView` to "flatten" it in its EXPANDABLE mode. */
	fun setPillCornerRadius(@Px radiusPx: Float?) {
		pillCornerRadius = radiusPx; refreshPillBackground()
	}

	/**
	 * The corner radius explicitly set via [setPillCornerRadius], or `null`
	 * if the pill is still using its automatic default (`searchBarHeight /
	 * 2`, a full stadium shape). Exists so a host component can snapshot
	 * this value before flattening the pill (e.g. for an EXPANDABLE search
	 * surface) and restore it exactly when collapsing back.
	 */
	fun getPillCornerRadius(): Float? = pillCornerRadius

	/** Sets the pill's elevation, in pixels. */
	fun setPillElevation(@Px elevation: Float) {
		pillElevation = elevation; ViewCompat.setElevation(pillContainer, elevation)
	}

	// endregion


	/** Sets the leading inset applied before the OUTER left content, in pixels. */
	fun setContentInsetStartWithNavigation(@Px inset: Int) {
		contentInsetStart = inset; requestLayout()
	}

	/** Sets the trailing inset applied after the OUTER right content, in pixels. */
	fun setContentInsetEnd(@Px inset: Int) {
		contentInsetEnd = inset; requestLayout()
	}

	fun getContentInsetStart(): Int = contentInsetStart
	fun getContentInsetEnd(): Int = contentInsetEnd


	// region Menu engine (public API) -----------------------------------------
	// Every function below is a thin, side-specific wrapper over the single
	// generic engine in the "Menu engine (internal)" region -see
	// MenuSideState. LEFT/RIGHT sit OUTSIDE the pill (framing it, exactly
	// like ComponentToolbar); PILL_LEFT/PILL_RIGHT sit INSIDE the pill,
	// leading and trailing the query field respectively.

	/**
	 * Returns a new, empty [Menu] bound to this bar's context, ready to be
	 * filled from code and handed to [setMenu].
	 */
	fun createMenu(): Menu = PopupMenu(context, this).menu

	/**
	 * Installs a [Menu] instance into [side], replacing whatever was there
	 * before; `null` is the same as [clearMenu]. The instance is used as is
	 * (not copied). Build it with [createMenu] so `SHOW_AS_ACTION_ALWAYS` is
	 * honored; items from other [Menu] implementations land in the overflow.
	 *
	 * Mutations made through [getMenu] refresh the bar automatically; after
	 * mutating your own raw reference, call [refreshMenu].
	 *
	 * Give every item a unique id: items with [Menu.NONE] still report clicks,
	 * but take no part in the selection lifecycle.
	 */
	fun setMenu(side: MenuSide, menu: Menu?) {
		if (menu == null) {
			clearMenu(side)
			return
		}
		val state = stateFor(side)
		val target = if (menu is ReactiveMenu) menu.unwrap() else menu
		val displayedBefore = snapshotDisplayed()
		state.menu = target
		restoreSelection(state, target)
		state.entries = buildEntries(state, target)
		// Setting an ACTIVE menu means "use my own menu" -see ActiveMenuMode.CUSTOM.
		if (state.activeMode) state.menuMode = ActiveMenuMode.CUSTOM
		if (changedSlots(displayedBefore).isEmpty()) populateMenuSide(state, target)
		else transitionMenus(displayedBefore)
		requestLayout()
	}

	/**
	 * Builds a new menu in place and installs it into [side].
	 *
	 * ```kotlin
	 * searchBar.setMenu(ComponentSearchBar.MenuSide.PILL_RIGHT) {
	 *     addItem(ID_MIC, "Voice search", micDrawable, MenuItem.SHOW_AS_ACTION_ALWAYS)
	 *     addItem(ID_SETTINGS, "Settings")
	 * }
	 * ```
	 *
	 * @return the reactive [Menu] now installed in [side].
	 */
	fun setMenu(side: MenuSide, build: Menu.() -> Unit): Menu {
		setMenu(side, createMenu().apply(build))
		return checkNotNull(getMenu(side))
	}

	fun setLeftMenu(menu: Menu?) = setMenu(MenuSide.LEFT, menu)
	fun setRightMenu(menu: Menu?) = setMenu(MenuSide.RIGHT, menu)
	fun setPillLeftMenu(menu: Menu?) = setMenu(MenuSide.PILL_LEFT, menu)
	fun setPillRightMenu(menu: Menu?) = setMenu(MenuSide.PILL_RIGHT, menu)
	fun setLeftActiveMenu(menu: Menu?) = setMenu(MenuSide.LEFT_ACTIVE, menu)
	fun setRightActiveMenu(menu: Menu?) = setMenu(MenuSide.RIGHT_ACTIVE, menu)
	fun setPillLeftActiveMenu(menu: Menu?) = setMenu(MenuSide.PILL_LEFT_ACTIVE, menu)
	fun setPillRightActiveMenu(menu: Menu?) = setMenu(MenuSide.PILL_RIGHT_ACTIVE, menu)

	/** Inflates [menuRes] into [side], replacing whatever was there before. */
	fun inflateMenu(side: MenuSide, @MenuRes menuRes: Int) {
		val popup = PopupMenu(context, this)
		popup.menuInflater.inflate(menuRes, popup.menu)
		setMenu(side, popup.menu)
	}

	/** @see inflateMenu */
	fun inflateLeftMenu(@MenuRes menuRes: Int) = inflateMenu(MenuSide.LEFT, menuRes)

	/** @see inflateMenu */
	fun inflateRightMenu(@MenuRes menuRes: Int) = inflateMenu(MenuSide.RIGHT, menuRes)

	/** @see inflateMenu -this is the PILL_LEFT slot, inside the pill, leading the query field. */
	fun inflatePillLeftMenu(@MenuRes menuRes: Int) = inflateMenu(MenuSide.PILL_LEFT, menuRes)

	/** @see inflateMenu -this is the PILL_RIGHT slot, inside the pill, trailing the query field. */
	fun inflatePillRightMenu(@MenuRes menuRes: Int) = inflateMenu(MenuSide.PILL_RIGHT, menuRes)

	/** Returns a reactive [Menu] for [side] -see the "MenuItem reactivity" region- or `null` if no menu is installed. */
	fun getMenu(side: MenuSide): Menu? {
		val state = stateFor(side)
		return state.menu?.let { reactiveMenu(state, it) }
	}

	/** Like [getMenu], but installs an empty menu first when [side] has none. */
	fun getOrCreateMenu(side: MenuSide): Menu {
		if (stateFor(side).menu == null) setMenu(side, createMenu())
		return checkNotNull(getMenu(side))
	}

	/** Returns the currently selected item (reactive) for [side], or `null` if nothing is selected. */
	fun getSelectedMenuItem(side: MenuSide): MenuItem? {
		val state = stateFor(side)
		return state.menu?.findItem(state.selectedItemId)?.let { wrapReactive(state, it) }
	}

	fun getSelectedLeftMenuItem(): MenuItem? = getSelectedMenuItem(MenuSide.LEFT)
	fun getSelectedRightMenuItem(): MenuItem? = getSelectedMenuItem(MenuSide.RIGHT)
	fun getSelectedPillLeftMenuItem(): MenuItem? = getSelectedMenuItem(MenuSide.PILL_LEFT)
	fun getSelectedPillRightMenuItem(): MenuItem? = getSelectedMenuItem(MenuSide.PILL_RIGHT)

	/** Removes all items from [side] and resets its selection state. */
	fun clearMenu(side: MenuSide) {
		val state = stateFor(side)
		// The instance may belong to the caller, so it is released rather than emptied.
		state.menu = null
		state.entries = emptyList()
		state.selectedItemId = NO_ITEM_ID
		state.longSelectedItemId = NO_ITEM_ID
		val displayedBefore = snapshotDisplayed()
		// Clearing an ACTIVE menu hands the position back to its default: nothing.
		if (state.activeMode) state.menuMode = ActiveMenuMode.NONE
		if (changedSlots(displayedBefore).isEmpty()) populateMenuSide(
			state,
			null
		) else transitionMenus(displayedBefore)
		requestLayout()
	}

	fun clearLeftMenu() = clearMenu(MenuSide.LEFT)
	fun clearRightMenu() = clearMenu(MenuSide.RIGHT)
	fun clearPillLeftMenu() = clearMenu(MenuSide.PILL_LEFT)
	fun clearPillRightMenu() = clearMenu(MenuSide.PILL_RIGHT)

	/** Rebuilds the buttons of [side] from the Menu's current state (visibility/enabled/icon mutated externally). */
	fun refreshMenu(side: MenuSide) {
		val state = stateFor(side)
		val menu = state.menu ?: return
		state.entries = buildEntries(state, menu)
		populateMenuSide(state, menu)
		requestLayout()
	}

	fun refreshLeftMenu() = refreshMenu(MenuSide.LEFT)
	fun refreshRightMenu() = refreshMenu(MenuSide.RIGHT)
	fun refreshPillLeftMenu() = refreshMenu(MenuSide.PILL_LEFT)
	fun refreshPillRightMenu() = refreshMenu(MenuSide.PILL_RIGHT)

	/** Forces the item with [itemId] to ALWAYS live in [side]'s overflow, regardless of `showAsAction`. */
	fun setItemAlwaysInOverflow(side: MenuSide, itemId: Int, alwaysInOverflow: Boolean) {
		val state = stateFor(side)
		if (alwaysInOverflow) state.forcedOverflowIds.add(itemId) else state.forcedOverflowIds.remove(
			itemId
		)
		populateMenuSide(state, state.menu)
		requestLayout()
	}

	fun setLeftItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.LEFT, itemId, alwaysInOverflow)

	fun setRightItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.RIGHT, itemId, alwaysInOverflow)

	fun setPillLeftItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.PILL_LEFT, itemId, alwaysInOverflow)

	fun setPillRightItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.PILL_RIGHT, itemId, alwaysInOverflow)

	fun setOnItemMenuClickListener(side: MenuSide, listener: OnItemMenuClickListener?) {
		stateFor(side).clickListener = listener
	}

	fun setOnItemMenuLongClickListener(side: MenuSide, listener: OnItemMenuLongClickListener?) {
		stateFor(side).longClickListener = listener
	}

	fun setOnItemMenuChangedListener(side: MenuSide, listener: OnItemMenuChangedListener?) {
		stateFor(side).changedListener = listener
	}

	fun setOnItemMenuLongChangedListener(side: MenuSide, listener: OnItemMenuLongChangedListener?) {
		stateFor(side).longChangedListener = listener
	}

	fun setOnLeftItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.LEFT, listener)

	fun setOnLeftItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.LEFT, listener)

	fun setOnLeftItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.LEFT, listener)

	fun setOnLeftItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.LEFT, listener)

	fun setOnRightItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.RIGHT, listener)

	fun setOnRightItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.RIGHT, listener)

	fun setOnRightItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.RIGHT, listener)

	fun setOnRightItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.RIGHT, listener)

	/** @see setOnItemMenuClickListener -this is the PILL_LEFT slot, inside the pill, leading the query field. */
	fun setOnPillLeftItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.PILL_LEFT, listener)

	fun setOnPillLeftItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.PILL_LEFT, listener)

	fun setOnPillLeftItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.PILL_LEFT, listener)

	fun setOnPillLeftItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.PILL_LEFT, listener)

	/** @see setOnItemMenuClickListener -this is the PILL_RIGHT slot, inside the pill, trailing the query field. */
	fun setOnPillRightItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.PILL_RIGHT, listener)

	fun setOnPillRightItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.PILL_RIGHT, listener)

	fun setOnPillRightItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.PILL_RIGHT, listener)

	fun setOnPillRightItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.PILL_RIGHT, listener)

	/** Replaces the "⋮" overflow icon for [side]; `null` restores the default. */
	fun setOverflowIcon(side: MenuSide, icon: Drawable?) {
		val state = stateFor(side)
		state.customOverflowIcon = icon
		applyOverflowButtonIcon(state)
	}

	/** @see setOverflowIcon */
	fun setOverflowIcon(side: MenuSide, @DrawableRes iconRes: Int) =
		setOverflowIcon(side, ContextCompat.getDrawable(context, iconRes))

	fun setLeftOverflowIcon(icon: Drawable?) = setOverflowIcon(MenuSide.LEFT, icon)
	fun setLeftOverflowIcon(@DrawableRes iconRes: Int) = setOverflowIcon(MenuSide.LEFT, iconRes)
	fun setRightOverflowIcon(icon: Drawable?) = setOverflowIcon(MenuSide.RIGHT, icon)
	fun setRightOverflowIcon(@DrawableRes iconRes: Int) = setOverflowIcon(MenuSide.RIGHT, iconRes)
	fun setPillLeftOverflowIcon(icon: Drawable?) = setOverflowIcon(MenuSide.PILL_LEFT, icon)
	fun setPillLeftOverflowIcon(@DrawableRes iconRes: Int) =
		setOverflowIcon(MenuSide.PILL_LEFT, iconRes)

	fun setPillRightOverflowIcon(icon: Drawable?) = setOverflowIcon(MenuSide.PILL_RIGHT, icon)
	fun setPillRightOverflowIcon(@DrawableRes iconRes: Int) =
		setOverflowIcon(MenuSide.PILL_RIGHT, iconRes)

	// region Menu engine (public API) -- ACTIVE-state menus ---------------------
	// Exactly the same API as the four menus above, for the twins that are
	// shown ONLY while isSearchActive() is true (query field open). Each is a
	// thin wrapper over the same generic engine -see MenuSideState.

	// Left (outer left, outside the pill) -ACTIVE
	fun inflateLeftActiveMenu(@MenuRes menuRes: Int) = inflateMenu(MenuSide.LEFT_ACTIVE, menuRes)
	fun getLeftActiveMenu(): Menu? = getMenu(MenuSide.LEFT_ACTIVE)
	fun getSelectedLeftActiveMenuItem(): MenuItem? = getSelectedMenuItem(MenuSide.LEFT_ACTIVE)
	fun clearLeftActiveMenu() = clearMenu(MenuSide.LEFT_ACTIVE)
	fun refreshLeftActiveMenu() = refreshMenu(MenuSide.LEFT_ACTIVE)
	fun setLeftActiveItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.LEFT_ACTIVE, itemId, alwaysInOverflow)

	fun setOnLeftActiveItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.LEFT_ACTIVE, listener)

	fun setOnLeftActiveItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.LEFT_ACTIVE, listener)

	fun setOnLeftActiveItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.LEFT_ACTIVE, listener)

	fun setOnLeftActiveItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.LEFT_ACTIVE, listener)

	fun setLeftActiveOverflowIcon(icon: Drawable?) = setOverflowIcon(MenuSide.LEFT_ACTIVE, icon)
	fun setLeftActiveOverflowIcon(@DrawableRes iconRes: Int) =
		setOverflowIcon(MenuSide.LEFT_ACTIVE, iconRes)

	// Right (outer right, outside the pill) -ACTIVE
	fun inflateRightActiveMenu(@MenuRes menuRes: Int) = inflateMenu(MenuSide.RIGHT_ACTIVE, menuRes)
	fun getRightActiveMenu(): Menu? = getMenu(MenuSide.RIGHT_ACTIVE)
	fun getSelectedRightActiveMenuItem(): MenuItem? = getSelectedMenuItem(MenuSide.RIGHT_ACTIVE)
	fun clearRightActiveMenu() = clearMenu(MenuSide.RIGHT_ACTIVE)
	fun refreshRightActiveMenu() = refreshMenu(MenuSide.RIGHT_ACTIVE)
	fun setRightActiveItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.RIGHT_ACTIVE, itemId, alwaysInOverflow)

	fun setOnRightActiveItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.RIGHT_ACTIVE, listener)

	fun setOnRightActiveItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.RIGHT_ACTIVE, listener)

	fun setOnRightActiveItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.RIGHT_ACTIVE, listener)

	fun setOnRightActiveItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.RIGHT_ACTIVE, listener)

	fun setRightActiveOverflowIcon(icon: Drawable?) = setOverflowIcon(MenuSide.RIGHT_ACTIVE, icon)
	fun setRightActiveOverflowIcon(@DrawableRes iconRes: Int) =
		setOverflowIcon(MenuSide.RIGHT_ACTIVE, iconRes)

	// PillLeft (inside the pill, leading the query field) -ACTIVE
	fun inflatePillLeftActiveMenu(@MenuRes menuRes: Int) =
		inflateMenu(MenuSide.PILL_LEFT_ACTIVE, menuRes)

	fun getPillLeftActiveMenu(): Menu? = getMenu(MenuSide.PILL_LEFT_ACTIVE)
	fun getSelectedPillLeftActiveMenuItem(): MenuItem? =
		getSelectedMenuItem(MenuSide.PILL_LEFT_ACTIVE)

	fun clearPillLeftActiveMenu() = clearMenu(MenuSide.PILL_LEFT_ACTIVE)
	fun refreshPillLeftActiveMenu() = refreshMenu(MenuSide.PILL_LEFT_ACTIVE)
	fun setPillLeftActiveItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.PILL_LEFT_ACTIVE, itemId, alwaysInOverflow)

	fun setOnPillLeftActiveItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.PILL_LEFT_ACTIVE, listener)

	fun setOnPillLeftActiveItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.PILL_LEFT_ACTIVE, listener)

	fun setOnPillLeftActiveItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.PILL_LEFT_ACTIVE, listener)

	fun setOnPillLeftActiveItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.PILL_LEFT_ACTIVE, listener)

	fun setPillLeftActiveOverflowIcon(icon: Drawable?) =
		setOverflowIcon(MenuSide.PILL_LEFT_ACTIVE, icon)

	fun setPillLeftActiveOverflowIcon(@DrawableRes iconRes: Int) =
		setOverflowIcon(MenuSide.PILL_LEFT_ACTIVE, iconRes)

	// PillRight (inside the pill, trailing the query field) -ACTIVE
	fun inflatePillRightActiveMenu(@MenuRes menuRes: Int) =
		inflateMenu(MenuSide.PILL_RIGHT_ACTIVE, menuRes)

	fun getPillRightActiveMenu(): Menu? = getMenu(MenuSide.PILL_RIGHT_ACTIVE)
	fun getSelectedPillRightActiveMenuItem(): MenuItem? =
		getSelectedMenuItem(MenuSide.PILL_RIGHT_ACTIVE)

	fun clearPillRightActiveMenu() = clearMenu(MenuSide.PILL_RIGHT_ACTIVE)
	fun refreshPillRightActiveMenu() = refreshMenu(MenuSide.PILL_RIGHT_ACTIVE)
	fun setPillRightActiveItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setItemAlwaysInOverflow(MenuSide.PILL_RIGHT_ACTIVE, itemId, alwaysInOverflow)

	fun setOnPillRightActiveItemMenuClickListener(listener: OnItemMenuClickListener?) =
		setOnItemMenuClickListener(MenuSide.PILL_RIGHT_ACTIVE, listener)

	fun setOnPillRightActiveItemMenuLongClickListener(listener: OnItemMenuLongClickListener?) =
		setOnItemMenuLongClickListener(MenuSide.PILL_RIGHT_ACTIVE, listener)

	fun setOnPillRightActiveItemMenuChangedListener(listener: OnItemMenuChangedListener?) =
		setOnItemMenuChangedListener(MenuSide.PILL_RIGHT_ACTIVE, listener)

	fun setOnPillRightActiveItemMenuLongChangedListener(listener: OnItemMenuLongChangedListener?) =
		setOnItemMenuLongChangedListener(MenuSide.PILL_RIGHT_ACTIVE, listener)

	fun setPillRightActiveOverflowIcon(icon: Drawable?) =
		setOverflowIcon(MenuSide.PILL_RIGHT_ACTIVE, icon)

	fun setPillRightActiveOverflowIcon(@DrawableRes iconRes: Int) =
		setOverflowIcon(MenuSide.PILL_RIGHT_ACTIVE, iconRes)

	// endregion


	// region Unified click / selection listeners (public API) -------------------
	// ONE listener per menu position that receives both states of that position,
	// with separate Active/Inactive callbacks. They run IN ADDITION to the
	// per-menu listeners above (setOnLeftItemMenuClickListener & co.).

	/** Sets [listener] on ALL four menu positions at once -see [OnItemMenuClickedListener]. */
	fun setOnItemMenuClickedListener(listener: OnItemMenuClickedListener?) {
		menuSlots.forEach { it.clickedListener = listener }
	}

	/** Sets [listener] on one position; [side] may be the ACTIVE or the INACTIVE constant, both address the same position. */
	fun setOnItemMenuClickedListener(side: MenuSide, listener: OnItemMenuClickedListener?) {
		slotOf(stateFor(side)).clickedListener = listener
	}

	fun setOnLeftItemMenuClickedListener(listener: OnItemMenuClickedListener?) =
		setOnItemMenuClickedListener(MenuSide.LEFT, listener)

	fun setOnRightItemMenuClickedListener(listener: OnItemMenuClickedListener?) =
		setOnItemMenuClickedListener(MenuSide.RIGHT, listener)

	fun setOnPillLeftItemMenuClickedListener(listener: OnItemMenuClickedListener?) =
		setOnItemMenuClickedListener(MenuSide.PILL_LEFT, listener)

	fun setOnPillRightItemMenuClickedListener(listener: OnItemMenuClickedListener?) =
		setOnItemMenuClickedListener(MenuSide.PILL_RIGHT, listener)

	/** Sets [listener] on ALL four menu positions at once -see [OnItemMenuSelectionChangedListener]. */
	fun setOnItemMenuSelectionChangedListener(listener: OnItemMenuSelectionChangedListener?) {
		menuSlots.forEach { it.selectionChangedListener = listener }
	}

	/** Sets [listener] on one position; [side] may be the ACTIVE or the INACTIVE constant, both address the same position. */
	fun setOnItemMenuSelectionChangedListener(
		side: MenuSide,
		listener: OnItemMenuSelectionChangedListener?
	) {
		slotOf(stateFor(side)).selectionChangedListener = listener
	}

	fun setOnLeftItemMenuSelectionChangedListener(listener: OnItemMenuSelectionChangedListener?) =
		setOnItemMenuSelectionChangedListener(MenuSide.LEFT, listener)

	fun setOnRightItemMenuSelectionChangedListener(listener: OnItemMenuSelectionChangedListener?) =
		setOnItemMenuSelectionChangedListener(MenuSide.RIGHT, listener)

	fun setOnPillLeftItemMenuSelectionChangedListener(listener: OnItemMenuSelectionChangedListener?) =
		setOnItemMenuSelectionChangedListener(MenuSide.PILL_LEFT, listener)

	fun setOnPillRightItemMenuSelectionChangedListener(listener: OnItemMenuSelectionChangedListener?) =
		setOnItemMenuSelectionChangedListener(MenuSide.PILL_RIGHT, listener)

	// endregion


	// region Active-menu mode (public API) ---------------------------------------

	/**
	 * Chooses what [side]'s position shows while the search is ACTIVE -see
	 * [ActiveMenuMode]. [side] may be the ACTIVE or the INACTIVE constant: both
	 * address the same position. Inflating a menu into an ACTIVE side already
	 * selects [ActiveMenuMode.CUSTOM]; clearing it goes back to [ActiveMenuMode.NONE].
	 * [ActiveMenuMode.CUSTOM] with no menu inflated shows an empty slot.
	 */
	fun setActiveMenuMode(side: MenuSide, mode: ActiveMenuMode) {
		val state = slotOf(stateFor(side)).active
		if (state.menuMode == mode) return
		val displayedBefore = snapshotDisplayed()
		state.menuMode = mode
		transitionMenus(displayedBefore)
	}

	/** @see setActiveMenuMode */
	fun getActiveMenuMode(side: MenuSide): ActiveMenuMode = slotOf(stateFor(side)).active.menuMode

	fun setLeftActiveMenuMode(mode: ActiveMenuMode) = setActiveMenuMode(MenuSide.LEFT_ACTIVE, mode)
	fun setRightActiveMenuMode(mode: ActiveMenuMode) =
		setActiveMenuMode(MenuSide.RIGHT_ACTIVE, mode)

	fun setPillLeftActiveMenuMode(mode: ActiveMenuMode) =
		setActiveMenuMode(MenuSide.PILL_LEFT_ACTIVE, mode)

	fun setPillRightActiveMenuMode(mode: ActiveMenuMode) =
		setActiveMenuMode(MenuSide.PILL_RIGHT_ACTIVE, mode)

	fun getLeftActiveMenuMode(): ActiveMenuMode = getActiveMenuMode(MenuSide.LEFT_ACTIVE)
	fun getRightActiveMenuMode(): ActiveMenuMode = getActiveMenuMode(MenuSide.RIGHT_ACTIVE)
	fun getPillLeftActiveMenuMode(): ActiveMenuMode = getActiveMenuMode(MenuSide.PILL_LEFT_ACTIVE)
	fun getPillRightActiveMenuMode(): ActiveMenuMode = getActiveMenuMode(MenuSide.PILL_RIGHT_ACTIVE)

	/**
	 * Whether swapping the menus between INACTIVE and ACTIVE is animated: the
	 * old menus fade out, the layout resizes, the new menus fade in. `true` by
	 * default; `false` swaps them instantly.
	 */
	fun setMenuTransitionEnabled(enabled: Boolean) {
		menuTransitionEnabled = enabled
		if (!enabled) menuTransition?.cancel()
	}

	/** @see setMenuTransitionEnabled */
	fun isMenuTransitionEnabled(): Boolean = menuTransitionEnabled

	/**
	 * Whether the INNER search navigation icon is animated when the bar switches between inactive and
	 * active -magnifier to back arrow and back-: the old icon fades out while it shrinks, the new one
	 * fades in while it grows, on the same timeline as the menus' transition (see [setMenuTransitionEnabled]).
	 * `false` by default: the icon is swapped instantly. XML: `app:navigationTransition`.
	 */
	fun setNavigationTransitionEnabled(enabled: Boolean) {
		navigationTransitionEnabled = enabled
		if (!enabled) navigationTransition?.cancel()
	}

	/** @see setNavigationTransitionEnabled */
	fun isNavigationTransitionEnabled(): Boolean = navigationTransitionEnabled

	// endregion


	/** Tint applied to ALL item icons (all eight menus) and every overflow button. `null` keeps each drawable's own color. */
	fun setMenuIconTint(@ColorInt color: Int?) {
		menuIconTint = color
		MenuSide.values().forEach { refreshMenu(it) }
		applyOverflowButtonTint()
	}

	// endregion


	// region Menu engine (internal) -------------------------------------------

	// android.view.MenuItem never notifies anyone when it changes -there is
	// no listener for "my icon/title/showAsAction just changed"- so every
	// item is wrapped in a proxy that, besides delegating everything to the
	// real item, triggers a refresh of its OWN side whenever a setter that
	// can affect what's on screen is called. This is what buildEntries()/
	// getMenu() hand out -never the raw MenuItem.

	private fun wrapReactive(state: MenuSideState, item: MenuItem): MenuItem =
		ReactiveMenuItem(item) { refreshMenuFor(state) }

	private fun refreshMenuFor(state: MenuSideState) {
		val menu = state.menu ?: return
		state.entries = buildEntries(state, menu)
		populateMenuSide(state, menu)
		requestLayout()
	}

	private fun reactiveMenu(state: MenuSideState, menu: Menu) = ReactiveMenu(
		menu,
		wrap = { wrapReactive(state, it) },
		onStructureChanged = { refreshMenuFor(state) }
	)

	private fun restoreSelection(state: MenuSideState, menu: Menu) {
		if (state.selectedItemId == NO_ITEM_ID) return
		val selected = menu.findItem(state.selectedItemId)
		if (selected != null) selected.isChecked = true else state.selectedItemId = NO_ITEM_ID
	}

	private class ReactiveMenuItem(
		private val delegate: MenuItem,
		private val onChanged: () -> Unit
	) : MenuItem by delegate {
		override fun setIcon(icon: Drawable?): MenuItem {
			delegate.icon = icon; onChanged(); return this
		}

		override fun setIcon(iconRes: Int): MenuItem {
			delegate.setIcon(iconRes); onChanged(); return this
		}

		override fun setTitle(title: CharSequence?): MenuItem {
			delegate.title = title; onChanged(); return this
		}

		override fun setTitle(titleRes: Int): MenuItem {
			delegate.setTitle(titleRes); onChanged(); return this
		}

		override fun setTitleCondensed(title: CharSequence?): MenuItem {
			delegate.titleCondensed = title; onChanged(); return this
		}

		override fun setShowAsAction(actionEnum: Int) {
			delegate.setShowAsAction(actionEnum); onChanged()
		}

		override fun setShowAsActionFlags(actionEnum: Int): MenuItem {
			delegate.setShowAsActionFlags(actionEnum); onChanged(); return this
		}

		override fun setVisible(visible: Boolean): MenuItem {
			delegate.isVisible = visible; onChanged(); return this
		}

		override fun setEnabled(enabled: Boolean): MenuItem {
			delegate.isEnabled = enabled; onChanged(); return this
		}

		/** The real, unwrapped item -needed by [isShowAsActionAlways] to cast to MenuItemImpl. */
		fun unwrap(): MenuItem = delegate
	}

	/** Wraps an entire [Menu]: items it hands out are reactive, and structural changes refresh the bar. */
	private class ReactiveMenu(
		private val delegate: Menu,
		private val wrap: (MenuItem) -> MenuItem,
		private val onStructureChanged: () -> Unit
	) : Menu by delegate {
		override fun getItem(index: Int): MenuItem = wrap(delegate.getItem(index))
		override fun findItem(id: Int): MenuItem? = delegate.findItem(id)?.let(wrap)

		override fun add(title: CharSequence?): MenuItem = added(delegate.add(title))
		override fun add(titleRes: Int): MenuItem = added(delegate.add(titleRes))
		override fun add(groupId: Int, itemId: Int, order: Int, title: CharSequence?): MenuItem =
			added(delegate.add(groupId, itemId, order, title))

		override fun add(groupId: Int, itemId: Int, order: Int, titleRes: Int): MenuItem =
			added(delegate.add(groupId, itemId, order, titleRes))

		override fun removeItem(id: Int) {
			delegate.removeItem(id); onStructureChanged()
		}

		override fun removeGroup(groupId: Int) {
			delegate.removeGroup(groupId); onStructureChanged()
		}

		override fun clear() {
			delegate.clear(); onStructureChanged()
		}

		override fun setGroupVisible(group: Int, visible: Boolean) {
			delegate.setGroupVisible(group, visible); onStructureChanged()
		}

		override fun setGroupEnabled(group: Int, enabled: Boolean) {
			delegate.setGroupEnabled(group, enabled); onStructureChanged()
		}

		fun unwrap(): Menu = delegate

		private fun added(item: MenuItem): MenuItem {
			onStructureChanged()
			return wrap(item)
		}
	}

	/**
	 * Checks whether [item] was inflated with `app:showAsAction="always"".
	 * See `ComponentToolbar.isShowAsActionAlways` for the full rationale
	 * behind the [MenuItemImpl] cast and its try/catch safety net.
	 */
	private fun isShowAsActionAlways(item: MenuItem): Boolean {
		val realItem = (item as? ReactiveMenuItem)?.unwrap() ?: item
		return try {
			(realItem as? MenuItemImpl)?.requiresActionButton() == true
		} catch (error: Throwable) {
			false
		}
	}

	private fun buildEntries(state: MenuSideState, menu: Menu): List<MenuButtonEntry> {
		val entries = mutableListOf<MenuButtonEntry>()
		for (index in 0 until menu.size()) {
			val rawItem = menu.getItem(index)
			if (!rawItem.isVisible) continue
			val item = wrapReactive(state, rawItem)

			val view = createEntryView(item)

			if (item.hasSubMenu()) {
				view.setOnClickListener { showItemSubMenu(state, view, item) }
			} else {
				view.setOnClickListener { handleMenuItemClicked(state, menu, item) }
			}
			view.setOnLongClickListener { handleMenuItemLongClicked(state, menu, item) }

			entries.add(MenuButtonEntry(item, view))
		}
		return entries
	}

	/** Reveals a nested `<menu>` of [item] as a [PopupMenu] anchored to [anchor] -see `ComponentToolbar.showItemSubMenu`. */
	private fun showItemSubMenu(state: MenuSideState, anchor: View, item: MenuItem) {
		val subMenu = item.subMenu ?: return
		val popup = PopupMenu(context, anchor)
		for (index in 0 until subMenu.size()) {
			val subItem = subMenu.getItem(index)
			popup.menu.add(Menu.NONE, index, index, subItem.title)
				.setIcon(subItem.icon)
				.setEnabled(subItem.isEnabled)
		}
		popup.setOnMenuItemClickListener { proxyItem ->
			// The proxy id is the position inside the sub menu.
			val clickedSubItem = wrapReactive(state, subMenu.getItem(proxyItem.itemId))
			state.clickListener?.onMenuItemClicked(clickedSubItem)
			dispatchClicked(state, clickedSubItem)
			true
		}
		popup.show()
	}

	/** Uses the item's icon when present; otherwise falls back to a text button with its title. */
	private fun createEntryView(item: MenuItem): View {
		return if (item.icon != null) {
			AppCompatImageButton(context).apply {
				scaleType = ImageView.ScaleType.CENTER_INSIDE
				background = createCompactRipple()
				setPadding(
					iconDrawablePadding,
					iconDrawablePadding,
					iconDrawablePadding,
					iconDrawablePadding
				)
				setImageDrawable(item.icon)
				contentDescription = item.title
				isEnabled = item.isEnabled
				alpha = if (item.isEnabled) ENABLED_ALPHA else DISABLED_ALPHA
				if (!item.title.isNullOrEmpty()) TooltipCompat.setTooltipText(this, item.title)
				layoutParams = LinearLayout.LayoutParams(iconTouchTargetSize, iconTouchTargetSize)
				menuIconTint?.let {
					ImageViewCompat.setImageTintList(
						this,
						ColorStateList.valueOf(it)
					)
				}
			}
		} else {
			AppCompatButton(context, null, android.R.attr.borderlessButtonStyle).apply {
				text = item.title
				isAllCaps = false
				background = createCompactRipple()
				setPadding(dpToPx(12), 0, dpToPx(12), 0)
				minWidth = 0
				minimumWidth = 0
				isEnabled = item.isEnabled
				alpha = if (item.isEnabled) ENABLED_ALPHA else DISABLED_ALPHA
				menuIconTint?.let { setTextColor(it) }
				layoutParams = LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.WRAP_CONTENT,
					iconTouchTargetSize
				)
			}
		}
	}

	private fun applyOverflowButtonTint() {
		allMenuStates.forEach { applyOverflowButtonIcon(it) }
	}

	private fun applyOverflowButtonIcon(state: MenuSideState) {
		val custom = state.customOverflowIcon
		val tint = menuIconTint
		state.overflowButton.setImageDrawable(
			custom ?: ThreeDotsDrawable(tint ?: resolveDefaultIconTintColor())
		)
		// The default dots carry their color already; only a custom drawable needs a tint list.
		ImageViewCompat.setImageTintList(
			state.overflowButton,
			if (custom != null && tint != null) ColorStateList.valueOf(tint) else null
		)
	}

	/**
	 * Splits [state]'s entries between "shown directly" and "goes to the
	 * overflow" -see `ComponentToolbar.populateMenuSide` for the full rule
	 * (`showAsAction="always"` wins unless forced into overflow).
	 */
	private fun populateMenuSide(state: MenuSideState, masterMenu: Menu?) {
		// The INACTIVE and ACTIVE menus of one position share a single container:
		// only the one the slot is displaying right now -see displayedStateOf- may touch it.
		if (!isDisplayed(state)) return

		state.container.removeAllViews()

		if (state.entries.isEmpty()) {
			state.overflowButton.visibility = GONE
			return
		}

		val visibleEntries =
			state.entries.filter { isShowAsActionAlways(it.item) && it.item.itemId !in state.forcedOverflowIds }
		val overflowEntries =
			state.entries.filterNot { it in visibleEntries }

		visibleEntries.forEachIndexed { index, entry ->
			(entry.view.layoutParams as LinearLayout.LayoutParams).marginStart =
				if (index == 0) 0 else menuItemSpacing
			state.container.addView(entry.view)
		}

		if (overflowEntries.isNotEmpty()) {
			(state.overflowButton.layoutParams as LinearLayout.LayoutParams).marginStart =
				if (visibleEntries.isEmpty()) 0 else menuItemSpacing
			state.overflowButton.visibility = VISIBLE
			state.container.addView(state.overflowButton)
			buildOverflowPopup(state, masterMenu, overflowEntries.map { it.item })
		} else {
			state.overflowButton.visibility = GONE
		}
	}

	private fun buildOverflowPopup(
		state: MenuSideState,
		masterMenu: Menu?,
		overflowItems: List<MenuItem>
	) {
		if (masterMenu == null) return
		val popup = PopupMenu(context, state.overflowButton)
		overflowItems.forEachIndexed { order, item ->
			popup.menu.add(Menu.NONE, order, order, item.title)
				.setIcon(item.icon)
				.setEnabled(item.isEnabled)
		}
		popup.setOnMenuItemClickListener { proxyItem ->
			// The proxy id is the position inside [overflowItems].
			handleMenuItemClicked(state, masterMenu, overflowItems[proxyItem.itemId])
			true
		}
		state.overflowButton.setOnClickListener { popup.show() }
		state.overflowPopup = popup
	}

	private enum class SelectionEvent { SELECT, UNSELECT, RESELECT }

	/** Reports a tap to the slot's [OnItemMenuClickedListener], as Active or Inactive depending on the search state right now. */
	private fun dispatchClicked(state: MenuSideState, item: MenuItem) {
		val listener = slotOf(state).clickedListener ?: return
		if (searchActive) listener.onItemMenuActiveClicked(item) else listener.onItemMenuInactiveClicked(
			item
		)
	}

	/** Same as [dispatchClicked], for the slot's [OnItemMenuSelectionChangedListener]. */
	private fun dispatchSelectionChanged(
		state: MenuSideState,
		event: SelectionEvent,
		item: MenuItem
	) {
		val listener = slotOf(state).selectionChangedListener ?: return
		if (searchActive) {
			when (event) {
				SelectionEvent.SELECT -> listener.onItemMenuActiveSelect(item)
				SelectionEvent.UNSELECT -> listener.onItemMenuActiveUnselect(item)
				SelectionEvent.RESELECT -> listener.onItemMenuActiveReselect(item)
			}
		} else {
			when (event) {
				SelectionEvent.SELECT -> listener.onItemMenuInactiveSelect(item)
				SelectionEvent.UNSELECT -> listener.onItemMenuInactiveUnselect(item)
				SelectionEvent.RESELECT -> listener.onItemMenuInactiveReselect(item)
			}
		}
	}

	private fun handleMenuItemClicked(state: MenuSideState, menu: Menu, item: MenuItem) {
		if (!item.isEnabled) return

		state.clickListener?.onMenuItemClicked(item)
		dispatchClicked(state, item)

		if (item.itemId == NO_ITEM_ID) return

		if (item.itemId == state.selectedItemId) {
			state.changedListener?.onMenuReselect(item)
			dispatchSelectionChanged(state, SelectionEvent.RESELECT, item)
			return
		}

		val previousItem = menu.findItem(state.selectedItemId)
		previousItem?.isChecked = false
		item.isChecked = true
		state.selectedItemId = item.itemId

		if (previousItem != null) {
			val unselectedItem = wrapReactive(state, previousItem)
			state.changedListener?.onMenuUnselect(unselectedItem)
			dispatchSelectionChanged(state, SelectionEvent.UNSELECT, unselectedItem)
		}
		state.changedListener?.onMenuSelect(item)
		dispatchSelectionChanged(state, SelectionEvent.SELECT, item)
	}

	private fun handleMenuItemLongClicked(
		state: MenuSideState,
		menu: Menu,
		item: MenuItem
	): Boolean {
		if (!item.isEnabled) return false

		val consumed = state.longClickListener?.onMenuItemLongClicked(item) ?: false

		if (item.itemId == NO_ITEM_ID) return consumed

		if (item.itemId == state.longSelectedItemId) {
			state.longChangedListener?.onMenuLongReselect(item)
		} else {
			val previousItem = menu.findItem(state.longSelectedItemId)
			state.longSelectedItemId = item.itemId
			if (previousItem != null) state.longChangedListener?.onMenuLongUnselect(
				wrapReactive(
					state,
					previousItem
				)
			)
			state.longChangedListener?.onMenuLongSelect(item)
		}
		return consumed
	}

	// endregion


	// region CoordinatorLayout behavior (hide on scroll) -------------------------
	// See the class KDoc. The slide itself lives in the view -hideSearchBar/
	// showSearchBar- so it can also be driven by hand; HideOnScrollBehavior is
	// only the thin nested-scroll listener that decides WHEN to call them.

	/** Supplies [HideOnScrollBehavior] when this bar is a direct child of a [CoordinatorLayout] with no explicit `app:layout_behavior`. */
	override fun getBehavior(): CoordinatorLayout.Behavior<*> = HideOnScrollBehavior()

	/**
	 * Opt-in (`false` by default): when `true`, [HideOnScrollBehavior] hides the
	 * bar on scroll down and shows it on scroll up. Turning it off while the bar
	 * is hidden slides it back into view.
	 */
	fun setEnableHideOnScroll(enabled: Boolean) {
		hideOnScrollEnabled = enabled
		if (!enabled) showSearchBar()
	}

	/** @see setEnableHideOnScroll */
	fun isHideOnScrollEnabled(): Boolean = hideOnScrollEnabled

	/** Whether the bar is currently slid out of view -see [hideSearchBar]. */
	fun isSearchBarHidden(): Boolean = hiddenByScroll

	/**
	 * Slides the bar up out of the screen (a no-op until it has been laid out).
	 * Only meaningful as a direct child of a [CoordinatorLayout]/`FrameLayout`:
	 * inside an `AppBarLayout` the AppBarLayout owns the vertical position.
	 */
	fun hideSearchBar(animated: Boolean = true) {
		if (hiddenByScroll || !ViewCompat.isLaidOut(this)) return
		hiddenByScroll = true
		// `bottom` ignores translation, and the extra 8dp keeps the pill's elevation shadow off-screen too.
		slideTo(-(bottom + dpToPx(8)).toFloat(), animated, hiding = true)
	}

	/** Slides the bar back to its resting position. */
	fun showSearchBar(animated: Boolean = true) {
		if (!hiddenByScroll) return
		hiddenByScroll = false
		slideTo(0f, animated, hiding = false)
	}

	// M3 motion: leaving is quicker than entering (175ms accelerate / 225ms decelerate).
	private fun slideTo(targetTranslationY: Float, withAnimation: Boolean, hiding: Boolean) {
		animate().cancel()
		if (!withAnimation) {
			translationY = targetTranslationY
			return
		}
		animate()
			.translationY(targetTranslationY)
			.setDuration(if (hiding) 175L else 225L)
			.setInterpolator(if (hiding) AccelerateInterpolator() else DecelerateInterpolator())
			.start()
	}

	/**
	 * Nested-scroll [CoordinatorLayout.Behavior] that hides a [ComponentSearchBar]
	 * on scroll down and shows it on scroll up -the top-edge counterpart of
	 * Material's `HideBottomViewOnScrollBehavior`. Does nothing unless
	 * [setEnableHideOnScroll] is on, and never hides the bar while its search
	 * is ACTIVE. Attached automatically via [CoordinatorLayout.AttachedBehavior];
	 * to set it by hand use
	 * `app:layout_behavior="com.deavidig.mod.deanielig.search.widget.ComponentSearchBar$HideOnScrollBehavior"`.
	 */
	class HideOnScrollBehavior : CoordinatorLayout.Behavior<ComponentSearchBar> {

		constructor() : super()
		constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

		override fun onStartNestedScroll(
			coordinatorLayout: CoordinatorLayout,
			child: ComponentSearchBar,
			directTargetChild: View,
			target: View,
			axes: Int,
			type: Int
		): Boolean =
			child.isHideOnScrollEnabled() && (axes and ViewCompat.SCROLL_AXIS_VERTICAL) != 0

		override fun onNestedScroll(
			coordinatorLayout: CoordinatorLayout,
			child: ComponentSearchBar,
			target: View,
			dxConsumed: Int,
			dyConsumed: Int,
			dxUnconsumed: Int,
			dyUnconsumed: Int,
			type: Int,
			consumed: IntArray
		) {
			if (!child.isHideOnScrollEnabled()) return
			when {
				dyConsumed > 0 -> if (!child.isSearchActive()) child.hideSearchBar()
				dyConsumed < 0 -> child.showSearchBar()
			}
		}
	}

	// endregion


	// region AppBarLayout / insets --------------------------------------------
	// Same mechanics as ComponentToolbar: inside an AppBarLayout no Behavior is
	// involved, the AppBarLayout itself resolves scrolling exactly like it
	// would for a real Toolbar (the hide-on-scroll Behavior above only applies
	// to direct CoordinatorLayout children).

	fun attachToAppBarLayout(
		appBarLayout: AppBarLayout,
		scrollFlags: Int = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
	) {
		val params = AppBarLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
			.also { it.scrollFlags = scrollFlags }

		val currentParent = parent
		if (currentParent is ViewGroup && currentParent !== appBarLayout) currentParent.removeView(
			this
		)
		if (parent !== appBarLayout) appBarLayout.addView(this, params) else layoutParams = params
	}

	fun setAppBarScrollFlags(scrollFlags: Int) {
		val params = layoutParams
		if (params is AppBarLayout.LayoutParams) {
			params.scrollFlags = scrollFlags
			layoutParams = params
		}
	}

	/** When `true`, automatically adds top padding equal to the status bar height on edge-to-edge windows. Off by default. */
	fun setHandleWindowInsets(enabled: Boolean) {
		if (enabled) {
			ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
				val statusBarInsets = insets.getInsets(WindowInsetsCompat.Type.statusBars())
				view.setPadding(
					view.paddingLeft,
					statusBarInsets.top,
					view.paddingRight,
					view.paddingBottom
				)
				insets
			}
			requestApplyInsets()
		} else {
			ViewCompat.setOnApplyWindowInsetsListener(this, null)
			setPadding(paddingLeft, 0, paddingRight, paddingBottom)
		}
	}

	// endregion


	// region Measure / layout ---------------------------------------------------
	// A single main row: [navigationIconView][leftMenuView][ PILL, flexible ][rightMenuView].
	// The pill (a LinearLayout) is measured with an EXACT width so its
	// weighted content cell actually expands to fill the remaining space.
	// Its HEIGHT, though, is measured in two passes: first UNSPECIFIED to
	// learn how tall pillContentContainer wants to be (title + subtitle +
	// query field, whichever of those are visible), then EXACTLY at
	// whichever is bigger between that natural height and searchBarHeight
	// -this is what lets the pill grow taller on its own the moment a
	// title or subtitle is set, and shrink back to the default row height
	// once they're cleared. Everything below the pill's own boundary
	// (title, subtitle, query field, pill menus) is then handled entirely
	// by the pill's OWN internal LinearLayout pass -this class never
	// touches those children directly in onLayout.

	override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
		val availableWidth = MeasureSpec.getSize(widthMeasureSpec) - paddingStart - paddingEnd -
				contentInsetStart - contentInsetEnd

		measureFixedChild(navigationIconView, iconTouchTargetSize)

		val fixedWidth = navigationIconView.measuredWidthOrZero()
		val remainingForMenus = max(0, availableWidth - fixedWidth - minPillReserve)
		val perSideMenuCap = remainingForMenus / 2

		measureWrapContentChild(leftMenuView, perSideMenuCap)
		measureWrapContentChild(rightMenuView, perSideMenuCap)

		val pillWidth = max(
			0,
			availableWidth - fixedWidth - leftMenuView.measuredWidthOrZero() - rightMenuView.measuredWidthOrZero()
		)
		val pillWidthSpec = MeasureSpec.makeMeasureSpec(pillWidth, MeasureSpec.EXACTLY)

		pillContainer.measure(
			pillWidthSpec,
			MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
		)
		val pillHeight = max(searchBarHeight, pillContainer.measuredHeight)
		pillContainer.measure(
			pillWidthSpec,
			MeasureSpec.makeMeasureSpec(pillHeight, MeasureSpec.EXACTLY)
		)

		val mainRowHeight = max(
			pillContainer.measuredHeight,
			max(
				navigationIconView.measuredHeightOrZero(),
				max(leftMenuView.measuredHeightOrZero(), rightMenuView.measuredHeightOrZero())
			)
		)

		val desiredHeight = max(minimumHeight, mainRowHeight) + paddingTop + paddingBottom
		val resolvedWidth = resolveSize(suggestedMinimumWidth, widthMeasureSpec)
		val resolvedHeight = resolveSize(desiredHeight, heightMeasureSpec)

		setMeasuredDimension(resolvedWidth, resolvedHeight)
	}

	override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
		val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
		val width = r - l
		val rowTop = paddingTop

		val mainRowHeight = max(
			pillContainer.measuredHeight,
			max(
				navigationIconView.measuredHeightOrZero(),
				max(leftMenuView.measuredHeightOrZero(), rightMenuView.measuredHeightOrZero())
			)
		)

		var cursorStart = paddingStart + contentInsetStart
		var cursorEnd = width - paddingEnd - contentInsetEnd

		cursorStart =
			layoutChildAtStart(navigationIconView, cursorStart, rowTop, mainRowHeight, isRtl, l, r)
		cursorStart =
			layoutChildAtStart(leftMenuView, cursorStart, rowTop, mainRowHeight, isRtl, l, r)
		cursorEnd = layoutChildAtEnd(rightMenuView, cursorEnd, rowTop, mainRowHeight, isRtl, l, r)

		layoutPill(cursorStart, cursorEnd, rowTop, mainRowHeight, isRtl, l, r)
	}

	private fun layoutChildAtStart(
		child: View,
		cursorStart: Int,
		rowTop: Int,
		rowHeight: Int,
		isRtl: Boolean,
		l: Int,
		r: Int
	): Int {
		if (child.visibility == GONE) return cursorStart
		val childWidth = child.measuredWidth
		val childHeight = child.measuredHeight
		val top = rowTop + (rowHeight - childHeight) / 2

		if (isRtl) {
			val right = (r - l) - cursorStart
			val left = right - childWidth
			child.layout(left, top, right, top + childHeight)
		} else {
			child.layout(cursorStart, top, cursorStart + childWidth, top + childHeight)
		}
		return cursorStart + childWidth
	}

	private fun layoutChildAtEnd(
		child: View,
		cursorEnd: Int,
		rowTop: Int,
		rowHeight: Int,
		isRtl: Boolean,
		l: Int,
		r: Int
	): Int {
		if (child.visibility == GONE) return cursorEnd
		val childWidth = child.measuredWidth
		val childHeight = child.measuredHeight
		val top = rowTop + (rowHeight - childHeight) / 2

		if (isRtl) {
			val left = (r - l) - cursorEnd
			child.layout(left, top, left + childWidth, top + childHeight)
		} else {
			val right = cursorEnd
			val left = right - childWidth
			child.layout(left, top, right, top + childHeight)
		}
		return cursorEnd - childWidth
	}

	/** The pill fills the FULL remaining space between [cursorStart] and [cursorEnd] -it never shrinks to its content. */
	private fun layoutPill(
		cursorStart: Int,
		cursorEnd: Int,
		rowTop: Int,
		rowHeight: Int,
		isRtl: Boolean,
		l: Int,
		r: Int
	) {
		val top = rowTop + (rowHeight - pillContainer.measuredHeight) / 2
		if (isRtl) {
			val right = (r - l) - cursorStart
			val left = (r - l) - cursorEnd
			pillContainer.layout(left, top, right, top + pillContainer.measuredHeight)
		} else {
			pillContainer.layout(cursorStart, top, cursorEnd, top + pillContainer.measuredHeight)
		}
	}

	/**
	 * Gravity.START/END are already direction-aware: Android resolves them
	 * for RTL on its own. Applied directly to [titleView]/[subtitleView]'s
	 * own `gravity` by [setTitleAlignment]/[setSubtitleAlignment] -both are
	 * plain children of [pillContentContainer] now, so there's no separate
	 * layout pass to resolve this in anymore.
	 */
	private fun resolveGravity(alignment: HorizontalAlignment): Int = when (alignment) {
		HorizontalAlignment.START -> Gravity.START
		HorizontalAlignment.CENTER -> Gravity.CENTER_HORIZONTAL
		HorizontalAlignment.END -> Gravity.END
	}

	private fun measureFixedChild(child: View, size: Int) {
		if (child.visibility == GONE) return
		val spec = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
		child.measure(spec, spec)
	}

	private fun measureWrapContentChild(child: View, maxWidth: Int) {
		if (child.visibility == GONE) return
		val widthSpec = MeasureSpec.makeMeasureSpec(max(0, maxWidth), MeasureSpec.AT_MOST)
		val heightSpec = MeasureSpec.makeMeasureSpec(iconTouchTargetSize, MeasureSpec.EXACTLY)
		child.measure(widthSpec, heightSpec)
	}

	private fun View.measuredWidthOrZero() = if (visibility == GONE) 0 else measuredWidth
	private fun View.measuredHeightOrZero() = if (visibility == GONE) 0 else measuredHeight

	override fun generateDefaultLayoutParams(): LayoutParams =
		MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

	override fun generateLayoutParams(attrs: AttributeSet?): LayoutParams =
		MarginLayoutParams(context, attrs)

	override fun generateLayoutParams(p: LayoutParams?): LayoutParams = MarginLayoutParams(p)
	override fun checkLayoutParams(p: LayoutParams?): Boolean = p is MarginLayoutParams

	// endregion


	// region XML attributes -----------------------------------------------------

	/**
	 * The `*MenuActive` attributes accept either a `@menu/...` reference
	 * ([ActiveMenuMode.CUSTOM], inflated into [side]) or the enum values
	 * `none` / `recycle`.
	 */
	private fun readActiveMenuAttr(typedArray: TypedArray, index: Int, side: MenuSide) {
		if (!typedArray.hasValue(index)) return
		val menuRes = typedArray.getResourceId(index, 0)
		if (menuRes != 0) {
			inflateMenu(side, menuRes)
		} else {
			val recycle = typedArray.getInt(index, 0) == ACTIVE_MENU_ATTR_RECYCLE
			setActiveMenuMode(side, if (recycle) ActiveMenuMode.RECYCLE else ActiveMenuMode.NONE)
		}
	}

	private fun applyXmlAttributes(attributeSet: AttributeSet, defStyleAttr: Int) {
		/*val typedArray = context.obtainStyledAttributes(
			attributeSet,
			R.styleable.ComponentSearchBar,
			defStyleAttr,
			0
		)
		try {
			typedArray.getString(R.styleable.ComponentSearchBar_title)?.let { setTitle(it) }
			typedArray.getString(R.styleable.ComponentSearchBar_subtitle)?.let { setSubtitle(it) }

			if (typedArray.hasValue(R.styleable.ComponentSearchBar_titleTextColor)) {
				setTitleTextColor(
					typedArray.getColor(
						R.styleable.ComponentSearchBar_titleTextColor,
						titleView.currentTextColor
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_titleTextSize)) {
				val sizePx = typedArray.getDimension(
					R.styleable.ComponentSearchBar_titleTextSize,
					titleView.textSize
				)
				setTitleTextSize(sizePx / resources.displayMetrics.scaledDensity)
			}
			typedArray.getResourceId(R.styleable.ComponentSearchBar_titleTextAppearance, 0)
				.takeIf { it != 0 }?.let { setTitleTextAppearance(it) }

			if (typedArray.hasValue(R.styleable.ComponentSearchBar_subtitleTextColor)) {
				setSubtitleTextColor(
					typedArray.getColor(
						R.styleable.ComponentSearchBar_subtitleTextColor,
						subtitleView.currentTextColor
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_subtitleTextSize)) {
				val sizePx = typedArray.getDimension(
					R.styleable.ComponentSearchBar_subtitleTextSize,
					subtitleView.textSize
				)
				setSubtitleTextSize(sizePx / resources.displayMetrics.scaledDensity)
			}
			typedArray.getResourceId(R.styleable.ComponentSearchBar_subtitleTextAppearance, 0)
				.takeIf { it != 0 }?.let { setSubtitleTextAppearance(it) }

			typedArray.getInt(R.styleable.ComponentSearchBar_titleAlignment, titleAlignment.ordinal)
				.let { setTitleAlignment(HorizontalAlignment.values()[it]) }
			typedArray.getInt(
				R.styleable.ComponentSearchBar_subtitleAlignment,
				subtitleAlignment.ordinal
			)
				.let { setSubtitleAlignment(HorizontalAlignment.values()[it]) }

			typedArray.getDrawable(R.styleable.ComponentSearchBar_navigationIcon)
				?.let { setNavigationIcon(it) }
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_navigationIconTint)) {
				setNavigationIconTint(
					typedArray.getColor(
						R.styleable.ComponentSearchBar_navigationIconTint,
						Color.BLACK
					)
				)
			}
			typedArray.getString(R.styleable.ComponentSearchBar_navigationContentDescription)
				?.let { setNavigationContentDescription(it) }

			typedArray.getDrawable(R.styleable.ComponentSearchBar_searchNavigationIcon)
				?.let { setSearchNavigationIcon(it) }
			// typedArray.getDrawable(R.styleable.ComponentSearchBar_searchNavigationActiveIcon)?.let { setSearchNavigationActiveIcon(it) }
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_searchNavigationIconTint)) {
				setSearchNavigationIconTint(
					typedArray.getColor(
						R.styleable.ComponentSearchBar_searchNavigationIconTint,
						Color.BLACK
					)
				)
			}
			typedArray.getString(R.styleable.ComponentSearchBar_searchNavigationContentDescription)
				?.let { setSearchNavigationContentDescription(it) }

			typedArray.getString(R.styleable.ComponentSearchBar_android_hint)
				?.let { setQueryHint(it) }
			typedArray.getString(R.styleable.ComponentSearchBar_android_text)?.let { setQuery(it) }
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_clearIconEnable)) {
				setClearIconEnabled(
					typedArray.getBoolean(
						R.styleable.ComponentSearchBar_clearIconEnable,
						true
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_clearIconTint)) {
				setClearIconTint(
					typedArray.getColor(
						R.styleable.ComponentSearchBar_clearIconTint,
						Color.BLACK
					)
				)
			}

			typedArray.getResourceId(R.styleable.ComponentSearchBar_leftMenu, 0).takeIf { it != 0 }
				?.let { inflateLeftMenu(it) }
			typedArray.getResourceId(R.styleable.ComponentSearchBar_rightMenu, 0).takeIf { it != 0 }
				?.let { inflateRightMenu(it) }
			typedArray.getResourceId(R.styleable.ComponentSearchBar_pillMenuLeft, 0)
				.takeIf { it != 0 }?.let { inflatePillLeftMenu(it) }
			typedArray.getResourceId(R.styleable.ComponentSearchBar_pillMenuRight, 0)
				.takeIf { it != 0 }?.let { inflatePillRightMenu(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_leftOverflowIcon)
				?.let { setLeftOverflowIcon(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_rightOverflowIcon)
				?.let { setRightOverflowIcon(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_pillMenuLeftOverflowIcon)
				?.let { setPillLeftOverflowIcon(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_pillMenuRightOverflowIcon)
				?.let { setPillRightOverflowIcon(it) }

			// ACTIVE-state twins of the four menus above
			readActiveMenuAttr(
				typedArray,
				R.styleable.ComponentSearchBar_leftMenuActive,
				MenuSide.LEFT_ACTIVE
			)
			readActiveMenuAttr(
				typedArray,
				R.styleable.ComponentSearchBar_rightMenuActive,
				MenuSide.RIGHT_ACTIVE
			)
			readActiveMenuAttr(
				typedArray,
				R.styleable.ComponentSearchBar_pillMenuLeftActive,
				MenuSide.PILL_LEFT_ACTIVE
			)
			readActiveMenuAttr(
				typedArray,
				R.styleable.ComponentSearchBar_pillMenuRightActive,
				MenuSide.PILL_RIGHT_ACTIVE
			)
			typedArray.getDrawable(R.styleable.ComponentSearchBar_leftOverflowIconActive)
				?.let { setLeftActiveOverflowIcon(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_rightOverflowIconActive)
				?.let { setRightActiveOverflowIcon(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_pillMenuLeftOverflowIconActive)
				?.let { setPillLeftActiveOverflowIcon(it) }
			typedArray.getDrawable(R.styleable.ComponentSearchBar_pillMenuRightOverflowIconActive)
				?.let { setPillRightActiveOverflowIcon(it) }

			if (typedArray.hasValue(R.styleable.ComponentSearchBar_enableHideOnScroll)) {
				setEnableHideOnScroll(
					typedArray.getBoolean(
						R.styleable.ComponentSearchBar_enableHideOnScroll,
						false
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_menuTransitionEnabled)) {
				setMenuTransitionEnabled(
					typedArray.getBoolean(
						R.styleable.ComponentSearchBar_menuTransitionEnabled,
						true
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_navigationTransitionEnabled)) {
				setNavigationTransitionEnabled(
					typedArray.getBoolean(
						R.styleable.ComponentSearchBar_navigationTransitionEnabled,
						false
					)
				)
			}

			if (typedArray.hasValue(R.styleable.ComponentSearchBar_pillBackgroundColor)) {
				setPillBackgroundColor(
					typedArray.getColor(
						R.styleable.ComponentSearchBar_pillBackgroundColor,
						Color.LTGRAY
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_pillElevation)) {
				setPillElevation(
					typedArray.getDimension(
						R.styleable.ComponentSearchBar_pillElevation,
						pillElevation
					)
				)
			}

			if (typedArray.hasValue(R.styleable.ComponentSearchBar_contentInsetStartWithNavigation)) {
				setContentInsetStartWithNavigation(
					typedArray.getDimensionPixelSize(
						R.styleable.ComponentSearchBar_contentInsetStartWithNavigation,
						contentInsetStart
					)
				)
			}
			if (typedArray.hasValue(R.styleable.ComponentSearchBar_contentInsetEnd)) {
				setContentInsetEnd(
					typedArray.getDimensionPixelSize(
						R.styleable.ComponentSearchBar_contentInsetEnd,
						contentInsetEnd
					)
				)
			}
		} finally {
			typedArray.recycle()
		}*/
	}

	// endregion


	// Color/typography roles are read from the ACTIVE THEME -nothing is
	// hardcoded- so a custom Material 3 theme is inherited automatically,
	// exactly like `ComponentToolbar` does.
	private fun applyMaterial3Defaults() {
		val onSurface = resolveThemeColor(
			com.google.android.material.R.attr.colorOnSurface,
			resolveDefaultIconTintColor()
		)
		val onSurfaceVariant =
			resolveThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface)

		resolveThemeAttrResId(com.google.android.material.R.attr.textAppearanceTitleLarge)
			.takeIf { it != 0 }?.let { setTitleTextAppearance(it) }
		resolveThemeAttrResId(com.google.android.material.R.attr.textAppearanceTitleMedium)
			.takeIf { it != 0 }?.let { setSubtitleTextAppearance(it) }
		resolveThemeAttrResId(com.google.android.material.R.attr.textAppearanceBodyLarge)
			.takeIf { it != 0 }?.let { setQueryTextAppearance(it) }

		setNavigationIconTint(onSurface)
		setSearchNavigationIconTint(onSurfaceVariant)
		setClearIconTint(onSurfaceVariant)
		queryEditText.setHintTextColor(onSurfaceVariant)
		menuIconTint = onSurfaceVariant
		applyOverflowButtonTint()
		refreshPillBackground()
	}

	// Requires the view to have an `id` for Android's standard state-saving
	// to pick it up -same requirement `ComponentToolbar` has.
	override fun onSaveInstanceState(): Parcelable {
		val superState = super.onSaveInstanceState()
		val state = SavedState(superState)
		state.query = queryEditText.text?.toString()
		state.selectedLeftItemId = leftState.selectedItemId
		state.selectedRightItemId = rightState.selectedItemId
		state.selectedPillLeftItemId = pillLeftState.selectedItemId
		state.selectedPillRightItemId = pillRightState.selectedItemId
		state.selectedLeftActiveItemId = leftActiveState.selectedItemId
		state.selectedRightActiveItemId = rightActiveState.selectedItemId
		state.selectedPillLeftActiveItemId = pillLeftActiveState.selectedItemId
		state.selectedPillRightActiveItemId = pillRightActiveState.selectedItemId
		state.titleAlignmentOrdinal = titleAlignment.ordinal
		state.subtitleAlignmentOrdinal = subtitleAlignment.ordinal
		state.isSearchActive = searchActive
		return state
	}

	override fun onRestoreInstanceState(state: Parcelable?) {
		if (state !is SavedState) {
			super.onRestoreInstanceState(state)
			return
		}
		super.onRestoreInstanceState(state.superState)

		setQuery(state.query)
		leftState.selectedItemId = state.selectedLeftItemId
		rightState.selectedItemId = state.selectedRightItemId
		pillLeftState.selectedItemId = state.selectedPillLeftItemId
		pillRightState.selectedItemId = state.selectedPillRightItemId
		leftActiveState.selectedItemId = state.selectedLeftActiveItemId
		rightActiveState.selectedItemId = state.selectedRightActiveItemId
		pillLeftActiveState.selectedItemId = state.selectedPillLeftActiveItemId
		pillRightActiveState.selectedItemId = state.selectedPillRightActiveItemId
		setTitleAlignment(HorizontalAlignment.values()[state.titleAlignmentOrdinal])
		setSubtitleAlignment(HorizontalAlignment.values()[state.subtitleAlignmentOrdinal])
		setSearchActive(state.isSearchActive)

		leftState.menu?.findItem(leftState.selectedItemId)?.isChecked = true
		rightState.menu?.findItem(rightState.selectedItemId)?.isChecked = true
		pillLeftState.menu?.findItem(pillLeftState.selectedItemId)?.isChecked = true
		pillRightState.menu?.findItem(pillRightState.selectedItemId)?.isChecked = true
		leftActiveState.menu?.findItem(leftActiveState.selectedItemId)?.isChecked = true
		rightActiveState.menu?.findItem(rightActiveState.selectedItemId)?.isChecked = true
		pillLeftActiveState.menu?.findItem(pillLeftActiveState.selectedItemId)?.isChecked =
			true
		pillRightActiveState.menu?.findItem(pillRightActiveState.selectedItemId)?.isChecked =
			true
		requestLayout()
	}

	private class SavedState : BaseSavedState {
		var query: String? = null
		var selectedLeftItemId: Int = NO_ITEM_ID
		var selectedRightItemId: Int = NO_ITEM_ID
		var selectedPillLeftItemId: Int = NO_ITEM_ID
		var selectedPillRightItemId: Int = NO_ITEM_ID
		var selectedLeftActiveItemId: Int = NO_ITEM_ID
		var selectedRightActiveItemId: Int = NO_ITEM_ID
		var selectedPillLeftActiveItemId: Int = NO_ITEM_ID
		var selectedPillRightActiveItemId: Int = NO_ITEM_ID
		var titleAlignmentOrdinal: Int = 0
		var subtitleAlignmentOrdinal: Int = 0
		var isSearchActive: Boolean = false

		constructor(superState: Parcelable?) : super(superState)

		constructor(parcel: Parcel) : super(parcel) {
			query = parcel.readString()
			selectedLeftItemId = parcel.readInt()
			selectedRightItemId = parcel.readInt()
			selectedPillLeftItemId = parcel.readInt()
			selectedPillRightItemId = parcel.readInt()
			selectedLeftActiveItemId = parcel.readInt()
			selectedRightActiveItemId = parcel.readInt()
			selectedPillLeftActiveItemId = parcel.readInt()
			selectedPillRightActiveItemId = parcel.readInt()
			titleAlignmentOrdinal = parcel.readInt()
			subtitleAlignmentOrdinal = parcel.readInt()
			isSearchActive = parcel.readInt() != 0
		}

		override fun writeToParcel(out: Parcel, flags: Int) {
			super.writeToParcel(out, flags)
			out.writeString(query)
			out.writeInt(selectedLeftItemId)
			out.writeInt(selectedRightItemId)
			out.writeInt(selectedPillLeftItemId)
			out.writeInt(selectedPillRightItemId)
			out.writeInt(selectedLeftActiveItemId)
			out.writeInt(selectedRightActiveItemId)
			out.writeInt(selectedPillLeftActiveItemId)
			out.writeInt(selectedPillRightActiveItemId)
			out.writeInt(titleAlignmentOrdinal)
			out.writeInt(subtitleAlignmentOrdinal)
			out.writeInt(if (isSearchActive) 1 else 0)
		}

		companion object CREATOR : Parcelable.Creator<SavedState> {
			override fun createFromParcel(parcel: Parcel) = SavedState(parcel)
			override fun newArray(size: Int): Array<SavedState?> = arrayOfNulls(size)
		}
	}


	private fun dpToPx(dp: Int): Int =
		TypedValue.applyDimension(
			TypedValue.COMPLEX_UNIT_DIP,
			dp.toFloat(),
			resources.displayMetrics
		).toInt()

	/**
	 * A bounded ripple (smaller than the 48dp touch target) -identical to
	 * `ComponentToolbar.createCompactRipple`, duplicated here on purpose:
	 * this class is intentionally self-contained rather than sharing a
	 * base class with `ComponentToolbar`, so it can be dropped into a
	 * project on its own. Extracting a shared `ComponentBarUtils` object is
	 * a reasonable follow-up if both components keep growing in parallel.
	 */
	private fun createCompactRipple(): Drawable {
		val typedValue = TypedValue()
		val resolved =
			context.theme.resolveAttribute(android.R.attr.colorControlHighlight, typedValue, true)
		val rippleColorInt = if (resolved) {
			if (typedValue.resourceId != 0) ContextCompat.getColor(
				context,
				typedValue.resourceId
			) else typedValue.data
		} else {
			Color.LTGRAY
		}
		val mask = ShapeDrawable(OvalShape())
		val ripple = RippleDrawable(ColorStateList.valueOf(rippleColorInt), null, mask)
		return InsetDrawable(ripple, rippleInset)
	}

	private fun resolveDefaultIconTintColor(): Int {
		val typedValue = TypedValue()
		val resolved =
			context.theme.resolveAttribute(android.R.attr.textColorPrimary, typedValue, true)
		return if (resolved && typedValue.resourceId != 0) {
			ContextCompat.getColor(context, typedValue.resourceId)
		} else {
			Color.DKGRAY
		}
	}

	private fun resolveThemeColor(@AttrRes attrId: Int, fallback: Int): Int {
		val typedValue = TypedValue()
		if (!context.theme.resolveAttribute(attrId, typedValue, true)) return fallback
		return if (typedValue.resourceId != 0) ContextCompat.getColor(
			context,
			typedValue.resourceId
		) else typedValue.data
	}

	private fun resolveThemeAttrResId(@AttrRes attrId: Int): Int {
		val typedValue = TypedValue()
		return if (context.theme.resolveAttribute(
				attrId,
				typedValue,
				true
			)
		) typedValue.resourceId else 0
	}

	/**
	 * Menu container that can report a width other than its natural one -which is
	 * all the resize animation needs: [onMeasure] of the bar (outer slots) and
	 * of the pill (inner slots) just read `measuredWidth`, so the pill grows or
	 * shrinks on its own. Anything wider than the reported width is clipped.
	 */
	private class MenuSlotLayout(context: Context) : LinearLayout(context) {
		var widthOverride: Int = NO_WIDTH_OVERRIDE

		override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
			super.onMeasure(widthMeasureSpec, heightMeasureSpec)
			if (widthOverride != NO_WIDTH_OVERRIDE) setMeasuredDimension(
				widthOverride,
				measuredHeight
			)
		}

		override fun dispatchDraw(canvas: Canvas) {
			if (widthOverride == NO_WIDTH_OVERRIDE) {
				super.dispatchDraw(canvas)
				return
			}
			val checkpoint = canvas.save()
			canvas.clipRect(0, 0, width, height)
			super.dispatchDraw(canvas)
			canvas.restoreToCount(checkpoint)
		}
	}

	/** A hand-drawn three-dot drawable for overflow buttons -see `ComponentToolbar.ThreeDotsDrawable`. */
	private class ThreeDotsDrawable(@ColorInt private val color: Int) : Drawable() {
		private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			this.color = this@ThreeDotsDrawable.color
			style = Paint.Style.FILL
		}

		override fun draw(canvas: Canvas) {
			val bounds = bounds
			val centerY = bounds.exactCenterY()
			val radius = min(bounds.width(), bounds.height()) / 10f
			val spacing = radius * 3.2f
			val centerX = bounds.exactCenterX()

			canvas.drawCircle(centerX - spacing, centerY, radius, paint)
			canvas.drawCircle(centerX, centerY, radius, paint)
			canvas.drawCircle(centerX + spacing, centerY, radius, paint)
		}

		override fun setAlpha(alpha: Int) {
			paint.alpha = alpha
		}

		override fun setColorFilter(colorFilter: ColorFilter?) {
			paint.colorFilter = colorFilter
		}

		override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
	}

	/** Hand-drawn magnifying-glass glyph -the default INNER search navigation icon; needs no drawable resource. */
	private class SearchGlyphDrawable(@ColorInt private val color: Int) : Drawable() {
		private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			this.color = this@SearchGlyphDrawable.color
			style = Paint.Style.STROKE
			strokeCap = Paint.Cap.ROUND
		}

		override fun draw(canvas: Canvas) {
			val bounds = bounds
			val size = min(bounds.width(), bounds.height()).toFloat()
			paint.strokeWidth = size * 0.09f

			val radius = size * 0.26f
			val cx = bounds.exactCenterX() - size * 0.07f
			val cy = bounds.exactCenterY() - size * 0.07f
			canvas.drawCircle(cx, cy, radius, paint)

			val handleStart = cx + radius * 0.78f
			val handleEnd = cx + radius * 1.85f
			canvas.drawLine(handleStart, cy + radius * 0.78f, handleEnd, cy + radius * 1.85f, paint)
		}

		override fun setAlpha(alpha: Int) {
			paint.alpha = alpha
		}

		override fun setColorFilter(colorFilter: ColorFilter?) {
			paint.colorFilter = colorFilter
		}

		override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
	}

	/** Hand-drawn "x" glyph -the default clear-query icon; needs no drawable resource. */
	private class ClearGlyphDrawable(@ColorInt private val color: Int) : Drawable() {
		private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			this.color = this@ClearGlyphDrawable.color
			style = Paint.Style.STROKE
			strokeCap = Paint.Cap.ROUND
		}

		override fun draw(canvas: Canvas) {
			val bounds = bounds
			val size = min(bounds.width(), bounds.height()).toFloat()
			paint.strokeWidth = size * 0.09f
			val inset = size * 0.3f
			canvas.drawLine(
				bounds.left + inset,
				bounds.top + inset,
				bounds.right - inset,
				bounds.bottom - inset,
				paint
			)
			canvas.drawLine(
				bounds.right - inset,
				bounds.top + inset,
				bounds.left + inset,
				bounds.bottom - inset,
				paint
			)
		}

		override fun setAlpha(alpha: Int) {
			paint.alpha = alpha
		}

		override fun setColorFilter(colorFilter: ColorFilter?) {
			paint.colorFilter = colorFilter
		}

		override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
	}

	/** Hand-drawn back-arrow glyph -the default ACTIVE search-navigation icon; needs no drawable resource. */
	private class BackArrowGlyphDrawable(@ColorInt private val color: Int) : Drawable() {
		private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			this.color = this@BackArrowGlyphDrawable.color
			style = Paint.Style.STROKE
			strokeCap = Paint.Cap.ROUND
			strokeJoin = Paint.Join.ROUND
		}

		override fun draw(canvas: Canvas) {
			val bounds = bounds
			val size = min(bounds.width(), bounds.height()).toFloat()
			paint.strokeWidth = size * 0.09f

			val cx = bounds.exactCenterX()
			val cy = bounds.exactCenterY()
			val halfShaft = size * 0.28f
			val headSize = size * 0.22f

			canvas.drawLine(cx - halfShaft, cy, cx + halfShaft, cy, paint)
			canvas.drawLine(cx - halfShaft, cy, cx - halfShaft + headSize, cy - headSize, paint)
			canvas.drawLine(cx - halfShaft, cy, cx - halfShaft + headSize, cy + headSize, paint)
		}

		override fun setAlpha(alpha: Int) {
			paint.alpha = alpha
		}

		override fun setColorFilter(colorFilter: ColorFilter?) {
			paint.colorFilter = colorFilter
		}

		override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
	}
}