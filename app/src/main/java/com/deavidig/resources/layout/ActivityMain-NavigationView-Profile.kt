package com.deavidig.resources.layout

import android.content.Context
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.deavidig.sketch.mod.view.dp
import com.deavidig.sketch.project.R
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.CornerTreatment
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.textview.MaterialTextView

class `ActivityMain-NavigationView-Profile`(context: Context) : LinearLayout(context) {
	init {
		orientation = VERTICAL
		setPadding(dp(16), 0, dp(16), 0)

		addView(ShapeableImageView())
		addView(`MaterialTextView$1`())
		addView(`MaterialTextView$2`())
	}

	private fun ShapeableImageView() = ShapeableImageView(context).apply {
		layoutParams = ViewGroup.LayoutParams(dp(75), dp(75))
		shapeAppearanceModel = ShapeAppearanceModel.builder()
			.setAllCornerSizes(112.5f).build()
		setImageResource(R.drawable.ic_user_24)
		scaleType = ImageView.ScaleType.CENTER_CROP
		setBackgroundColor(context.getColor(android.R.color.darker_gray))
	}

	private fun `MaterialTextView$1`() = MaterialTextView(context).apply {
		textSize = 26f
		setTypeface(Typeface.DEFAULT, Typeface.BOLD)
		text = context.getString(R.string.app_name)
	}

	private fun `MaterialTextView$2`() = MaterialTextView(context).apply {
		textSize = 16f
		setTextColor(context.getColor(android.R.color.darker_gray))
		text = "default_user@gmail.com"
	}
}