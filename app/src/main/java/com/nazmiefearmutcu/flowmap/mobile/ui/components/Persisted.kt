package com.nazmiefearmutcu.flowmap.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph

/** State backed by the "ui." preferences: the choice survives tab switches and app restarts. */
private class PrefState<T>(private val inner: MutableState<T>, private val save: (T) -> Unit) : MutableState<T> {
    override var value: T
        get() = inner.value
        set(v) { if (v != inner.value) { inner.value = v; save(v) } }
    override fun component1(): T = value
    override fun component2(): (T) -> Unit = { value = it }
}

@Composable
fun rememberPrefInt(key: String, default: Int): MutableState<Int> = remember(key) {
    val s = AppGraph.settings
    PrefState(mutableStateOf(s.uiInt(key, default))) { s.setUiInt(key, it) }
}

@Composable
fun rememberPrefString(key: String, default: String): MutableState<String> = remember(key) {
    val s = AppGraph.settings
    PrefState(mutableStateOf(s.uiString(key, default))) { s.setUiString(key, it) }
}
