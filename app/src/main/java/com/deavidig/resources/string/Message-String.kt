package com.deavidig.resources.string

import com.deavidig.sketch.mod.res.string.ComponentStringBuilder.StringsScope
import com.deavidig.sketch.project.R

fun StringsScope.`Message-String`() {
	string(name = R.string.back_again_to_exit) {
		spanish = "¡Presiona otra vez atras para salir!"
		native = "back again to exit!"
	}
}