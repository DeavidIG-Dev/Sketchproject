package com.deavidig.resources.layout

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.deavidig.resources.menu.AvatarMenu
import com.deavidig.resources.menu.FilterMenu
import com.deavidig.resources.menu.FloatingActionMenu
import com.deavidig.resources.menu.NavigationMenu
import com.deavidig.sketch.mod.floatingactionbutton.widget.FloatingActionButtonMenu
import com.deavidig.sketch.mod.res.menu.builder.ComponentMenuBuilder
import com.deavidig.sketch.mod.search.widget.ComponentDockedSearchBar
import com.deavidig.sketch.mod.search.widget.ComponentSearchBar
import com.deavidig.sketch.mod.view.dp
import com.deavidig.sketch.project.R
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.navigation.NavigationView

// Layout-Class.
class ActivityMain(context: Context) : DrawerLayout(context) {
	val barSearch: ComponentDockedSearchBar = ComponentDockedSearchBar()
	val navigationActivity: NavigationView = NavigationView()

	val dockedProjectLis: RecyclerView = `RecyclerView$2`()
	val projectLis: RecyclerView = `RecyclerView$1`()
	val buttonProjectCreator: FloatingActionButtonMenu = FloatingActionButtonMenu()


	init {
		id = R.id.main
		layoutParams = ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

		addView(CoordinatorLayout())
		addView(navigationActivity)
	}

	private fun CoordinatorLayout() = CoordinatorLayout(context).apply {
		layoutParams = ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
		addView(AppBarLayout())
		addView(buttonProjectCreator)
	}

		private fun AppBarLayout() = AppBarLayout(context).apply {
			layoutParams = ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
			isLiftOnScroll = true

			addView(barSearch)
		}

			private fun ComponentDockedSearchBar() = ComponentDockedSearchBar(context).apply {
				id = R.id.bar_search
				layoutParams = ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
				setQueryHint(context.getString(R.string.enter_project_name))
				setPadding(0, dp(12), 0, dp(12))
				setContentInsetStartWithNavigation(0)
				setContentInsetEnd(0)
				setNavigationTransitionEnabled(true)
				setNavigationIcon(R.drawable.ic_menu_24)
				setMenuTransitionEnabled(false)
				setMenu(ComponentSearchBar.MenuSide.RIGHT, AvatarMenu(context))
				setContentMaxHeight(dp(950))
				setDockedMenu(ComponentDockedSearchBar.DockedMenuSide.RIGHT, FilterMenu(context))
				setPillElevation(0f)
				setTitle(context.getString(R.string.search_project))
				setTitleTextSize(18f)
			}

			public fun `RecyclerView$2`() = RecyclerView(context).apply {
				id = R.id.docked_project_list
				layoutParams = ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
				layoutManager = LinearLayoutManager(context)
			}

		private fun `RecyclerView$1`() = RecyclerView(context).apply {
			id = R.id.project_list
			layoutParams = CoordinatorLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
				behavior = AppBarLayout.ScrollingViewBehavior()
			}
			setPadding(dp(8), dp(8), dp(8), dp(8))
			layoutManager = LinearLayoutManager(context)
		}

		private fun FloatingActionButtonMenu() = FloatingActionButtonMenu(context).apply {
			id = R.id.button_project_creator
			layoutParams = CoordinatorLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
				setMargins(dp(4), dp(4), dp(4), dp(4))
				gravity = Gravity.END or Gravity.BOTTOM
			}
			setText(context.getString(R.string.projects))
			setMenu(FloatingActionMenu(context))
			setToggleGlyph(FloatingActionButtonMenu.ToggleGlyph.MORE_VERT)
			setScrimEnabled(false)
		}

	private fun NavigationView() = NavigationView(context).apply {
		layoutParams = LayoutParams(dp(320),LayoutParams.MATCH_PARENT, Gravity.START)

		addHeaderView(`ActivityMain-NavigationView-Profile`(context))
		NavigationMenu(context, this)
	}
}