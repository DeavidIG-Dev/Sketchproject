package com.deavidig.sketch.project

import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import com.deavidig.resources.string.String
import com.deavidig.resources.layout.ActivityMain
import com.deavidig.sketch.mod.app.appcompat.BaseComponentAppCompatActivity

class MainActivity : BaseComponentAppCompatActivity() {
	lateinit var binding: ActivityMain

	override fun onCreateStrings() = String(this)

	val onBackPressedCallback: OnBackPressedCallback = object : OnBackPressedCallback(enabled = true) {
		override fun handleOnBackPressed() {
			if (!binding.isOpen) {
				Toast.makeText(this@MainActivity, this@MainActivity.getString(R.string.back_again_to_exit), Toast.LENGTH_SHORT)
					.show()
				isEnabled = false
			} else {
				isEnabled = true
				binding.close()
			}
		}
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()
		binding = ActivityMain(this)
		setContentView(binding)
		applyWindowInsets()

		onBackPressedDispatcher.addCallback(onBackPressedCallback)
		binding.barSearch.setNavigationOnClickListener {
			binding.open()
			onBackPressedCallback.isEnabled = true
		}

		binding.barSearch.setOnSearchActiveChangeListener {
			if (it) {
				binding.barSearch.setContentInsetStartWithNavigation(24)
				binding.barSearch.setContentInsetEnd(24)
				binding.barSearch.setNavigationIcon(null)
			} else {
				binding.barSearch.setContentInsetStartWithNavigation(0)
				binding.barSearch.setContentInsetEnd(0)
				binding.barSearch.setNavigationIcon(R.drawable.ic_menu_24)
			}
		}

		binding.buttonProjectCreator.setOnItemMenuClickListener {
			Toast.makeText(this@MainActivity, "Menu Clicked: ${it.getLabel()}", Toast.LENGTH_SHORT)
				.show()
		}
	}
}