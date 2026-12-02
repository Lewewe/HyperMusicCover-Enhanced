package com.os4.musiccover.ui.screen.extensions

import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * An extension's settings drawn from the `schema` its provider returns (see HyperRear's Schema.kt
 * for the format), so a new or changed setting needs no HMC-E release. Values come from [state]
 * (its `query`), and a change goes to [onSet] (its `configure`), with whether the item asks for
 * the extension's host to be restarted after it.
 */
@Suppress("DEPRECATION") // Bundle.getParcelableArrayList(String): the typed one is API 33+, and these are Bundles.
internal fun LazyListScope.extensionSchemaItems(schema: Bundle, state: Bundle,
    onSet: (key: String, value: Any, restartHost: Boolean) -> Unit) {
    val groups = schema.getParcelableArrayList<Bundle>("groups") ?: return
    groups.forEachIndexed { index, group ->
        item(key = "schema-$index") {
            Column {
                group.getString("title")?.let { SmallTitle(text = it) }
                Card(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    group.getParcelableArrayList<Bundle>("items")?.forEach { SchemaItem(it, state, onSet) }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SchemaItem(item: Bundle, state: Bundle, onSet: (String, Any, Boolean) -> Unit) {
    // Until its state has been read: no guessed value, and no "never" warning flashing up.
    val key = item.getString("key")?.takeIf(state::containsKey) ?: return
    val title = item.getString("title").orEmpty()
    val summary = item.getString("summary")
    val enabled = !item.getBoolean("locked") && item.getString("requires").let { it == null || state.getBoolean(it) }
    fun set(value: Any) = onSet(key, value, item.getBoolean("restartHost"))
    when (item.getString("type")) {
        "switch" -> {
            // A locked switch shows off, as the page did before: it cannot do anything here.
            val checked = state.getBoolean(key) && !item.getBoolean("locked")
            SwitchPreference(title = title, summary = summary, checked = checked, enabled = enabled,
                onCheckedChange = { set(it) })
        }
        "time" -> StandbyTimeRow(title = title, summary = summary.orEmpty(), stored = state.getInt(key),
            range = item.getInt("min", 1)..item.getInt("max", 86_400), enabled = enabled,
            neverWarning = item.getString("warning").orEmpty(), onChange = { set(it) })
    }
}
