package com.deavidig.sketch.mod.res.drawable

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/** Keeps a nested block from silently calling functions of an outer one. */
@DslMarker
annotation class ComponentDrawableDsl

/**
 * Declares a [Drawable] in Kotlin with the same shape as a `res/drawable` XML file:
 * `shape { solid() corners() }`, `layerList { item { } }`, `selector { state { } }`,
 * `ripple { content { } mask { } }` and `inset { }`. Any of them can be nested inside the others.
 *
 * Requires API 21+ (`RippleDrawable`, `ColorStateList` fills). Some layer attributes need API 23+
 * and are ignored below that.
 *
 * ### XML
 * ```xml
 * <selector>
 *     <item android:state_pressed="true">
 *         <shape android:shape="rectangle">
 *             <solid android:color="#1565C0" />
 *             <corners android:radius="12dp" />
 *         </shape>
 *     </item>
 *     <item>
 *         <shape android:shape="rectangle">
 *             <gradient android:startColor="#42A5F5" android:endColor="#1E88E5" android:angle="270" />
 *             <stroke android:width="1dp" android:color="#0D47A1" />
 *             <corners android:radius="12dp" />
 *         </shape>
 *     </item>
 * </selector>
 * ```
 *
 * ### Kotlin
 * ```kotlin
 * val background = ComponentDrawableBuilder.selector(context) {
 *     state(State.PRESSED) {
 *         shape {
 *             solid(0xFF1565C0.toInt())
 *             corners(12.dp)
 *         }
 *     }
 *     default {
 *         shape {
 *             gradient {
 *                 startColor = 0xFF42A5F5.toInt()
 *                 endColor = 0xFF1E88E5.toInt()
 *                 angle(270)
 *             }
 *             stroke(1.dpInt, 0xFF0D47A1.toInt())
 *             corners(12.dp)
 *         }
 *     }
 * }
 * button.background = background
 * ```
 *
 * A button with ripple (the mask is what keeps the ripple inside the rounded corners):
 * ```kotlin
 * val ripple = ComponentDrawableBuilder.ripple(context, 0x33FFFFFF) {
 *     content { shape { solid(0xFF1E88E5.toInt()); corners(12.dp) } }
 *     mask { shape { solid(Color.WHITE); corners(12.dp) } }
 * }
 * ```
 *
 * Inside every block `12.dp` gives dp converted to pixels as a [Float] and `12.dpInt` as an [Int].
 *
 * @author DeanielIG, DeavidIG
 */
object ComponentDrawableBuilder {

	/** Equivalent of `android:shape`. */
	enum class Shape(internal val flag: Int) {
		RECTANGLE(GradientDrawable.RECTANGLE),
		OVAL(GradientDrawable.OVAL),
		LINE(GradientDrawable.LINE)
	}

	/** Equivalent of `android:type` of a `<gradient>`. */
	enum class GradientType(internal val flag: Int) {
		LINEAR(GradientDrawable.LINEAR_GRADIENT),
		RADIAL(GradientDrawable.RADIAL_GRADIENT),
		SWEEP(GradientDrawable.SWEEP_GRADIENT)
	}

	/**
	 * Equivalent of the `android:state_*` attributes, to be used with [SelectorScope.state].
	 * Use [not] for the negated version (`android:state_enabled="false"`).
	 */
	object State {
		const val PRESSED = android.R.attr.state_pressed
		const val FOCUSED = android.R.attr.state_focused
		const val SELECTED = android.R.attr.state_selected
		const val CHECKED = android.R.attr.state_checked
		const val ENABLED = android.R.attr.state_enabled
		const val ACTIVATED = android.R.attr.state_activated
		const val HOVERED = android.R.attr.state_hovered

		/** The negation of [state], e.g. `State.not(State.ENABLED)`. */
		fun not(state: Int): Int = -state
	}

	/** Creates a [GradientDrawable] (`<shape>`) filled with [block]. */
	fun shape(context: Context, block: ShapeScope.() -> Unit): GradientDrawable {
		val scope = ShapeScope(context).apply(block)
		val radii = scope.radii
		return GradientDrawable().apply {
			setShape(scope.shape.flag)
			scope.size?.let { setSize(it.first, it.second) }
			scope.solid?.let { setColor(it) }
			if (radii != null) {
				setCornerRadii(radii)
			} else if (scope.radius > 0f) {
				setCornerRadius(scope.radius)
			}
			scope.stroke?.let { setStroke(it.width, it.color, it.dashWidth, it.dashGap) }
			// Gradient goes last: it replaces the solid fill.
			scope.gradient?.applyTo(this)
		}
	}

	/** Creates a [LayerDrawable] (`<layer-list>`) filled with [block]. Items are drawn in order, the last one on top. */
	fun layerList(context: Context, block: LayerListScope.() -> Unit): LayerDrawable {
		val scope = LayerListScope(context).apply(block)
		require(scope.items.isNotEmpty()) { "layerList needs at least one item." }
		val layers = scope.items.map { it.build("A layerList item") }
		val result = LayerDrawable(layers.toTypedArray())
		scope.items.forEachIndexed { index, item -> item.applyTo(result, index) }
		return result
	}

	/**
	 * Creates a [StateListDrawable] (`<selector>`) filled with [block].
	 * As in XML, the first state that matches wins, so declare the most specific ones first.
	 */
	fun selector(context: Context, block: SelectorScope.() -> Unit): StateListDrawable {
		val scope = SelectorScope(context).apply(block)
		return StateListDrawable().apply {
			setEnterFadeDuration(scope.enterFadeDuration)
			setExitFadeDuration(scope.exitFadeDuration)
			scope.states.forEach { (stateSet, drawable) -> addState(stateSet, drawable) }
		}
	}

	/** Creates a [RippleDrawable] (`<ripple>`) with the given [color]. */
	fun ripple(
		context: Context,
		color: ColorStateList,
		block: RippleScope.() -> Unit = {}
	): RippleDrawable {
		val scope = RippleScope(context).apply(block)
		return RippleDrawable(color, scope.content, scope.mask).also {
			if (scope.radius >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
				it.setRadius(scope.radius)
			}
		}
	}

	/** @see ripple */
	fun ripple(
		context: Context,
		@ColorInt color: Int,
		block: RippleScope.() -> Unit = {}
	): RippleDrawable = ripple(context, ColorStateList.valueOf(color), block)

	/** Creates an [InsetDrawable] (`<inset>`) around the drawable declared in [block]. */
	fun inset(
		context: Context,
		left: Int = 0,
		top: Int = 0,
		right: Int = 0,
		bottom: Int = 0,
		block: DrawableScope.() -> Unit
	): InsetDrawable {
		val inner = DrawableScope(context).apply(block).build("inset")
		return InsetDrawable(inner, left, top, right, bottom)
	}

	/** Common base of every scope: gives access to the context and to the `dp` helpers. */
	@ComponentDrawableDsl
	abstract class BaseScope internal constructor(internal val context: Context) {

		/** [this] dp converted to pixels. */
		val Number.dp: Float
			get() = toFloat() * context.resources.displayMetrics.density

		/** [this] dp converted to pixels, rounded. */
		val Number.dpInt: Int
			get() = dp.roundToInt()
	}

	/**
	 * A place that holds exactly one drawable. Declare it with one of [shape], [layerList], [selector],
	 * [ripple], [inset], [color], [colorRes], [resource] or [drawable]. If you declare several, the last one wins.
	 */
	@ComponentDrawableDsl
	open class DrawableScope internal constructor(context: Context) : BaseScope(context) {

		private var result: Drawable? = null

		/** An already built drawable. */
		fun drawable(drawable: Drawable) {
			result = drawable
		}

		/** A drawable resource (`@drawable/...`). It is mutated, so changing it does not affect other users of the resource. */
		fun resource(@DrawableRes resId: Int) {
			val loaded = requireNotNull(ContextCompat.getDrawable(context, resId)) {
				"Drawable resource $resId could not be loaded."
			}
			result = loaded.mutate()
		}

		/** A solid color, as a `<color>` drawable. */
		fun color(@ColorInt color: Int) {
			result = ColorDrawable(color)
		}

		/** A solid color from a color resource. */
		fun colorRes(@ColorRes resId: Int) {
			result = ColorDrawable(ContextCompat.getColor(context, resId))
		}

		/** A nested `<shape>`. */
		fun shape(block: ShapeScope.() -> Unit) {
			result = ComponentDrawableBuilder.shape(context, block)
		}

		/** A nested `<layer-list>`. */
		fun layerList(block: LayerListScope.() -> Unit) {
			result = ComponentDrawableBuilder.layerList(context, block)
		}

		/** A nested `<selector>`. */
		fun selector(block: SelectorScope.() -> Unit) {
			result = ComponentDrawableBuilder.selector(context, block)
		}

		/** A nested `<ripple>`. */
		fun ripple(color: ColorStateList, block: RippleScope.() -> Unit = {}) {
			result = ComponentDrawableBuilder.ripple(context, color, block)
		}

		/** @see ripple */
		fun ripple(@ColorInt color: Int, block: RippleScope.() -> Unit = {}) {
			result = ComponentDrawableBuilder.ripple(context, color, block)
		}

		/** A nested `<inset>`. */
		fun inset(
			left: Int = 0,
			top: Int = 0,
			right: Int = 0,
			bottom: Int = 0,
			block: DrawableScope.() -> Unit
		) {
			result = ComponentDrawableBuilder.inset(context, left, top, right, bottom, block)
		}

		internal fun build(owner: String): Drawable = result ?: throw IllegalStateException(
			"$owner needs a drawable: declare one with shape { }, color(), resource(), etc."
		)
	}

	/** Content of a `<shape>` element. */
	@ComponentDrawableDsl
	class ShapeScope internal constructor(context: Context) : BaseScope(context) {

		/** `android:shape`. */
		var shape: Shape = Shape.RECTANGLE

		internal var solid: ColorStateList? = null
		internal var size: Pair<Int, Int>? = null
		internal var radius: Float = 0f
		internal var radii: FloatArray? = null
		internal var stroke: StrokeSpec? = null
		internal var gradient: GradientScope? = null

		/** `<solid android:color>`. */
		fun solid(@ColorInt color: Int) {
			solid = ColorStateList.valueOf(color)
		}

		/** `<solid android:color>` with a color state list. */
		fun solid(color: ColorStateList) {
			solid = color
		}

		/** `<solid android:color>` from a color resource. */
		fun solidRes(@ColorRes resId: Int) {
			solid = ContextCompat.getColorStateList(context, resId)
		}

		/** `<stroke>`; [width] is in pixels, use `1.dpInt`. A dash needs both [dashWidth] and [dashGap]. */
		fun stroke(width: Int, @ColorInt color: Int, dashWidth: Float = 0f, dashGap: Float = 0f) {
			stroke = StrokeSpec(width, color, dashWidth, dashGap)
		}

		/** `<corners android:radius>`, in pixels: use `12.dp`. */
		fun corners(radius: Float) {
			this.radius = radius
			radii = null
		}

		/** `<corners>` with one radius per corner, in pixels. */
		fun corners(topLeft: Float, topRight: Float, bottomRight: Float, bottomLeft: Float) {
			radii = floatArrayOf(
				topLeft, topLeft,
				topRight, topRight,
				bottomRight, bottomRight,
				bottomLeft, bottomLeft
			)
		}

		/** `<size>`, in pixels. */
		fun size(width: Int, height: Int) {
			size = width to height
		}

		/** `<gradient>`. When present it replaces [solid]. */
		fun gradient(block: GradientScope.() -> Unit) {
			gradient = GradientScope(context).apply(block)
		}
	}

	internal class StrokeSpec(val width: Int, val color: Int, val dashWidth: Float, val dashGap: Float)

	/** Attributes of a `<gradient>` element. */
	@ComponentDrawableDsl
	class GradientScope internal constructor(context: Context) : BaseScope(context) {

		/** `android:type`. */
		var type: GradientType = GradientType.LINEAR

		/** `android:startColor`. */
		@ColorInt
		var startColor: Int? = null

		/** `android:centerColor`. */
		@ColorInt
		var centerColor: Int? = null

		/** `android:endColor`. */
		@ColorInt
		var endColor: Int? = null

		/** `android:centerX`, a fraction from 0 to 1. */
		var centerX: Float = 0.5f

		/** `android:centerY`, a fraction from 0 to 1. */
		var centerY: Float = 0.5f

		/** `android:gradientRadius`, in pixels. Required for [GradientType.RADIAL]. */
		var radius: Float? = null

		/** Direction of a linear gradient. The default is the same as XML's `android:angle="0"`. */
		var orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.LEFT_RIGHT

		private var colors: IntArray? = null

		/** More than three colors: replaces [startColor], [centerColor] and [endColor]. */
		fun colors(@ColorInt vararg colors: Int) {
			this.colors = colors
		}

		/** `android:angle`: a multiple of 45, with the same meaning as in XML (0 = left to right, 90 = bottom to top). */
		fun angle(degrees: Int) {
			orientation = when (((degrees % 360) + 360) % 360) {
				0 -> GradientDrawable.Orientation.LEFT_RIGHT
				45 -> GradientDrawable.Orientation.BL_TR
				90 -> GradientDrawable.Orientation.BOTTOM_TOP
				135 -> GradientDrawable.Orientation.BR_TL
				180 -> GradientDrawable.Orientation.RIGHT_LEFT
				225 -> GradientDrawable.Orientation.TR_BL
				270 -> GradientDrawable.Orientation.TOP_BOTTOM
				315 -> GradientDrawable.Orientation.TL_BR
				else -> throw IllegalArgumentException("angle must be a multiple of 45, was $degrees.")
			}
		}

		internal fun applyTo(drawable: GradientDrawable) {
			val stops = colors ?: run {
				require(startColor != null && endColor != null) {
					"gradient needs startColor and endColor, or colors(...)."
				}
				listOfNotNull(startColor, centerColor, endColor).toIntArray()
			}
			require(stops.size >= 2) { "gradient needs at least 2 colors." }
			require(type != GradientType.RADIAL || radius != null) {
				"A radial gradient needs a radius."
			}
			drawable.setGradientType(type.flag)
			drawable.setColors(stops)
			drawable.setOrientation(orientation)
			drawable.setGradientCenter(centerX, centerY)
			radius?.let { drawable.setGradientRadius(it) }
		}
	}

	/** Content of a `<layer-list>` element. */
	@ComponentDrawableDsl
	class LayerListScope internal constructor(context: Context) : BaseScope(context) {

		internal val items = mutableListOf<LayerItemScope>()

		/** Declares an `<item>`; declare its drawable inside [block]. */
		fun item(block: LayerItemScope.() -> Unit) {
			items.add(LayerItemScope(context).apply(block))
		}

		/** Declares an `<item android:drawable>` from a drawable resource. */
		fun item(@DrawableRes resId: Int, block: LayerItemScope.() -> Unit = {}) {
			items.add(LayerItemScope(context).apply {
				resource(resId)
				block()
			})
		}

		/** Declares an `<item>` from an already built drawable. */
		fun item(drawable: Drawable, block: LayerItemScope.() -> Unit = {}) {
			items.add(LayerItemScope(context).apply {
				drawable(drawable)
				block()
			})
		}
	}

	/** Attributes of an `<item>` of a `<layer-list>`; its drawable is declared like in any [DrawableScope]. */
	@ComponentDrawableDsl
	class LayerItemScope internal constructor(context: Context) : DrawableScope(context) {

		/** `android:id`. */
		var id: Int = View.NO_ID

		/** `android:left`, in pixels. */
		var left: Int = 0

		/** `android:top`, in pixels. */
		var top: Int = 0

		/** `android:right`, in pixels. */
		var right: Int = 0

		/** `android:bottom`, in pixels. */
		var bottom: Int = 0

		/** `android:width`, in pixels; `-1` keeps the drawable's own size. Needs API 23. */
		var width: Int = -1

		/** `android:height`, in pixels; `-1` keeps the drawable's own size. Needs API 23. */
		var height: Int = -1

		/** `android:gravity`, a [Gravity] flag. Needs API 23. */
		var gravity: Int = Gravity.NO_GRAVITY

		/** Same inset on the four sides. */
		fun insets(all: Int) {
			left = all
			top = all
			right = all
			bottom = all
		}

		/** Sets [left], [top], [right] and [bottom] at once. */
		fun insets(left: Int, top: Int, right: Int, bottom: Int) {
			this.left = left
			this.top = top
			this.right = right
			this.bottom = bottom
		}

		internal fun applyTo(layer: LayerDrawable, index: Int) {
			if (id != View.NO_ID) layer.setId(index, id)
			layer.setLayerInset(index, left, top, right, bottom)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
				if (width >= 0) layer.setLayerWidth(index, width)
				if (height >= 0) layer.setLayerHeight(index, height)
				if (gravity != Gravity.NO_GRAVITY) layer.setLayerGravity(index, gravity)
			}
		}
	}

	/** Content of a `<selector>` element. */
	@ComponentDrawableDsl
	class SelectorScope internal constructor(context: Context) : BaseScope(context) {

		internal val states = mutableListOf<Pair<IntArray, Drawable>>()

		/** `android:enterFadeDuration`, in milliseconds. */
		var enterFadeDuration: Int = 0

		/** `android:exitFadeDuration`, in milliseconds. */
		var exitFadeDuration: Int = 0

		/**
		 * Declares an `<item>` that applies when all the given [states] match.
		 * Use [State] constants, and [State.not] for the negated ones.
		 */
		fun state(vararg states: Int, block: DrawableScope.() -> Unit) {
			val drawable = DrawableScope(context).apply(block).build("A selector state")
			this.states.add(states to drawable)
		}

		/** The `<item>` without any state: it matches always, so it goes last. */
		fun default(block: DrawableScope.() -> Unit) = state(block = block)
	}

	/** Content of a `<ripple>` element. */
	@ComponentDrawableDsl
	class RippleScope internal constructor(context: Context) : BaseScope(context) {

		internal var content: Drawable? = null
		internal var mask: Drawable? = null

		/** `android:radius`, in pixels; `-1` uses the default. Needs API 23. */
		var radius: Int = -1

		/** The drawable that is drawn under the ripple (`<item android:drawable>`). */
		fun content(block: DrawableScope.() -> Unit) {
			content = DrawableScope(context).apply(block).build("A ripple content")
		}

		/**
		 * The drawable that limits where the ripple is drawn (`<item android:id="@android:id/mask">`):
		 * only its shape matters, not its color. Without a mask nor content the ripple is unbounded (borderless).
		 */
		fun mask(block: DrawableScope.() -> Unit) {
			mask = DrawableScope(context).apply(block).build("A ripple mask")
		}
	}
}