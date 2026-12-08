package com.deavidig.sketch.mod.app.appcompat

import android.R
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.get
import androidx.drawerlayout.widget.DrawerLayout

open class BaseComponentAppCompatActivity() : ComponentAppCompatActivity() {
	protected final fun applyWindowInsets() {
		var root = (findViewById<View>(R.id.content) as ViewGroup)[0]

		if (root is DrawerLayout) {
			val subRoot = root.getChildAt(1);
			root = root.getChildAt(0)


			ViewCompat.setOnApplyWindowInsetsListener(subRoot) { v, insets ->

				val systemBars = insets.getInsets(
					WindowInsetsCompat.Type.systemBars()
				)

				v.setPadding(
					systemBars.left,
					systemBars.top,
					systemBars.right,
					systemBars.bottom
				)

				insets
			}
		}

		ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->

			val systemBars = insets.getInsets(
				WindowInsetsCompat.Type.systemBars()
			)

			v.setPadding(
				systemBars.left,
				systemBars.top,
				systemBars.right,
				systemBars.bottom
			)

			insets
		}
	}
}