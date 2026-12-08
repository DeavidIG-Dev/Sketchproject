package com.deavidig.resources.string

import android.content.Context
import com.deavidig.sketch.mod.res.string.ComponentStringBuilder
import com.deavidig.sketch.project.R


fun String(context: Context) = ComponentStringBuilder.resources(context) {
	`Translation-String`()
	`Message-String`()
}
