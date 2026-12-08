package com.deavidig.sketch

import com.deavidig.resources.string.String
import com.deavidig.sketch.mod.app.ComponentApplication

class ProjectApplication() : ComponentApplication() {
	override fun onCreateStrings() = String(this)
}