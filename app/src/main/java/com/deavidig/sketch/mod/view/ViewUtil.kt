package com.deavidig.sketch.mod.view

import android.util.TypedValue
import android.view.View
import kotlin.math.roundToInt

fun View.dp(value: Int): Int =
	TypedValue.applyDimension(
		TypedValue.COMPLEX_UNIT_DIP,
		value.toFloat(),
		context.resources.displayMetrics
	).roundToInt()