package com.shrobon

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object ShrobonAppVisibility {
    private val mutableForeground = MutableStateFlow(false)
    val foreground = mutableForeground.asStateFlow()

    internal fun update(isForeground: Boolean) {
        mutableForeground.value = isForeground
    }
}
