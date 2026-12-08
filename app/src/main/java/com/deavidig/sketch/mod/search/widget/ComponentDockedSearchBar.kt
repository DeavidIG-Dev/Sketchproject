package com.deavidig.sketch.mod.search.widget

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.content.res.TypedArray
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Parcel
import android.os.Parcelable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.MenuRes
import androidx.annotation.Px
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.deavidig.sketch.project.R
import com.google.android.material.color.MaterialColors
import kotlin.math.max
import kotlin.math.min
import com.google.android.material.R as MR

/**
 * A Material Design 3 **DockedSearchBar** (the Android-View counterpart of Jetpack Compose's
 * `DockedSearchBar`) built on top of [ComponentSearchBar].
 *
 * It does NOT re-implement the search bar: it is a WRAPPER around a real [ComponentSearchBar] that is kept
 * private -never handed out- and exposes ALL of the bar's public API itself, with the same names and
 * signatures, so everything that bar already offers (title/subtitle, outer `navigationIcon`,
 * inner `searchNavigationIcon`, clear icon, the four menus `leftMenu`/`rightMenu`/`pillMenuLeft`/
 * `pillMenuRight` with overflow, every listener, pill styling...) is available unchanged, and every
 * `ComponentSearchBar` XML attribute is accepted directly on this view.
 *
 * What this class adds is the **docked panel**: the children declared inside this view (results,
 * suggestions, history...) are shown under the pill, aligned to its edges, while the search is
 * active ([ComponentSearchBar.setSearchActive]). The panel opens with a reveal animation.
 *
 * ### Styles: joined / unjoined
 * - `Widget.ComponentMaterial.ComponentDockedSearchBar.Unjoined` (default): the panel is its own
 *   rounded surface, separated from the pill by a small gap.
 * - `Widget.ComponentMaterial.ComponentDockedSearchBar.Joined`: the panel is glued to the pill and
 *   both become ONE rounded surface (like Compose's expanded docked bar).
 *
 * Apply one with `style="@style/..."`, with `app:dockedJoined`, or with [setJoined].
 *
 * ### `forceSpaceDocked`
 * - `true` ("space" mode): the panel is part of the layout, so it takes room and pushes the
 *   siblings below this view down while the search is active.
 * - `false` (default, "overlay" mode): on activation a scrim fades in over the whole window and the
 *   panel opens, while the bar and the panel are lifted into an overlay added to the window's root
 *   so only they stay visible. The overlay lives in the SAME window as the screen (no second window,
 *   so no window fade and no keyboard hand-over), and a placeholder keeps the original space, so
 *   nothing in the layout jumps. Tapping the scrim, the back button or the search navigation icon
 *   closes everything with the reverse animation.
 *
 * ### Control
 * The dock controls the bar: [open], [close], [toggle] and [setSearchActive] drive it, and they are the
 * smoothest way to do it -in overlay mode the bar is lifted into the overlay BEFORE it changes state and
 * brought back AFTER its menu transition has ended, so nothing is ever detached half-way through an
 * animation (the bar cancels its own menu transition when it is detached, which is what caused the flicker).
 * When the bar is activated on its own (its inner icon), the dock lifts it in that same frame and fades the
 * menus back in.
 *
 * ### Usage (XML)
 * ```xml
 * <com.deavidig.mod.deanielig.search.widget.ComponentDockedSearchBar
 *     android:id="@+id/dockedSearchBar"
 *     style="@style/Widget.ComponentMaterial.ComponentDockedSearchBar.Joined"
 *     android:layout_width="match_parent"
 *     android:layout_height="wrap_content"
 *     app:title="Inbox"
 *     android:hint="Search"
 *     app:navigationIcon="@drawable/ic_menu_hamburger_24"
 *     app:forceSpaceDocked="false">
 *
 *     <androidx.recyclerview.widget.RecyclerView
 *         android:layout_width="match_parent"
 *         android:layout_height="wrap_content" />
 * </com.deavidig.mod.deanielig.search.widget.ComponentDockedSearchBar>
 * ```
 *
 * ### Usage (Kotlin)
 * ```kotlin
 * docked.setOnQueryTextChangeListener { text -> adapter.filter(text) }   // same API as ComponentSearchBar
 * docked.setOnSearchActiveChangeListener { active -> /* ... */ }
 * docked.setJoined(true)
 * docked.setForceSpaceDocked(true)
 * ```
 *
 * ### Code only (no XML at all)
 * ```kotlin
 * val docked = ComponentDockedSearchBar(context).apply {
 *     id = R.id.docked_search_bar // needed for state saving
 *     setTitle("Inbox")
 *     setQueryHint("Search")
 *     setNavigationIcon(hamburgerDrawable)
 *     setJoined(true)
 *     setForceSpaceDocked(false)
 *     setPillRightMenu(createMenu().apply { addItem(R.id.action_avatar, "Profile") })
 *     addView(resultsView) // lands in the docked panel, just like an XML child
 * }
 * ```
 *
 * Notes:
 * - The bar is private, so the API that cannot work from inside this view is not passed through: the OUTER
 *   active menus (forbidden while the dock is open) and hide-on-scroll (`setEnableHideOnScroll`,
 *   `hideSearchBar`, `showSearchBar`, `attachToAppBarLayout`, `setAppBarScrollFlags`), which act on the bar's
 *   own parent. `setSearchActive`, `setOnSearchActiveChangeListener` and the three `setPill*` appearance
 *   functions are overridden because they need the dock's cooperation.
 * - Scroll flags (`app:layout_scrollFlags`) go on THIS view when it lives inside an `AppBarLayout`.
 * - The overlay mode needs the view to be attached to a window; closing it with the back button needs the
 *   host to be a `ComponentActivity` (any `AppCompatActivity` is).
 * - In the joined style the pill's own shadow is turned off and the shared surface casts it instead.
 * - The dock's menus (`dockedMenuLeft` / `dockedMenuRight`) are the bar's `pillMenuLeftActive` /
 *   `pillMenuRightActive` menus: INSIDE the pill only, shown while the dock is open, swapped in by the
 *   bar's own fade/resize transition, with the regular pill menus coming back when it closes. Values:
 *   `@menu/...` (own menu), `recycle` (keep the regular pill menu; this view's default) or `none`.
 * - The menus OUTSIDE the pill are forbidden while the dock is open (`leftMenuActive` /
 *   `rightMenuActive` are ignored and kept at NONE), so only the inner ones remain.
 * - In the joined style a divider separates the pill from the panel (`dockedDividerEnabled`,
 *   `dockedDividerColor`, `dockedDividerHeight`; `colorOutlineVariant` and 1dp by default).
 *
 * @author DeanielIG, DeavidIG
 */
class ComponentDockedSearchBar @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

	companion object {
		private const val PANEL_GAP_DP = 4
		private const val DEFAULT_CONTENT_MAX_HEIGHT_DP = 240
		private const val DEFAULT_ELEVATION_DP = 2
		private const val DEFAULT_SCRIM_COLOR = 0x52000000 // black @ 32%, the M3 scrim
		private const val ANIM_DURATION = 250L
		private const val BAR_IDLE_TIMEOUT_MS =
			1000L // safety net while waiting for the bar's menu transition
		private const val ATTR_RECYCLE =
			1 // `recycle` in the *MenuActive / dockedMenu* enum attributes
	}

	/**
	 * The dock's two menu slots, both INSIDE the pill (outside the pill is forbidden while the dock is open):
	 * [LEFT] leads the pill's content, [RIGHT] trails it. They are the bar's `pillMenuLeftActive` /
	 * `pillMenuRightActive` menus, so they only show while the dock is open.
	 */
	enum class DockedMenuSide { LEFT, RIGHT }

	// region State (everything private; public API through getters/setters) ----------------------

	private var initialized = false
	private var internalChange = false

	private val searchBar: ComponentSearchBar = ComponentSearchBar(context)
	private val panel: DockedPanel = DockedPanel(context)
	private val placeholder: View = View(context)
	private val surface = JoinedSurface()

	private val barParams = LinearLayout.LayoutParams(
		ViewGroup.LayoutParams.MATCH_PARENT,
		ViewGroup.LayoutParams.WRAP_CONTENT
	)
	private val panelParams = LinearLayout.LayoutParams(
		ViewGroup.LayoutParams.MATCH_PARENT,
		ViewGroup.LayoutParams.WRAP_CONTENT
	)

	private var joined: Boolean = false
	private var forceSpaceDocked: Boolean = false
	private var contentMaxHeightPx: Int = dpToPx(DEFAULT_CONTENT_MAX_HEIGHT_DP)

	private var scrimEnabled: Boolean = true

	@ColorInt
	private var scrimColor: Int = DEFAULT_SCRIM_COLOR

	@ColorInt
	private var pillColor: Int? = null

	@ColorInt
	private var panelColor: Int? = null
	private var panelCornerRadius: Float? = null
	private var dividerEnabled: Boolean = true

	@ColorInt
	private var dividerColor: Int? = null
	private var dividerHeightPx: Int = dpToPx(1)
	private var pillElevation: Float = dpToPx(DEFAULT_ELEVATION_DP).toFloat()
	private var panelElevation: Float = dpToPx(DEFAULT_ELEVATION_DP).toFloat()

	private var overlay: Overlay? = null
	private var overlayRestorePending = false
	private var revealAnimator: ValueAnimator? = null

	// Whether the XML gave the bar its own `pillMenu*Active` value; if so the dock does not apply its default (RECYCLE).
	private var pillLeftActiveExplicit = false
	private var pillRightActiveExplicit = false

	private var searchActiveListener: ComponentSearchBar.OnSearchActiveChangeListener? = null

	// endregion


	// region Internal types ---------------------------------------------------------------------

	/**
	 * Surface under the pill. It caps its own height at [maxHeightPx] (0 = unbounded) and opens with
	 * a reveal: [reveal] 0..1 scales the measured height (children stay clipped at the top) and fades it.
	 */
	private class DockedPanel(context: Context) : FrameLayout(context) {
		var maxHeightPx: Int = 0

		var reveal: Float = 1f
			set(value) {
				val v = value.coerceIn(0f, 1f)
				if (field == v) return
				field = v
				alpha = v
				requestLayout()
			}

		/** Line drawn over the top edge of the panel (joined style: it separates the pill from the content). */
		var dividerVisible: Boolean = false
			set(value) {
				if (field != value) {
					field = value; invalidate()
				}
			}
		var dividerHeightPx: Int = 1
			set(value) {
				if (field != value) {
					field = value; invalidate()
				}
			}
		private val dividerPaint = Paint()

		fun setDividerColor(@ColorInt color: Int) {
			dividerPaint.color = color
			invalidate()
		}

		override fun dispatchDraw(canvas: Canvas) {
			super.dispatchDraw(canvas)
			if (dividerVisible && dividerHeightPx > 0) {
				canvas.drawRect(0f, 0f, width.toFloat(), dividerHeightPx.toFloat(), dividerPaint)
			}
		}

		override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
			val spec = if (maxHeightPx > 0) {
				when (MeasureSpec.getMode(heightMeasureSpec)) {
					MeasureSpec.EXACTLY -> heightMeasureSpec
					MeasureSpec.AT_MOST -> MeasureSpec.makeMeasureSpec(
						min(
							MeasureSpec.getSize(
								heightMeasureSpec
							), maxHeightPx
						), MeasureSpec.AT_MOST
					)

					else -> MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
				}
			} else heightMeasureSpec
			super.onMeasure(widthMeasureSpec, spec)
			if (reveal < 1f) setMeasuredDimension(measuredWidth, (measuredHeight * reveal).toInt())
		}
	}

	/** Single rounded rect (pill + panel) drawn behind the bar in the joined style; the host's outline follows it. */
	private class JoinedSurface : Drawable() {
		val rect = RectF()
		var radius = 0f
		private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

		fun setFillColor(@ColorInt color: Int) {
			paint.color = color
			invalidateSelf()
		}

		override fun draw(canvas: Canvas) {
			if (!rect.isEmpty) canvas.drawRoundRect(rect, radius, radius, paint)
		}

		override fun setAlpha(alpha: Int) {
			paint.alpha = alpha; invalidateSelf()
		}

		override fun setColorFilter(colorFilter: ColorFilter?) {
			paint.colorFilter = colorFilter; invalidateSelf()
		}

		@Deprecated("Deprecated in Java")
		override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
	}

	/**
	 * Everything the overlay mode needs while it is showing. [host] is the window's own root (decor view):
	 * the overlay lives in the SAME window as the screen, so there is no second window to fade or to hand the
	 * keyboard over to.
	 */
	private class Overlay(
		val host: ViewGroup,
		val root: FrameLayout,
		val scrim: View,
		val stack: LinearLayout
	) {
		var panelTop: Int = 0
		var bottomInset: Int = 0
		var rootHeight: Int = 0
		var ready: Boolean = false
		var closing: Boolean = false
		var backCallback: OnBackPressedCallback? = null
		var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
	}

	private val surfaceOutline = object : ViewOutlineProvider() {
		override fun getOutline(view: View, outline: Outline) {
			val r = surface.rect
			if (r.isEmpty) outline.setEmpty()
			else outline.setRoundRect(
				r.left.toInt(),
				r.top.toInt(),
				r.right.toInt(),
				r.bottom.toInt(),
				surface.radius
			)
		}
	}

	/** Joined panel: only the bottom corners are rounded (the top ones sit off-screen), so content is clipped like the surface. */
	private val joinedPanelOutline = object : ViewOutlineProvider() {
		override fun getOutline(view: View, outline: Outline) {
			val r = surface.radius
			outline.setRoundRect(0, -r.toInt(), view.width, view.height, r)
		}
	}

	// endregion

	init {
		orientation = VERTICAL
		clipChildren = false
		clipToPadding = false

		panel.visibility = GONE
		panel.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
			override fun onChildViewAdded(parent: View?, child: View?) =
				updatePanelVisibility(animate = false)

			override fun onChildViewRemoved(parent: View?, child: View?) =
				updatePanelVisibility(animate = false)
		})
		panel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateJoinedSurface() }
		placeholder.visibility = GONE

		searchBar.setOnSearchActiveChangeListener { active -> onSearchActiveChanged(active) }
		searchBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
			syncPanelBounds()
			updateJoinedSurface()
		}

		internalChange = true
		super.addView(searchBar, barParams)
		super.addView(panel, panelParams)
		super.addView(
			placeholder,
			LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0)
		)
		internalChange = false

		if (attrs != null) forwardSearchBarAttributes(attrs, defStyleAttr)
		applyDockedMenuRules()
		if (attrs != null) readOwnAttributes(attrs, defStyleAttr)
		initialized = true
		applyAppearance()
	}


	// region XML attributes -----------------------------------------------------------------------

	/** Applies every `ComponentSearchBar` attribute found on this view to the inner bar (same mapping as the bar itself). */
	private fun forwardSearchBarAttributes(attrs: AttributeSet, defStyleAttr: Int) {
		/*val a =
			context.obtainStyledAttributes(attrs, R.styleable.ComponentSearchBar, defStyleAttr, 0)
		try {
			val bar = searchBar
			a.getString(R.styleable.ComponentSearchBar_title)?.let { bar.setTitle(it) }
			a.getString(R.styleable.ComponentSearchBar_subtitle)?.let { bar.setSubtitle(it) }

			if (a.hasValue(R.styleable.ComponentSearchBar_titleTextColor)) {
				bar.setTitleTextColor(
					a.getColor(
						R.styleable.ComponentSearchBar_titleTextColor,
						Color.BLACK
					)
				)
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_titleTextSize)) {
				bar.setTitleTextSize(
					a.getDimension(
						R.styleable.ComponentSearchBar_titleTextSize,
						0f
					) / resources.displayMetrics.scaledDensity
				)
			}
			a.getResourceId(R.styleable.ComponentSearchBar_titleTextAppearance, 0)
				.takeIf { it != 0 }?.let { bar.setTitleTextAppearance(it) }

			if (a.hasValue(R.styleable.ComponentSearchBar_subtitleTextColor)) {
				bar.setSubtitleTextColor(
					a.getColor(
						R.styleable.ComponentSearchBar_subtitleTextColor,
						Color.BLACK
					)
				)
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_subtitleTextSize)) {
				bar.setSubtitleTextSize(
					a.getDimension(
						R.styleable.ComponentSearchBar_subtitleTextSize,
						0f
					) / resources.displayMetrics.scaledDensity
				)
			}
			a.getResourceId(R.styleable.ComponentSearchBar_subtitleTextAppearance, 0)
				.takeIf { it != 0 }?.let { bar.setSubtitleTextAppearance(it) }

			if (a.hasValue(R.styleable.ComponentSearchBar_titleAlignment)) {
				bar.setTitleAlignment(
					ComponentSearchBar.HorizontalAlignment.values()[a.getInt(
						R.styleable.ComponentSearchBar_titleAlignment,
						0
					)]
				)
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_subtitleAlignment)) {
				bar.setSubtitleAlignment(
					ComponentSearchBar.HorizontalAlignment.values()[a.getInt(
						R.styleable.ComponentSearchBar_subtitleAlignment,
						0
					)]
				)
			}

			a.getDrawable(R.styleable.ComponentSearchBar_navigationIcon)
				?.let { bar.setNavigationIcon(it) }
			if (a.hasValue(R.styleable.ComponentSearchBar_navigationIconTint)) {
				bar.setNavigationIconTint(
					a.getColor(
						R.styleable.ComponentSearchBar_navigationIconTint,
						Color.BLACK
					)
				)
			}
			a.getString(R.styleable.ComponentSearchBar_navigationContentDescription)
				?.let { bar.setNavigationContentDescription(it) }

			a.getDrawable(R.styleable.ComponentSearchBar_searchNavigationIcon)
				?.let { bar.setSearchNavigationIcon(it) }
			if (a.hasValue(R.styleable.ComponentSearchBar_searchNavigationIconTint)) {
				bar.setSearchNavigationIconTint(
					a.getColor(
						R.styleable.ComponentSearchBar_searchNavigationIconTint,
						Color.BLACK
					)
				)
			}
			a.getString(R.styleable.ComponentSearchBar_searchNavigationContentDescription)
				?.let { bar.setSearchNavigationContentDescription(it) }
			a.getDrawable(R.styleable.ComponentSearchBar_searchNavigationActiveIcon)
				?.let { bar.setSearchNavigationActiveIcon(it) }

			a.getString(R.styleable.ComponentSearchBar_android_hint)?.let { bar.setQueryHint(it) }
			a.getString(R.styleable.ComponentSearchBar_android_text)?.let { bar.setQuery(it) }
			if (a.hasValue(R.styleable.ComponentSearchBar_clearIconEnable)) {
				bar.setClearIconEnabled(
					a.getBoolean(
						R.styleable.ComponentSearchBar_clearIconEnable,
						true
					)
				)
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_clearIconTint)) {
				bar.setClearIconTint(
					a.getColor(
						R.styleable.ComponentSearchBar_clearIconTint,
						Color.BLACK
					)
				)
			}

			a.getResourceId(R.styleable.ComponentSearchBar_leftMenu, 0).takeIf { it != 0 }
				?.let { bar.inflateLeftMenu(it) }
			a.getResourceId(R.styleable.ComponentSearchBar_rightMenu, 0).takeIf { it != 0 }
				?.let { bar.inflateRightMenu(it) }
			a.getResourceId(R.styleable.ComponentSearchBar_pillMenuLeft, 0).takeIf { it != 0 }
				?.let { bar.inflatePillLeftMenu(it) }
			a.getResourceId(R.styleable.ComponentSearchBar_pillMenuRight, 0).takeIf { it != 0 }
				?.let { bar.inflatePillRightMenu(it) }
			a.getDrawable(R.styleable.ComponentSearchBar_leftOverflowIcon)
				?.let { bar.setLeftOverflowIcon(it) }
			a.getDrawable(R.styleable.ComponentSearchBar_rightOverflowIcon)
				?.let { bar.setRightOverflowIcon(it) }
			a.getDrawable(R.styleable.ComponentSearchBar_pillMenuLeftOverflowIcon)
				?.let { bar.setPillLeftOverflowIcon(it) }
			a.getDrawable(R.styleable.ComponentSearchBar_pillMenuRightOverflowIcon)
				?.let { bar.setPillRightOverflowIcon(it) }

			// ACTIVE twins of the two PILL menus: these are the very slots the dock's menus use. The OUTER
			// ones (leftMenuActive / rightMenuActive) are deliberately not forwarded: they are forbidden here.
			pillLeftActiveExplicit = a.hasValue(R.styleable.ComponentSearchBar_pillMenuLeftActive)
			pillRightActiveExplicit = a.hasValue(R.styleable.ComponentSearchBar_pillMenuRightActive)
			readDockedMenuAttr(
				a,
				R.styleable.ComponentSearchBar_pillMenuLeftActive,
				DockedMenuSide.LEFT
			)
			readDockedMenuAttr(
				a,
				R.styleable.ComponentSearchBar_pillMenuRightActive,
				DockedMenuSide.RIGHT
			)
			a.getDrawable(R.styleable.ComponentSearchBar_pillMenuLeftOverflowIconActive)
				?.let { bar.setPillLeftActiveOverflowIcon(it) }
			a.getDrawable(R.styleable.ComponentSearchBar_pillMenuRightOverflowIconActive)
				?.let { bar.setPillRightActiveOverflowIcon(it) }
			if (a.hasValue(R.styleable.ComponentSearchBar_menuTransitionEnabled)) {
				bar.setMenuTransitionEnabled(
					a.getBoolean(
						R.styleable.ComponentSearchBar_menuTransitionEnabled,
						true
					)
				)
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_navigationTransitionEnabled)) {
				bar.setNavigationTransitionEnabled(
					a.getBoolean(
						R.styleable.ComponentSearchBar_navigationTransitionEnabled,
						false
					)
				)
			}

			if (a.hasValue(R.styleable.ComponentSearchBar_pillBackgroundColor)) {
				val color =
					a.getColor(R.styleable.ComponentSearchBar_pillBackgroundColor, Color.LTGRAY)
				bar.setPillBackgroundColor(color)
				pillColor = color
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_pillElevation)) {
				val elevation =
					a.getDimension(R.styleable.ComponentSearchBar_pillElevation, pillElevation)
				pillElevation = elevation
				panelElevation = elevation
			}

			if (a.hasValue(R.styleable.ComponentSearchBar_contentInsetStartWithNavigation)) {
				bar.setContentInsetStartWithNavigation(
					a.getDimensionPixelSize(
						R.styleable.ComponentSearchBar_contentInsetStartWithNavigation,
						bar.getContentInsetStart()
					)
				)
			}
			if (a.hasValue(R.styleable.ComponentSearchBar_contentInsetEnd)) {
				bar.setContentInsetEnd(
					a.getDimensionPixelSize(
						R.styleable.ComponentSearchBar_contentInsetEnd,
						bar.getContentInsetEnd()
					)
				)
			}
		} finally {
			a.recycle()
		}*/
	}

	private fun readOwnAttributes(attrs: AttributeSet, defStyleAttr: Int) {
		/*val a = context.obtainStyledAttributes(
			attrs,
			R.styleable.ComponentDockedSearchBar,
			defStyleAttr,
			0
		)
		try {
			joined = a.getBoolean(R.styleable.ComponentDockedSearchBar_dockedJoined, joined)
			forceSpaceDocked = a.getBoolean(
				R.styleable.ComponentDockedSearchBar_forceSpaceDocked,
				forceSpaceDocked
			)
			contentMaxHeightPx = a.getDimensionPixelSize(
				R.styleable.ComponentDockedSearchBar_dockedContentMaxHeight,
				contentMaxHeightPx
			)
			scrimEnabled =
				a.getBoolean(R.styleable.ComponentDockedSearchBar_dockedScrimEnabled, scrimEnabled)
			scrimColor =
				a.getColor(R.styleable.ComponentDockedSearchBar_dockedScrimColor, scrimColor)
			if (a.hasValue(R.styleable.ComponentDockedSearchBar_dockedPanelBackgroundColor)) {
				panelColor = a.getColor(
					R.styleable.ComponentDockedSearchBar_dockedPanelBackgroundColor,
					Color.LTGRAY
				)
			}
			if (a.hasValue(R.styleable.ComponentDockedSearchBar_dockedPanelCornerRadius)) {
				panelCornerRadius =
					a.getDimension(R.styleable.ComponentDockedSearchBar_dockedPanelCornerRadius, 0f)
			}
			// The dock's menus win over the bar's own `pillMenu*Active` attributes when both are given.
			readDockedMenuAttr(
				a,
				R.styleable.ComponentDockedSearchBar_dockedMenuLeft,
				DockedMenuSide.LEFT
			)
			readDockedMenuAttr(
				a,
				R.styleable.ComponentDockedSearchBar_dockedMenuRight,
				DockedMenuSide.RIGHT
			)
			a.getDrawable(R.styleable.ComponentDockedSearchBar_dockedMenuLeftOverflowIcon)
				?.let { setDockedOverflowIcon(DockedMenuSide.LEFT, it) }
			a.getDrawable(R.styleable.ComponentDockedSearchBar_dockedMenuRightOverflowIcon)
				?.let { setDockedOverflowIcon(DockedMenuSide.RIGHT, it) }
			dividerEnabled = a.getBoolean(
				R.styleable.ComponentDockedSearchBar_dockedDividerEnabled,
				dividerEnabled
			)
			if (a.hasValue(R.styleable.ComponentDockedSearchBar_dockedDividerColor)) {
				dividerColor = a.getColor(
					R.styleable.ComponentDockedSearchBar_dockedDividerColor,
					Color.LTGRAY
				)
			}
			dividerHeightPx = a.getDimensionPixelSize(
				R.styleable.ComponentDockedSearchBar_dockedDividerHeight,
				dividerHeightPx
			)
			if (a.hasValue(R.styleable.ComponentDockedSearchBar_dockedPanelElevation)) {
				panelElevation = a.getDimension(
					R.styleable.ComponentDockedSearchBar_dockedPanelElevation,
					panelElevation
				)
			}
		} finally {
			a.recycle()
		}*/
	}

	// endregion


	// region Public API: ComponentSearchBar, passed through -------------------------------------
	// This view is a WRAPPER: the bar it hosts is private and never handed out, so everything the bar offers is
	// reachable from here with the very same names and signatures (docs: see ComponentSearchBar). Not passed through:
	//  - the OUTER active menus (`leftMenu*Active` / `rightMenu*Active` families): forbidden while the dock is open;
	//    functions that take a MenuSide ignore LEFT_ACTIVE / RIGHT_ACTIVE.
	//  - hide-on-scroll (`setEnableHideOnScroll`, `hideSearchBar`, `showSearchBar`, `attachToAppBarLayout`...): they act
	//    on the bar's own parent (CoordinatorLayout / AppBarLayout), and the bar lives inside this view.
	// Overridden below because they need the dock's cooperation: setSearchActive, setOnSearchActiveChangeListener,
	// setPillBackgroundColor, setPillElevation and setPillCornerRadius.

	private fun isOuterActiveSide(side: ComponentSearchBar.MenuSide): Boolean =
		side == ComponentSearchBar.MenuSide.LEFT_ACTIVE || side == ComponentSearchBar.MenuSide.RIGHT_ACTIVE

	fun setSearchNavigationActiveIcon(icon: Drawable?) =
		searchBar.setSearchNavigationActiveIcon(icon)

	fun setSearchNavigationActiveIcon(@DrawableRes iconRes: Int) =
		searchBar.setSearchNavigationActiveIcon(iconRes)

	fun getSearchNavigationActiveIcon(): Drawable? = searchBar.getSearchNavigationActiveIcon()
	fun setNavigationIcon(icon: Drawable?) = searchBar.setNavigationIcon(icon)
	fun setNavigationIcon(@DrawableRes iconRes: Int) = searchBar.setNavigationIcon(iconRes)
	fun getNavigationIcon(): Drawable? = searchBar.getNavigationIcon()
	fun setNavigationIconTint(@ColorInt color: Int) = searchBar.setNavigationIconTint(color)
	fun setNavigationIconTintList(tint: ColorStateList?) = searchBar.setNavigationIconTintList(tint)
	fun setNavigationContentDescription(description: CharSequence?) =
		searchBar.setNavigationContentDescription(description)

	fun setNavigationContentDescription(@StringRes resId: Int) =
		searchBar.setNavigationContentDescription(resId)

	fun setNavigationOnClickListener(listener: ComponentSearchBar.OnNavigationClickListener?) =
		searchBar.setNavigationOnClickListener(listener)

	fun setNavigationOnLongClickListener(listener: ComponentSearchBar.OnNavigationLongClickListener?) =
		searchBar.setNavigationOnLongClickListener(listener)

	fun setSearchNavigationIcon(icon: Drawable?) = searchBar.setSearchNavigationIcon(icon)
	fun setSearchNavigationIcon(@DrawableRes iconRes: Int) =
		searchBar.setSearchNavigationIcon(iconRes)

	fun getSearchNavigationIcon(): Drawable? = searchBar.getSearchNavigationIcon()
	fun setSearchNavigationIconTint(@ColorInt color: Int) =
		searchBar.setSearchNavigationIconTint(color)

	fun setSearchNavigationIconTintList(tint: ColorStateList?) =
		searchBar.setSearchNavigationIconTintList(tint)

	fun setSearchNavigationContentDescription(description: CharSequence?) =
		searchBar.setSearchNavigationContentDescription(description)

	fun setSearchNavigationContentDescription(@StringRes resId: Int) =
		searchBar.setSearchNavigationContentDescription(resId)

	fun setSearchNavigationOnClickListener(listener: ComponentSearchBar.OnSearchNavigationClickListener?) =
		searchBar.setSearchNavigationOnClickListener(listener)

	fun setSearchNavigationOnLongClickListener(listener: ComponentSearchBar.OnSearchNavigationLongClickListener?) =
		searchBar.setSearchNavigationOnLongClickListener(listener)

	fun setQuery(text: CharSequence?, submit: Boolean = false) = searchBar.setQuery(text, submit)
	fun getQuery(): CharSequence = searchBar.getQuery()
	fun clearQuery() = searchBar.clearQuery()
	fun setQueryHint(hint: CharSequence?) = searchBar.setQueryHint(hint)
	fun setQueryHint(@StringRes resId: Int) = searchBar.setQueryHint(resId)
	fun getQueryHint(): CharSequence? = searchBar.getQueryHint()
	fun setQueryTextColor(@ColorInt color: Int) = searchBar.setQueryTextColor(color)
	fun setQueryTextSize(sizeSp: Float) = searchBar.setQueryTextSize(sizeSp)
	fun setQueryTypeface(typeface: Typeface?, style: Int = Typeface.NORMAL) =
		searchBar.setQueryTypeface(typeface, style)

	fun setQueryTextAppearance(@StyleRes resId: Int) = searchBar.setQueryTextAppearance(resId)
	fun setOnQueryTextChangeListener(listener: ComponentSearchBar.OnQueryTextChangeListener?) =
		searchBar.setOnQueryTextChangeListener(listener)

	fun setOnQueryTextSubmitListener(listener: ComponentSearchBar.OnQueryTextSubmitListener?) =
		searchBar.setOnQueryTextSubmitListener(listener)

	fun getQueryEditText(): AppCompatEditText = searchBar.getQueryEditText()
	fun requestSearchFocus() = searchBar.requestSearchFocus()
	fun clearSearchFocus() = searchBar.clearSearchFocus()
	fun setClearIconEnabled(enabled: Boolean) = searchBar.setClearIconEnabled(enabled)
	fun setClearIcon(icon: Drawable?) = searchBar.setClearIcon(icon)
	fun setClearIcon(@DrawableRes iconRes: Int) = searchBar.setClearIcon(iconRes)
	fun setClearIconTint(@ColorInt color: Int) = searchBar.setClearIconTint(color)
	fun setClearIconTintList(tint: ColorStateList?) = searchBar.setClearIconTintList(tint)
	fun setTitle(title: CharSequence?) = searchBar.setTitle(title)
	fun setTitle(@StringRes resId: Int) = searchBar.setTitle(resId)
	fun getTitle(): CharSequence? = searchBar.getTitle()
	fun setTitleTextColor(@ColorInt color: Int) = searchBar.setTitleTextColor(color)
	fun setTitleTextColor(colors: ColorStateList) = searchBar.setTitleTextColor(colors)
	fun setTitleTextSize(sizeSp: Float) = searchBar.setTitleTextSize(sizeSp)
	fun setTitleTypeface(typeface: Typeface?, style: Int = Typeface.NORMAL) =
		searchBar.setTitleTypeface(typeface, style)

	fun setTitleTextAppearance(@StyleRes resId: Int) = searchBar.setTitleTextAppearance(resId)
	fun setTitleAlignment(alignment: ComponentSearchBar.HorizontalAlignment) =
		searchBar.setTitleAlignment(alignment)

	fun getTitleAlignment(): ComponentSearchBar.HorizontalAlignment = searchBar.getTitleAlignment()
	fun setSubtitle(subtitle: CharSequence?) = searchBar.setSubtitle(subtitle)
	fun setSubtitle(@StringRes resId: Int) = searchBar.setSubtitle(resId)
	fun getSubtitle(): CharSequence? = searchBar.getSubtitle()
	fun setSubtitleTextColor(@ColorInt color: Int) = searchBar.setSubtitleTextColor(color)
	fun setSubtitleTextColor(colors: ColorStateList) = searchBar.setSubtitleTextColor(colors)
	fun setSubtitleTextSize(sizeSp: Float) = searchBar.setSubtitleTextSize(sizeSp)
	fun setSubtitleTypeface(typeface: Typeface?, style: Int = Typeface.NORMAL) =
		searchBar.setSubtitleTypeface(typeface, style)

	fun setSubtitleTextAppearance(@StyleRes resId: Int) = searchBar.setSubtitleTextAppearance(resId)
	fun setSubtitleAlignment(alignment: ComponentSearchBar.HorizontalAlignment) =
		searchBar.setSubtitleAlignment(alignment)

	fun getSubtitleAlignment(): ComponentSearchBar.HorizontalAlignment =
		searchBar.getSubtitleAlignment()

	fun getPillCornerRadius(): Float? = searchBar.getPillCornerRadius()
	fun setContentInsetStartWithNavigation(@Px inset: Int) =
		searchBar.setContentInsetStartWithNavigation(inset)

	fun setContentInsetEnd(@Px inset: Int) = searchBar.setContentInsetEnd(inset)
	fun getContentInsetStart(): Int = searchBar.getContentInsetStart()
	fun getContentInsetEnd(): Int = searchBar.getContentInsetEnd()
	/** @see ComponentSearchBar.createMenu */
	fun createMenu(): Menu = searchBar.createMenu()

	/** @see ComponentSearchBar.setMenu */
	fun setMenu(side: ComponentSearchBar.MenuSide, menu: Menu?) {
		if (!isOuterActiveSide(side)) searchBar.setMenu(side, menu)
	}

	/** Builds a menu in place and installs it into [side]; returns `null` for the forbidden OUTER active sides. */
	fun setMenu(side: ComponentSearchBar.MenuSide, build: Menu.() -> Unit): Menu? =
		if (isOuterActiveSide(side)) null else searchBar.setMenu(side, build)

	/** @see ComponentSearchBar.getOrCreateMenu -`null` for the forbidden OUTER active sides. */
	fun getOrCreateMenu(side: ComponentSearchBar.MenuSide): Menu? =
		if (isOuterActiveSide(side)) null else searchBar.getOrCreateMenu(side)

	fun setLeftMenu(menu: Menu?) = searchBar.setLeftMenu(menu)
	fun setRightMenu(menu: Menu?) = searchBar.setRightMenu(menu)
	fun setPillLeftMenu(menu: Menu?) = searchBar.setPillLeftMenu(menu)
	fun setPillRightMenu(menu: Menu?) = searchBar.setPillRightMenu(menu)
	fun setPillLeftActiveMenu(menu: Menu?) = searchBar.setPillLeftActiveMenu(menu)
	fun setPillRightActiveMenu(menu: Menu?) = searchBar.setPillRightActiveMenu(menu)

	fun inflateMenu(side: ComponentSearchBar.MenuSide, @MenuRes menuRes: Int) {
		if (!isOuterActiveSide(side)) searchBar.inflateMenu(side, menuRes)
	}

	fun inflateLeftMenu(@MenuRes menuRes: Int) = searchBar.inflateLeftMenu(menuRes)
	fun inflateRightMenu(@MenuRes menuRes: Int) = searchBar.inflateRightMenu(menuRes)
	fun inflatePillLeftMenu(@MenuRes menuRes: Int) = searchBar.inflatePillLeftMenu(menuRes)
	fun inflatePillRightMenu(@MenuRes menuRes: Int) = searchBar.inflatePillRightMenu(menuRes)
	fun getMenu(side: ComponentSearchBar.MenuSide): Menu? =
		if (isOuterActiveSide(side)) null else searchBar.getMenu(side)

	fun getLeftMenu(): Menu? = searchBar.getLeftActiveMenu()
	fun getRightMenu(): Menu? = searchBar.getRightActiveMenu()
	fun getPillLeftMenu(): Menu? = searchBar.getPillLeftActiveMenu()
	fun getPillRightMenu(): Menu? = searchBar.getPillRightActiveMenu()
	fun getSelectedMenuItem(side: ComponentSearchBar.MenuSide): MenuItem? =
		if (isOuterActiveSide(side)) null else searchBar.getSelectedMenuItem(side)

	fun getSelectedLeftMenuItem(): MenuItem? = searchBar.getSelectedLeftMenuItem()
	fun getSelectedRightMenuItem(): MenuItem? = searchBar.getSelectedRightMenuItem()
	fun getSelectedPillLeftMenuItem(): MenuItem? = searchBar.getSelectedPillLeftMenuItem()
	fun getSelectedPillRightMenuItem(): MenuItem? = searchBar.getSelectedPillRightMenuItem()
	fun clearMenu(side: ComponentSearchBar.MenuSide) {
		if (!isOuterActiveSide(side)) searchBar.clearMenu(side)
	}

	fun clearLeftMenu() = searchBar.clearLeftMenu()
	fun clearRightMenu() = searchBar.clearRightMenu()
	fun clearPillLeftMenu() = searchBar.clearPillLeftMenu()
	fun clearPillRightMenu() = searchBar.clearPillRightMenu()
	fun refreshMenu(side: ComponentSearchBar.MenuSide) {
		if (!isOuterActiveSide(side)) searchBar.refreshMenu(side)
	}

	fun refreshLeftMenu() = searchBar.refreshLeftMenu()
	fun refreshRightMenu() = searchBar.refreshRightMenu()
	fun refreshPillLeftMenu() = searchBar.refreshPillLeftMenu()
	fun refreshPillRightMenu() = searchBar.refreshPillRightMenu()
	fun setItemAlwaysInOverflow(
		side: ComponentSearchBar.MenuSide,
		itemId: Int,
		alwaysInOverflow: Boolean
	) {
		if (!isOuterActiveSide(side)) searchBar.setItemAlwaysInOverflow(
			side,
			itemId,
			alwaysInOverflow
		)
	}

	fun setLeftItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		searchBar.setLeftItemAlwaysInOverflow(itemId, alwaysInOverflow)

	fun setRightItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		searchBar.setRightItemAlwaysInOverflow(itemId, alwaysInOverflow)

	fun setPillLeftItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		searchBar.setPillLeftItemAlwaysInOverflow(itemId, alwaysInOverflow)

	fun setPillRightItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		searchBar.setPillRightItemAlwaysInOverflow(itemId, alwaysInOverflow)

	fun setOnItemMenuClickListener(
		side: ComponentSearchBar.MenuSide,
		listener: ComponentSearchBar.OnItemMenuClickListener?
	) {
		if (!isOuterActiveSide(side)) searchBar.setOnItemMenuClickListener(side, listener)
	}

	fun setOnItemMenuLongClickListener(
		side: ComponentSearchBar.MenuSide,
		listener: ComponentSearchBar.OnItemMenuLongClickListener?
	) {
		if (!isOuterActiveSide(side)) searchBar.setOnItemMenuLongClickListener(side, listener)
	}

	fun setOnItemMenuChangedListener(
		side: ComponentSearchBar.MenuSide,
		listener: ComponentSearchBar.OnItemMenuChangedListener?
	) {
		if (!isOuterActiveSide(side)) searchBar.setOnItemMenuChangedListener(side, listener)
	}

	fun setOnItemMenuLongChangedListener(
		side: ComponentSearchBar.MenuSide,
		listener: ComponentSearchBar.OnItemMenuLongChangedListener?
	) {
		if (!isOuterActiveSide(side)) searchBar.setOnItemMenuLongChangedListener(side, listener)
	}

	fun setOnLeftItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		searchBar.setOnLeftItemMenuClickListener(listener)

	fun setOnLeftItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		searchBar.setOnLeftItemMenuLongClickListener(listener)

	fun setOnLeftItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		searchBar.setOnLeftItemMenuChangedListener(listener)

	fun setOnLeftItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		searchBar.setOnLeftItemMenuLongChangedListener(listener)

	fun setOnRightItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		searchBar.setOnRightItemMenuClickListener(listener)

	fun setOnRightItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		searchBar.setOnRightItemMenuLongClickListener(listener)

	fun setOnRightItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		searchBar.setOnRightItemMenuChangedListener(listener)

	fun setOnRightItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		searchBar.setOnRightItemMenuLongChangedListener(listener)

	fun setOnPillLeftItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		searchBar.setOnPillLeftItemMenuClickListener(listener)

	fun setOnPillLeftItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		searchBar.setOnPillLeftItemMenuLongClickListener(listener)

	fun setOnPillLeftItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		searchBar.setOnPillLeftItemMenuChangedListener(listener)

	fun setOnPillLeftItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		searchBar.setOnPillLeftItemMenuLongChangedListener(listener)

	fun setOnPillRightItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		searchBar.setOnPillRightItemMenuClickListener(listener)

	fun setOnPillRightItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		searchBar.setOnPillRightItemMenuLongClickListener(listener)

	fun setOnPillRightItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		searchBar.setOnPillRightItemMenuChangedListener(listener)

	fun setOnPillRightItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		searchBar.setOnPillRightItemMenuLongChangedListener(listener)

	fun setOverflowIcon(side: ComponentSearchBar.MenuSide, icon: Drawable?) {
		if (!isOuterActiveSide(side)) searchBar.setOverflowIcon(side, icon)
	}

	fun setOverflowIcon(side: ComponentSearchBar.MenuSide, @DrawableRes iconRes: Int) {
		if (!isOuterActiveSide(side)) searchBar.setOverflowIcon(side, iconRes)
	}

	fun setLeftOverflowIcon(icon: Drawable?) = searchBar.setLeftOverflowIcon(icon)
	fun setLeftOverflowIcon(@DrawableRes iconRes: Int) = searchBar.setLeftOverflowIcon(iconRes)
	fun setRightOverflowIcon(icon: Drawable?) = searchBar.setRightOverflowIcon(icon)
	fun setRightOverflowIcon(@DrawableRes iconRes: Int) = searchBar.setRightOverflowIcon(iconRes)
	fun setPillLeftOverflowIcon(icon: Drawable?) = searchBar.setPillLeftOverflowIcon(icon)
	fun setPillLeftOverflowIcon(@DrawableRes iconRes: Int) =
		searchBar.setPillLeftOverflowIcon(iconRes)

	fun setPillRightOverflowIcon(icon: Drawable?) = searchBar.setPillRightOverflowIcon(icon)
	fun setPillRightOverflowIcon(@DrawableRes iconRes: Int) =
		searchBar.setPillRightOverflowIcon(iconRes)

	fun inflatePillLeftActiveMenu(@MenuRes menuRes: Int) =
		searchBar.inflatePillLeftActiveMenu(menuRes)

	fun getPillLeftActiveMenu(): Menu? = searchBar.getPillLeftActiveMenu()
	fun getSelectedPillLeftActiveMenuItem(): MenuItem? =
		searchBar.getSelectedPillLeftActiveMenuItem()

	fun clearPillLeftActiveMenu() = searchBar.clearPillLeftActiveMenu()
	fun refreshPillLeftActiveMenu() = searchBar.refreshPillLeftActiveMenu()
	fun setPillLeftActiveItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		searchBar.setPillLeftActiveItemAlwaysInOverflow(itemId, alwaysInOverflow)

	fun setOnPillLeftActiveItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		searchBar.setOnPillLeftActiveItemMenuClickListener(listener)

	fun setOnPillLeftActiveItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		searchBar.setOnPillLeftActiveItemMenuLongClickListener(listener)

	fun setOnPillLeftActiveItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		searchBar.setOnPillLeftActiveItemMenuChangedListener(listener)

	fun setOnPillLeftActiveItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		searchBar.setOnPillLeftActiveItemMenuLongChangedListener(listener)

	fun setPillLeftActiveOverflowIcon(icon: Drawable?) =
		searchBar.setPillLeftActiveOverflowIcon(icon)

	fun setPillLeftActiveOverflowIcon(@DrawableRes iconRes: Int) =
		searchBar.setPillLeftActiveOverflowIcon(iconRes)

	fun inflatePillRightActiveMenu(@MenuRes menuRes: Int) =
		searchBar.inflatePillRightActiveMenu(menuRes)

	fun getPillRightActiveMenu(): Menu? = searchBar.getPillRightActiveMenu()
	fun getSelectedPillRightActiveMenuItem(): MenuItem? =
		searchBar.getSelectedPillRightActiveMenuItem()

	fun clearPillRightActiveMenu() = searchBar.clearPillRightActiveMenu()
	fun refreshPillRightActiveMenu() = searchBar.refreshPillRightActiveMenu()
	fun setPillRightActiveItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		searchBar.setPillRightActiveItemAlwaysInOverflow(itemId, alwaysInOverflow)

	fun setOnPillRightActiveItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		searchBar.setOnPillRightActiveItemMenuClickListener(listener)

	fun setOnPillRightActiveItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		searchBar.setOnPillRightActiveItemMenuLongClickListener(listener)

	fun setOnPillRightActiveItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		searchBar.setOnPillRightActiveItemMenuChangedListener(listener)

	fun setOnPillRightActiveItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		searchBar.setOnPillRightActiveItemMenuLongChangedListener(listener)

	fun setPillRightActiveOverflowIcon(icon: Drawable?) =
		searchBar.setPillRightActiveOverflowIcon(icon)

	fun setPillRightActiveOverflowIcon(@DrawableRes iconRes: Int) =
		searchBar.setPillRightActiveOverflowIcon(iconRes)

	fun setOnItemMenuClickedListener(listener: ComponentSearchBar.OnItemMenuClickedListener?) =
		searchBar.setOnItemMenuClickedListener(listener)

	fun setOnItemMenuClickedListener(
		side: ComponentSearchBar.MenuSide,
		listener: ComponentSearchBar.OnItemMenuClickedListener?
	) {
		if (!isOuterActiveSide(side)) searchBar.setOnItemMenuClickedListener(side, listener)
	}

	fun setOnLeftItemMenuClickedListener(listener: ComponentSearchBar.OnItemMenuClickedListener?) =
		searchBar.setOnLeftItemMenuClickedListener(listener)

	fun setOnRightItemMenuClickedListener(listener: ComponentSearchBar.OnItemMenuClickedListener?) =
		searchBar.setOnRightItemMenuClickedListener(listener)

	fun setOnPillLeftItemMenuClickedListener(listener: ComponentSearchBar.OnItemMenuClickedListener?) =
		searchBar.setOnPillLeftItemMenuClickedListener(listener)

	fun setOnPillRightItemMenuClickedListener(listener: ComponentSearchBar.OnItemMenuClickedListener?) =
		searchBar.setOnPillRightItemMenuClickedListener(listener)

	fun setOnItemMenuSelectionChangedListener(listener: ComponentSearchBar.OnItemMenuSelectionChangedListener?) =
		searchBar.setOnItemMenuSelectionChangedListener(listener)

	fun setOnItemMenuSelectionChangedListener(
		side: ComponentSearchBar.MenuSide,
		listener: ComponentSearchBar.OnItemMenuSelectionChangedListener?
	) {
		if (!isOuterActiveSide(side)) searchBar.setOnItemMenuSelectionChangedListener(
			side,
			listener
		)
	}

	fun setOnLeftItemMenuSelectionChangedListener(listener: ComponentSearchBar.OnItemMenuSelectionChangedListener?) =
		searchBar.setOnLeftItemMenuSelectionChangedListener(listener)

	fun setOnRightItemMenuSelectionChangedListener(listener: ComponentSearchBar.OnItemMenuSelectionChangedListener?) =
		searchBar.setOnRightItemMenuSelectionChangedListener(listener)

	fun setOnPillLeftItemMenuSelectionChangedListener(listener: ComponentSearchBar.OnItemMenuSelectionChangedListener?) =
		searchBar.setOnPillLeftItemMenuSelectionChangedListener(listener)

	fun setOnPillRightItemMenuSelectionChangedListener(listener: ComponentSearchBar.OnItemMenuSelectionChangedListener?) =
		searchBar.setOnPillRightItemMenuSelectionChangedListener(listener)

	fun setActiveMenuMode(
		side: ComponentSearchBar.MenuSide,
		mode: ComponentSearchBar.ActiveMenuMode
	) {
		if (!isOuterActiveSide(side)) searchBar.setActiveMenuMode(side, mode)
	}

	fun getActiveMenuMode(side: ComponentSearchBar.MenuSide): ComponentSearchBar.ActiveMenuMode =
		if (isOuterActiveSide(side)) ComponentSearchBar.ActiveMenuMode.NONE else searchBar.getActiveMenuMode(
			side
		)

	fun setPillLeftActiveMenuMode(mode: ComponentSearchBar.ActiveMenuMode) =
		searchBar.setPillLeftActiveMenuMode(mode)

	fun setPillRightActiveMenuMode(mode: ComponentSearchBar.ActiveMenuMode) =
		searchBar.setPillRightActiveMenuMode(mode)

	fun getPillLeftActiveMenuMode(): ComponentSearchBar.ActiveMenuMode =
		searchBar.getPillLeftActiveMenuMode()

	fun getPillRightActiveMenuMode(): ComponentSearchBar.ActiveMenuMode =
		searchBar.getPillRightActiveMenuMode()

	fun setMenuTransitionEnabled(enabled: Boolean) = searchBar.setMenuTransitionEnabled(enabled)
	fun isMenuTransitionEnabled(): Boolean = searchBar.isMenuTransitionEnabled()
	fun setNavigationTransitionEnabled(enabled: Boolean) =
		searchBar.setNavigationTransitionEnabled(enabled)

	fun isNavigationTransitionEnabled(): Boolean = searchBar.isNavigationTransitionEnabled()
	fun setMenuIconTint(@ColorInt color: Int?) = searchBar.setMenuIconTint(color)
	fun setHandleWindowInsets(enabled: Boolean) = searchBar.setHandleWindowInsets(enabled)

	/**
	 * Opens/closes the dock, and with it the bar. Going through here is the smoothest path: in overlay mode the
	 * bar is lifted into the overlay BEFORE it changes state, so its own menu transition plays entirely there
	 * and nothing is ever detached half-way through an animation.
	 */
	fun setSearchActive(active: Boolean) {
		enforceOuterMenusForbidden()
		if (active && !forceSpaceDocked && overlay == null && !searchBar.isSearchActive()) {
			liftBarIntoOverlay(barAlreadyActive = false)
		}
		searchBar.setSearchActive(active)
	}

	fun isSearchActive(): Boolean = searchBar.isSearchActive()

	/** The dock controls the bar: same as `setSearchActive(true)` / `(false)` / the opposite of the current state. */
	fun open() = setSearchActive(true)
	fun close() = setSearchActive(false)
	fun toggle() = setSearchActive(!searchBar.isSearchActive())
	fun isOpen(): Boolean = searchBar.isSearchActive()

	/** This view owns the bar's own listener, so this is where you listen to the dock opening/closing. */
	fun setOnSearchActiveChangeListener(listener: ComponentSearchBar.OnSearchActiveChangeListener?) {
		searchActiveListener = listener
	}

	/** Also recolors the docked surface, unless [setPanelBackgroundColor] was given an explicit color (unjoined only). */
	fun setPillBackgroundColor(@ColorInt color: Int?) {
		pillColor = color
		searchBar.setPillBackgroundColor(color)
		applyAppearance()
	}

	/** Also applies the same elevation to the docked panel. */
	fun setPillElevation(@Px elevation: Float) {
		pillElevation = elevation
		panelElevation = elevation
		applyAppearance()
	}

	/** Also rounds the docked surface with the same radius. */
	fun setPillCornerRadius(@Px radiusPx: Float?) {
		searchBar.setPillCornerRadius(radiusPx)
		applyAppearance()
	}

	// endregion


	// region Public API: style, panel and mode ---------------------------------------------------

	fun isJoined(): Boolean = joined

	/**
	 * `true`: the panel is glued to the pill and both form one rounded surface (style `...Joined`).
	 * `false`: the panel is a separate surface with a small gap (style `...Unjoined`). Safe while active.
	 */
	fun setJoined(joined: Boolean) {
		if (this.joined == joined) return
		this.joined = joined
		applyAppearance()
		syncPanelBounds()
		updateJoinedSurface()
	}

	fun isDividerEnabled(): Boolean = dividerEnabled

	/** Joined style only: shows/hides the divider between the pill and the panel (on by default). */
	fun setDividerEnabled(enabled: Boolean) {
		dividerEnabled = enabled; applyAppearance()
	}

	/** `null` uses the theme's `colorOutlineVariant`. */
	fun setDividerColor(@ColorInt color: Int?) {
		dividerColor = color; applyAppearance()
	}

	fun getDividerHeight(): Int = dividerHeightPx
	fun setDividerHeight(@Px height: Int) {
		dividerHeightPx = height; applyAppearance()
	}

	fun isForceSpaceDocked(): Boolean = forceSpaceDocked

	/**
	 * `true`: the panel takes layout space and pushes the siblings below. `false`: bar + panel are
	 * shown in an overlay over a scrim -see the class KDoc. Safe to call while the search is active.
	 */
	fun setForceSpaceDocked(force: Boolean) {
		if (forceSpaceDocked == force) return
		forceSpaceDocked = force
		if (force) {
			closeOverlayNow()
			updatePanelVisibility(animate = false)
		} else if (searchBar.isSearchActive()) {
			panel.visibility = GONE
			openOverlay()
		}
	}

	/** The panel itself: add results/suggestions here programmatically (XML children already land here). */
	fun getContentContainer(): ViewGroup = panel

	fun getContentMaxHeight(): Int = contentMaxHeightPx

	/** Max height of the panel in pixels (240dp by default); `0` removes the cap. */
	fun setContentMaxHeight(@Px maxHeight: Int) {
		contentMaxHeightPx = maxHeight
		applyPanelMaxHeight()
	}

	fun isScrimEnabled(): Boolean = scrimEnabled

	/** Overlay mode only: `false` keeps the overlay (and its tap-outside-to-close) but with no dimming. */
	fun setScrimEnabled(enabled: Boolean) {
		scrimEnabled = enabled
	}

	@ColorInt
	fun getScrimColor(): Int = scrimColor
	fun setScrimColor(@ColorInt color: Int) {
		scrimColor = color
	}

	/** Unjoined only. `null` follows the pill color (or the theme default, `colorSurfaceContainerHigh`). */
	fun setPanelBackgroundColor(@ColorInt color: Int?) {
		panelColor = color; applyAppearance()
	}

	/** Unjoined only. `null` follows the pill's corner radius. */
	fun setPanelCornerRadius(@Px radius: Float?) {
		panelCornerRadius = radius; applyAppearance()
	}

	fun getPanelCornerRadius(): Float? = panelCornerRadius

	/** Unjoined only (the joined surface uses the pill elevation). */
	fun setPanelElevation(@Px elevation: Float) {
		panelElevation = elevation; applyAppearance()
	}

	// endregion


	// region Children declared in XML go to the panel -------------------------------------------

	override fun addView(child: View?, index: Int, params: ViewGroup.LayoutParams?) {
		if (!initialized || internalChange) {
			super.addView(child, index, params)
			return
		}
		val lp = when (params) {
			null -> FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT
			)

			is FrameLayout.LayoutParams -> params
			is ViewGroup.MarginLayoutParams -> FrameLayout.LayoutParams(params)
			else -> FrameLayout.LayoutParams(params)
		}
		panel.addView(child, index, lp)
	}

	// endregion


	// region Active state / panel reveal ---------------------------------------------------------

	private fun onSearchActiveChanged(active: Boolean) {
		if (forceSpaceDocked) {
			updatePanelVisibility(animate = true)
		} else if (active) {
			// Opened through the bar itself (its icon): lift it right now, in this same frame, before it paints.
			if (overlay == null) openOverlay(replayMenus = true) else updatePanelVisibility(animate = true)
		} else {
			closeOverlay()
		}
		searchActiveListener?.onSearchActiveChange(active)
	}

	private fun shouldShowPanel(): Boolean {
		if (!searchBar.isSearchActive() || panel.childCount == 0) return false
		val o = overlay
		return if (forceSpaceDocked) o == null else o != null && o.ready && !o.closing
	}

	/** Opens/closes the panel with the reveal animation (or instantly when [animate] is false). */
	private fun updatePanelVisibility(animate: Boolean) {
		val show = shouldShowPanel()
		if (show) {
			if (panel.visibility != VISIBLE) {
				revealAnimator?.cancel()
				panel.reveal = if (animate && isLaidOut) 0f else 1f
				panel.visibility = VISIBLE
				applyPanelMaxHeight()
				syncPanelBounds()
			}
			if (animate && panel.reveal < 1f) animateReveal(panel.reveal, 1f, null)
			else if (!animate) {
				revealAnimator?.cancel(); panel.reveal = 1f
			}
		} else if (panel.visibility == VISIBLE) {
			revealAnimator?.cancel()
			if (animate && isLaidOut && overlay == null) {
				animateReveal(panel.reveal, 0f) { panel.visibility = GONE; panel.reveal = 1f }
			} else {
				panel.visibility = GONE
				panel.reveal = 1f
			}
		}
	}

	private fun animateReveal(from: Float, to: Float, onEnd: (() -> Unit)?) {
		revealAnimator?.cancel()
		val animator = ValueAnimator.ofFloat(from, to).apply {
			duration = ANIM_DURATION
			interpolator = FastOutSlowInInterpolator()
			addUpdateListener { panel.reveal = it.animatedValue as Float }
			addListener(object : AnimatorListenerAdapter() {
				override fun onAnimationEnd(animation: Animator) {
					if (revealAnimator === animation) revealAnimator = null
					onEnd?.invoke()
				}
			})
		}
		revealAnimator = animator
		animator.start()
	}

	private fun applyPanelMaxHeight() {
		val cap = if (contentMaxHeightPx > 0) contentMaxHeightPx else Int.MAX_VALUE
		val o = overlay
		val resolved = if (o == null) cap else {
			val available = o.root.height - o.panelTop - o.bottomInset - dpToPx(8)
			if (available > 0) min(cap, available) else cap
		}
		panel.maxHeightPx = if (resolved == Int.MAX_VALUE) 0 else resolved
		panel.requestLayout()
	}

	/** The pill: the bar's `LinearLayout` child that holds the query field. Found by structure, so it works before any layout pass. */
	private fun findPill(): LinearLayout? {
		for (i in 0 until searchBar.childCount) {
			val child = searchBar.getChildAt(i)
			if (child is LinearLayout && containsEditText(child)) return child
		}
		return null
	}

	private fun containsEditText(group: ViewGroup): Boolean {
		for (i in 0 until group.childCount) {
			val child = group.getChildAt(i)
			if (child is EditText) return true
			if (child is ViewGroup && containsEditText(child)) return true
		}
		return false
	}

	/** Pill bounds relative to the bar: `[left, right, bottom, top]`, or `null` until the pill has been laid out. */
	private fun pillBounds(): IntArray? {
		val pill = findPill()?.takeIf { it.visibility != GONE && it.width > 0 } ?: return null
		return intArrayOf(pill.left, pill.right, pill.bottom, pill.top)
	}

	/** Aligns the panel with the pill's edges, right under it (no gap when joined). */
	private fun syncPanelBounds() {
		val pill = pillBounds() ?: return
		val lp = panel.layoutParams as? LinearLayout.LayoutParams ?: return
		val left = pill[0]
		val right = max(0, searchBar.width - pill[1])
		val gap = if (joined) 0 else dpToPx(PANEL_GAP_DP)
		val top = gap - max(0, searchBar.height - pill[2])
		if (lp.leftMargin != left || lp.rightMargin != right || lp.topMargin != top) {
			lp.leftMargin = left
			lp.rightMargin = right
			lp.topMargin = top
			panel.layoutParams = lp
		}
	}

	// endregion


	// region Overlay mode ------------------------------------------------------------------------
	// The bar and the panel are lifted into a full-window overlay (scrim + stack) added to the window's root view.
	// Same window on purpose: no window fade-in/out, no keyboard hand-over between windows. The only thing that
	// can interrupt the bar is being detached (it cancels its own menu transition), so the hop is always done
	// either BEFORE the bar changes state or AFTER its transition has finished.

	/** @param replayMenus `true` only when the bar has JUST been toggled (its menu transition was cut by the hop). */
	private fun openOverlay(replayMenus: Boolean = false) {
		if (overlay != null || forceSpaceDocked || !searchBar.isSearchActive() || !isAttachedToWindow) return
		runWhenLaidOut {
			if (overlay == null && !forceSpaceDocked && searchBar.isSearchActive()) {
				liftBarIntoOverlay(barAlreadyActive = true, replayMenus = replayMenus)
			}
		}
	}

	/**
	 * Moves bar + panel into the overlay in ONE synchronous step, so the very next frame already shows the bar at
	 * the same on-screen spot (a placeholder keeps the host layout still).
	 * @param barAlreadyActive `true` when the bar is already active (it only needs its focus back).
	 * @param replayMenus `true` when the bar was activated on its own just now: its menu transition had started and
	 *   the hop detaches it, which makes it jump to its final state -so the menus are faded in again here.
	 */
	private fun liftBarIntoOverlay(
		barAlreadyActive: Boolean,
		replayMenus: Boolean = barAlreadyActive
	) {
		if (overlay != null || forceSpaceDocked || !isAttachedToWindow || !searchBar.isLaidOut || searchBar.width == 0) return
		val host = rootView as? ViewGroup ?: return

		val barLoc = IntArray(2).also { searchBar.getLocationOnScreen(it) }
		val hostLoc = IntArray(2).also { host.getLocationOnScreen(it) }
		val barWidth = searchBar.width
		val barHeight = searchBar.height
		val barLeft = barLoc[0] - hostLoc[0]
		val barTop = barLoc[1] - hostLoc[1]
		val pillBottom = pillBounds()?.get(2) ?: barHeight

		val scrim = View(context).apply {
			setBackgroundColor(if (scrimEnabled) scrimColor else Color.TRANSPARENT)
			alpha = 0f
			setOnClickListener { searchBar.setSearchActive(false) }
		}
		val stack = LinearLayout(context).apply {
			orientation = VERTICAL
			clipChildren = false
			clipToPadding = false
		}
		val root = FrameLayout(context).apply {
			clipChildren = false
			clipToPadding = false
			ViewCompat.setElevation(
				this,
				dpToPx(24).toFloat()
			) // above any elevated content of the screen
		}
		root.addView(
			scrim,
			FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT
			)
		)
		root.addView(
			stack,
			FrameLayout.LayoutParams(barWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
				leftMargin = barLeft
				topMargin = barTop
			})

		val o = Overlay(host, root, scrim, stack)
		o.panelTop = barTop + pillBottom + if (joined) 0 else dpToPx(PANEL_GAP_DP)
		overlay = o

		// The hop: host keeps a placeholder, the overlay gets the bar and the panel.
		super.removeView(searchBar)
		super.removeView(panel)
		placeholder.layoutParams =
			LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barHeight)
		placeholder.visibility = VISIBLE
		stack.addView(
			searchBar,
			LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT
			)
		)
		stack.addView(panel, panelParams)
		host.addView(
			root,
			FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT
			)
		)
		o.ready = true

		registerOverlayBackHandling(o)
		watchOverlayInsets(o)

		applyAppearance()
		if (barAlreadyActive) searchBar.requestSearchFocus() // same frame: the keyboard stays up
		if (replayMenus) fadeInBarMenus()
		updatePanelVisibility(animate = true)
		scrim.animate().alpha(1f).setDuration(ANIM_DURATION)
			.setInterpolator(FastOutSlowInInterpolator()).start()
	}

	/** Back closes the dock (with its closing animation) while the overlay is up. */
	private fun registerOverlayBackHandling(o: Overlay) {
		val activity = findActivity() as? ComponentActivity ?: return
		val callback = object : OnBackPressedCallback(true) {
			override fun handleOnBackPressed() {
				searchBar.setSearchActive(false)
			}
		}
		activity.onBackPressedDispatcher.addCallback(activity, callback)
		o.backCallback = callback
	}

	private fun findActivity(): Activity? {
		var c: Context = context
		while (c is ContextWrapper) {
			if (c is Activity) return c
			c = c.baseContext
		}
		return null
	}

	/** Keeps the panel's max height in step with the keyboard and the system bars. */
	private fun watchOverlayInsets(o: Overlay) {
		val listener = ViewTreeObserver.OnGlobalLayoutListener {
			val insets = ViewCompat.getRootWindowInsets(o.root)
			val bottom = if (insets == null) 0 else max(
				insets.getInsets(WindowInsetsCompat.Type.ime()).bottom,
				insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
			)
			if (bottom != o.bottomInset || o.root.height != o.rootHeight) {
				o.bottomInset = bottom
				o.rootHeight = o.root.height
				applyPanelMaxHeight()
			}
		}
		o.layoutListener = listener
		o.root.viewTreeObserver.addOnGlobalLayoutListener(listener)
	}

	/** The menu slots of the bar: its outer menus and the pill's inner ones (everything but the pill and the query cell). */
	private fun barMenuSlotViews(): List<View> {
		val pill = findPill() ?: return emptyList()
		val slots = mutableListOf<View>()
		for (i in 0 until searchBar.childCount) {
			val child = searchBar.getChildAt(i)
			if (child is LinearLayout && child !== pill) slots += child
		}
		for (i in 0 until pill.childCount) {
			val child = pill.getChildAt(i)
			if (child is LinearLayout && !containsEditText(child)) slots += child
		}
		return slots
	}

	/** True while the bar's own menu transition (fade out / resize / fade in) is running: some slot is not fully opaque. */
	private fun isBarMenuTransitionRunning(): Boolean =
		searchBar.isMenuTransitionEnabled() && barMenuSlotViews().any { it.alpha < 1f }

	/** Replays a short fade-in of the menus after the hop made the bar jump to its final menu state. */
	private fun fadeInBarMenus() {
		val slots = barMenuSlotViews()
		if (slots.isEmpty() || !searchBar.isMenuTransitionEnabled()) return
		slots.forEach { it.alpha = 0f }
		ValueAnimator.ofFloat(0f, 1f).apply {
			duration = ANIM_DURATION
			interpolator = FastOutSlowInInterpolator()
			addUpdateListener { a -> slots.forEach { it.alpha = a.animatedValue as Float } }
			addListener(object : AnimatorListenerAdapter() {
				override fun onAnimationEnd(animation: Animator) {
					slots.forEach { it.alpha = 1f }
				}
			})
			start()
		}
	}

	/**
	 * Reverse animation: the panel closes and the scrim fades. The bar was deactivated INSIDE the overlay, so its menu
	 * transition plays there; only when it is over (and ours too) does everything go back home -detaching it any
	 * earlier would cut its transition short and make the menus jump.
	 */
	private fun closeOverlay() {
		val o = overlay ?: return
		if (o.closing) return
		o.closing = true
		o.backCallback?.remove()
		o.backCallback = null
		o.scrim.isClickable = false

		revealAnimator?.cancel()
		if (panel.visibility == VISIBLE) {
			animateReveal(panel.reveal, 0f) { panel.visibility = GONE }
		}
		o.scrim.animate().cancel()
		o.scrim.animate()
			.alpha(0f)
			.setDuration(ANIM_DURATION)
			.setInterpolator(FastOutSlowInInterpolator())
			.withEndAction { whenBarIdle(o, System.currentTimeMillis()) }
			.start()
	}

	/** Waits (frame by frame, up to a safety limit) for the bar's menu transition to end, then finishes the closing. */
	private fun whenBarIdle(o: Overlay, startedAt: Long) {
		if (overlay !== o) return
		val timedOut = System.currentTimeMillis() - startedAt > BAR_IDLE_TIMEOUT_MS
		if (isBarMenuTransitionRunning() && !timedOut) {
			o.root.postOnAnimation { whenBarIdle(o, startedAt) }
			return
		}
		overlay = null
		teardownOverlay(o)
		panel.visibility = GONE
		panel.reveal = 1f
		restoreChildren()
		(o.root.parent as? ViewGroup)?.removeView(o.root)
	}

	/** No animation: used when switching to space mode or when the view leaves the window. */
	private fun closeOverlayNow() {
		val o = overlay ?: return
		overlay = null
		teardownOverlay(o)
		restoreChildren()
		(o.root.parent as? ViewGroup)?.removeView(o.root)
	}

	private fun teardownOverlay(o: Overlay) {
		o.backCallback?.remove()
		o.backCallback = null
		o.layoutListener?.let {
			if (o.root.viewTreeObserver.isAlive) o.root.viewTreeObserver.removeOnGlobalLayoutListener(
				it
			)
		}
		o.layoutListener = null
		o.scrim.animate().cancel()
		revealAnimator?.cancel()
		revealAnimator = null
	}

	/** Puts the bar and the panel back in their original slots; the placeholder goes away. */
	private fun restoreChildren() {
		(searchBar.parent as? ViewGroup)?.takeIf { it !== this }?.removeView(searchBar)
		(panel.parent as? ViewGroup)?.takeIf { it !== this }?.removeView(panel)
		internalChange = true
		if (searchBar.parent == null) super.addView(searchBar, 0, barParams)
		if (panel.parent == null) super.addView(panel, 1, panelParams)
		internalChange = false
		placeholder.visibility = GONE
		placeholder.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0)
		applyAppearance()
		syncPanelBounds()
		updatePanelVisibility(animate = false)
	}

	private fun runWhenLaidOut(block: () -> Unit) {
		if (isLaidOut && searchBar.width > 0) {
			block()
			return
		}
		addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
			override fun onLayoutChange(
				v: View?,
				l: Int,
				t: Int,
				r: Int,
				b: Int,
				oldL: Int,
				oldT: Int,
				oldR: Int,
				oldB: Int
			) {
				if (searchBar.width > 0) {
					removeOnLayoutChangeListener(this)
					block()
				}
			}
		})
	}

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		enforceOuterMenusForbidden()
		if (overlayRestorePending) {
			overlayRestorePending = false
			restoreChildren()
		}
		if (forceSpaceDocked) updatePanelVisibility(animate = false) else if (searchBar.isSearchActive()) openOverlay()
	}

	override fun onDetachedFromWindow() {
		val o = overlay
		if (o != null) {
			// The overlay must not outlive this view. The children are brought back on the next attach
			// (adding views while detaching would leave them half-attached).
			overlay = null
			overlayRestorePending = true
			teardownOverlay(o)
			(o.root.parent as? ViewGroup)?.removeView(o.root)
			searchBar.setSearchActive(false)
		}
		super.onDetachedFromWindow()
	}

	// endregion


	// region Appearance --------------------------------------------------------------------------

	private fun themeSurfaceColor(): Int = MaterialColors.getColor(
		context,
		MR.attr.colorSurfaceContainerHigh,
		MaterialColors.getColor(context, MR.attr.colorSurfaceVariant, Color.LTGRAY)
	)

	private fun surfaceRadius(): Float = searchBar.getPillCornerRadius() ?: (dpToPx(56) / 2f)

	/** Applies joined/unjoined: panel look, pill shadow and which view carries the shared surface. */
	private fun applyAppearance() {
		if (!initialized) return
		val radius = surfaceRadius()
		val fill = pillColor ?: themeSurfaceColor()
		surface.radius = radius
		surface.setFillColor(fill)

		if (joined) {
			panel.background = null
			ViewCompat.setElevation(panel, 0f)
			panel.outlineProvider = joinedPanelOutline
			searchBar.setPillElevation(0f) // the shared surface casts the shadow instead
		} else {
			panel.background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = panelCornerRadius ?: radius
				setColor(panelColor ?: fill)
			}
			panel.outlineProvider = ViewOutlineProvider.BACKGROUND
			ViewCompat.setElevation(panel, panelElevation)
			searchBar.setPillElevation(pillElevation)
		}
		panel.clipToOutline = true
		panel.invalidateOutline()

		panel.dividerVisible = joined && dividerEnabled
		panel.dividerHeightPx = dividerHeightPx
		panel.setDividerColor(
			dividerColor ?: MaterialColors.getColor(
				context,
				MR.attr.colorOutlineVariant,
				Color.LTGRAY
			)
		)

		val active = overlay?.stack
		styleHost(this, joined && active == null)
		active?.let { styleHost(it, joined) }
		updateJoinedSurface()
	}

	/** In the joined style the host (this view, or the overlay's stack) draws the shared surface and casts its shadow. */
	private fun styleHost(host: ViewGroup, withSurface: Boolean) {
		host.clipChildren = false
		host.clipToPadding = false
		if (withSurface) {
			host.background = surface
			host.outlineProvider = surfaceOutline
			host.clipToOutline = false
			ViewCompat.setElevation(host, pillElevation)
		} else {
			if (host.background === surface) host.background = null
			host.outlineProvider = ViewOutlineProvider.BACKGROUND
			ViewCompat.setElevation(host, 0f)
		}
	}

	/** Recomputes the shared surface: from the pill's top to the pill's bottom, or to the panel's bottom while it is open. */
	private fun updateJoinedSurface() {
		if (!joined || !initialized) return
		val host: ViewGroup = overlay?.stack ?: this
		val pill = pillBounds()
		if (pill == null || searchBar.parent !== host) {
			surface.rect.setEmpty()
		} else {
			val left = searchBar.left + pill[0]
			val right = searchBar.left + pill[1]
			val top = searchBar.top + pill[3]
			var bottom = searchBar.top + pill[2]
			if (panel.visibility == VISIBLE && panel.parent === host) bottom =
				max(bottom, panel.bottom)
			surface.rect.set(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
		}
		surface.invalidateSelf()
		host.invalidateOutline()
		host.invalidate()
	}

	private fun dpToPx(dp: Int): Int =
		TypedValue.applyDimension(
			TypedValue.COMPLEX_UNIT_DIP,
			dp.toFloat(),
			resources.displayMetrics
		).toInt()

	// endregion


	// region Public API: the dock's menus (inside the pill) -----------------------------------
	// The dock's menus ARE the bar's `pillMenuLeftActive` / `pillMenuRightActive` menus: nothing is
	// re-implemented, so items, overflow, selection, listeners and the fade/resize/fade transition are the
	// bar's own. While the dock is open the bar swaps its pill menus for these; when it closes, the regular
	// pill menus come back untouched (same views, same listeners, same selection).
	//
	// Each slot has a mode -see [ComponentSearchBar.ActiveMenuMode]-:
	//   RECYCLE (this view's default): keep the regular pill menu while the dock is open.
	//   CUSTOM: show the dock's own menu (chosen automatically as soon as one is inflated).
	//   NONE: the slot goes empty while the dock is open.
	//
	// The OUTER menus (outside the pill) are forbidden while the dock is open: this view keeps
	// `leftMenuActive` / `rightMenuActive` at NONE, so only the menus INSIDE the pill remain.

	private fun barSide(side: DockedMenuSide): ComponentSearchBar.MenuSide = when (side) {
		DockedMenuSide.LEFT -> ComponentSearchBar.MenuSide.PILL_LEFT_ACTIVE
		DockedMenuSide.RIGHT -> ComponentSearchBar.MenuSide.PILL_RIGHT_ACTIVE
	}

	/** Inflates [menuRes] as the dock's menu of [side] (mode becomes CUSTOM), replacing the previous one. */
	fun inflateDockedMenu(side: DockedMenuSide, @MenuRes menuRes: Int) =
		searchBar.inflateMenu(barSide(side), menuRes)

	fun inflateDockedLeftMenu(@MenuRes menuRes: Int) =
		inflateDockedMenu(DockedMenuSide.LEFT, menuRes)

	fun inflateDockedRightMenu(@MenuRes menuRes: Int) =
		inflateDockedMenu(DockedMenuSide.RIGHT, menuRes)

	/** Installs a [Menu] instance as the dock's menu of [side] (mode becomes CUSTOM); `null` clears it. */
	fun setDockedMenu(side: DockedMenuSide, menu: Menu?) = searchBar.setMenu(barSide(side), menu)

	/**
	 * Builds the dock's menu of [side] in place.
	 *
	 * ```kotlin
	 * docked.setDockedMenu(ComponentDockedSearchBar.DockedMenuSide.RIGHT) {
	 *     addItem(R.id.action_filter, "Filter", filterDrawable, MenuItem.SHOW_AS_ACTION_ALWAYS)
	 * }
	 * ```
	 *
	 * @return the reactive [Menu] now installed.
	 */
	fun setDockedMenu(side: DockedMenuSide, build: Menu.() -> Unit): Menu =
		searchBar.setMenu(barSide(side), build)

	fun setDockedLeftMenu(menu: Menu?) = setDockedMenu(DockedMenuSide.LEFT, menu)
	fun setDockedRightMenu(menu: Menu?) = setDockedMenu(DockedMenuSide.RIGHT, menu)

	/** Like [getDockedMenu], but installs an empty menu first when [side] has none. */
	fun getOrCreateDockedMenu(side: DockedMenuSide): Menu = searchBar.getOrCreateMenu(barSide(side))

	/** What [side] shows while the dock is open: NONE, RECYCLE (the regular pill menu) or CUSTOM (the dock's own). */
	fun setDockedMenuMode(side: DockedMenuSide, mode: ComponentSearchBar.ActiveMenuMode) =
		searchBar.setActiveMenuMode(barSide(side), mode)

	fun getDockedMenuMode(side: DockedMenuSide): ComponentSearchBar.ActiveMenuMode =
		searchBar.getActiveMenuMode(barSide(side))

	fun setDockedLeftMenuMode(mode: ComponentSearchBar.ActiveMenuMode) =
		setDockedMenuMode(DockedMenuSide.LEFT, mode)

	fun setDockedRightMenuMode(mode: ComponentSearchBar.ActiveMenuMode) =
		setDockedMenuMode(DockedMenuSide.RIGHT, mode)

	fun getDockedLeftMenuMode(): ComponentSearchBar.ActiveMenuMode =
		getDockedMenuMode(DockedMenuSide.LEFT)

	fun getDockedRightMenuMode(): ComponentSearchBar.ActiveMenuMode =
		getDockedMenuMode(DockedMenuSide.RIGHT)

	/** The reactive [Menu] of [side]'s dock menu, or `null` if no menu is installed in it. */
	fun getDockedMenu(side: DockedMenuSide): Menu? = searchBar.getMenu(barSide(side))
	fun getDockedLeftMenu(): Menu? = getDockedMenu(DockedMenuSide.LEFT)
	fun getDockedRightMenu(): Menu? = getDockedMenu(DockedMenuSide.RIGHT)

	fun getSelectedDockedMenuItem(side: DockedMenuSide): MenuItem? =
		searchBar.getSelectedMenuItem(barSide(side))

	fun getSelectedDockedLeftMenuItem(): MenuItem? = getSelectedDockedMenuItem(DockedMenuSide.LEFT)
	fun getSelectedDockedRightMenuItem(): MenuItem? =
		getSelectedDockedMenuItem(DockedMenuSide.RIGHT)

	/** Removes the dock's menu of [side]; the slot goes back to NONE (empty while the dock is open). */
	fun clearDockedMenu(side: DockedMenuSide) = searchBar.clearMenu(barSide(side))
	fun clearDockedLeftMenu() = clearDockedMenu(DockedMenuSide.LEFT)
	fun clearDockedRightMenu() = clearDockedMenu(DockedMenuSide.RIGHT)

	fun refreshDockedMenu(side: DockedMenuSide) = searchBar.refreshMenu(barSide(side))
	fun refreshDockedLeftMenu() = refreshDockedMenu(DockedMenuSide.LEFT)
	fun refreshDockedRightMenu() = refreshDockedMenu(DockedMenuSide.RIGHT)

	fun setDockedItemAlwaysInOverflow(
		side: DockedMenuSide,
		itemId: Int,
		alwaysInOverflow: Boolean
	) =
		searchBar.setItemAlwaysInOverflow(barSide(side), itemId, alwaysInOverflow)

	fun setDockedLeftItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setDockedItemAlwaysInOverflow(DockedMenuSide.LEFT, itemId, alwaysInOverflow)

	fun setDockedRightItemAlwaysInOverflow(itemId: Int, alwaysInOverflow: Boolean) =
		setDockedItemAlwaysInOverflow(DockedMenuSide.RIGHT, itemId, alwaysInOverflow)

	fun setOnDockedItemMenuClickListener(
		side: DockedMenuSide,
		listener: ComponentSearchBar.OnItemMenuClickListener?
	) =
		searchBar.setOnItemMenuClickListener(barSide(side), listener)

	fun setOnDockedItemMenuLongClickListener(
		side: DockedMenuSide,
		listener: ComponentSearchBar.OnItemMenuLongClickListener?
	) =
		searchBar.setOnItemMenuLongClickListener(barSide(side), listener)

	fun setOnDockedItemMenuChangedListener(
		side: DockedMenuSide,
		listener: ComponentSearchBar.OnItemMenuChangedListener?
	) =
		searchBar.setOnItemMenuChangedListener(barSide(side), listener)

	fun setOnDockedItemMenuLongChangedListener(
		side: DockedMenuSide,
		listener: ComponentSearchBar.OnItemMenuLongChangedListener?
	) =
		searchBar.setOnItemMenuLongChangedListener(barSide(side), listener)

	fun setOnDockedLeftItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		setOnDockedItemMenuClickListener(DockedMenuSide.LEFT, listener)

	fun setOnDockedLeftItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		setOnDockedItemMenuLongClickListener(DockedMenuSide.LEFT, listener)

	fun setOnDockedLeftItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		setOnDockedItemMenuChangedListener(DockedMenuSide.LEFT, listener)

	fun setOnDockedLeftItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		setOnDockedItemMenuLongChangedListener(DockedMenuSide.LEFT, listener)

	fun setOnDockedRightItemMenuClickListener(listener: ComponentSearchBar.OnItemMenuClickListener?) =
		setOnDockedItemMenuClickListener(DockedMenuSide.RIGHT, listener)

	fun setOnDockedRightItemMenuLongClickListener(listener: ComponentSearchBar.OnItemMenuLongClickListener?) =
		setOnDockedItemMenuLongClickListener(DockedMenuSide.RIGHT, listener)

	fun setOnDockedRightItemMenuChangedListener(listener: ComponentSearchBar.OnItemMenuChangedListener?) =
		setOnDockedItemMenuChangedListener(DockedMenuSide.RIGHT, listener)

	fun setOnDockedRightItemMenuLongChangedListener(listener: ComponentSearchBar.OnItemMenuLongChangedListener?) =
		setOnDockedItemMenuLongChangedListener(DockedMenuSide.RIGHT, listener)

	fun setDockedOverflowIcon(side: DockedMenuSide, icon: Drawable?) =
		searchBar.setOverflowIcon(barSide(side), icon)

	fun setDockedOverflowIcon(side: DockedMenuSide, @DrawableRes iconRes: Int) =
		searchBar.setOverflowIcon(barSide(side), iconRes)

	fun setDockedLeftOverflowIcon(icon: Drawable?) =
		setDockedOverflowIcon(DockedMenuSide.LEFT, icon)

	fun setDockedLeftOverflowIcon(@DrawableRes iconRes: Int) =
		setDockedOverflowIcon(DockedMenuSide.LEFT, iconRes)

	fun setDockedRightOverflowIcon(icon: Drawable?) =
		setDockedOverflowIcon(DockedMenuSide.RIGHT, icon)

	fun setDockedRightOverflowIcon(@DrawableRes iconRes: Int) =
		setDockedOverflowIcon(DockedMenuSide.RIGHT, iconRes)

	// endregion


	// region Dock menu rules --------------------------------------------------------------------

	/** `@menu/...` -> CUSTOM menu; `recycle` / `none` -> that mode. Same value format as the bar's `*MenuActive` attributes. */
	private fun readDockedMenuAttr(a: TypedArray, index: Int, side: DockedMenuSide) {
		if (!a.hasValue(index)) return
		val menuRes = a.getResourceId(index, 0)
		if (menuRes != 0) {
			inflateDockedMenu(side, menuRes)
		} else {
			val recycle = a.getInt(index, 0) == ATTR_RECYCLE
			setDockedMenuMode(
				side,
				if (recycle) ComponentSearchBar.ActiveMenuMode.RECYCLE else ComponentSearchBar.ActiveMenuMode.NONE
			)
		}
	}

	/** Outside the pill nothing shows while the dock is open: both OUTER active slots stay NONE. */
	private fun enforceOuterMenusForbidden() {
		for (side in arrayOf(
			ComponentSearchBar.MenuSide.LEFT_ACTIVE,
			ComponentSearchBar.MenuSide.RIGHT_ACTIVE
		)) {
			if (searchBar.getActiveMenuMode(side) == ComponentSearchBar.ActiveMenuMode.CUSTOM) searchBar.clearMenu(
				side
			)
			searchBar.setActiveMenuMode(side, ComponentSearchBar.ActiveMenuMode.NONE)
		}
	}

	/** Construction-time setup: outer menus forbidden; the pill menus stay while the dock is open unless the XML says otherwise. */
	private fun applyDockedMenuRules() {
		val transitionEnabled = searchBar.isMenuTransitionEnabled()
		searchBar.setMenuTransitionEnabled(false) // nothing to animate while still being built
		try {
			enforceOuterMenusForbidden()
			if (!pillLeftActiveExplicit && searchBar.getPillLeftActiveMenuMode() == ComponentSearchBar.ActiveMenuMode.NONE) {
				searchBar.setPillLeftActiveMenuMode(ComponentSearchBar.ActiveMenuMode.RECYCLE)
			}
			if (!pillRightActiveExplicit && searchBar.getPillRightActiveMenuMode() == ComponentSearchBar.ActiveMenuMode.NONE) {
				searchBar.setPillRightActiveMenuMode(ComponentSearchBar.ActiveMenuMode.RECYCLE)
			}
		} finally {
			searchBar.setMenuTransitionEnabled(transitionEnabled)
		}
	}

	// endregion


	// region State saving ------------------------------------------------------------------------
	// The inner bar has no id, so this view saves what matters itself (query + active state).

	override fun onSaveInstanceState(): Parcelable {
		val state = SavedState(super.onSaveInstanceState())
		state.query = searchBar.getQuery().toString()
		state.isSearchActive = searchBar.isSearchActive()
		return state
	}

	override fun onRestoreInstanceState(state: Parcelable?) {
		if (state !is SavedState) {
			super.onRestoreInstanceState(state)
			return
		}
		super.onRestoreInstanceState(state.superState)
		searchBar.setQuery(state.query)
		searchBar.setSearchActive(state.isSearchActive)
	}

	private class SavedState : BaseSavedState {
		var query: String? = null
		var isSearchActive: Boolean = false

		constructor(superState: Parcelable?) : super(superState)

		constructor(parcel: Parcel) : super(parcel) {
			query = parcel.readString()
			isSearchActive = parcel.readInt() != 0
		}

		override fun writeToParcel(out: Parcel, flags: Int) {
			super.writeToParcel(out, flags)
			out.writeString(query)
			out.writeInt(if (isSearchActive) 1 else 0)
		}

		companion object CREATOR : Parcelable.Creator<SavedState> {
			override fun createFromParcel(parcel: Parcel) = SavedState(parcel)
			override fun newArray(size: Int): Array<SavedState?> = arrayOfNulls(size)
		}
	}

	// endregion
}