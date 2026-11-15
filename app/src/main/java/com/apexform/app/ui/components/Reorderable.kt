package com.apexform.app.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * A column whose items can be dragged into a new order by their handle.
 *
 * While a drag is running the column keeps its own copy of the order and swaps neighbours as the
 * dragged item passes their middle; [onReorder] is called once, when the finger lifts.
 *
 * @param item draws one entry; attach `handle` to the part the user grabs.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    onReorder: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    item: @Composable (item: T, dragging: Boolean, handle: Modifier) -> Unit,
) {
    var order by remember { mutableStateOf(items) }
    var draggingKey by remember { mutableStateOf<Any?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val spacingPx = with(LocalDensity.current) { spacing.toPx() }

    // Follow the source list, except in the middle of a drag.
    LaunchedEffect(items, draggingKey) {
        if (draggingKey == null) order = items
    }

    fun finish() {
        val changed = order.map(key) != items.map(key)
        draggingKey = null
        offset = 0f
        if (changed) onReorder(order)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        order.forEach { entry ->
            val k = key(entry)
            key(k) {
                val dragging = k == draggingKey
                val handle = Modifier.pointerInput(k) {
                    detectDragGestures(
                        onDragStart = {
                            draggingKey = k
                            offset = 0f
                        },
                        onDragEnd = { finish() },
                        onDragCancel = { finish() },
                    ) { change, drag ->
                        change.consume()
                        offset += drag.y
                        val index = order.indexOfFirst { key(it) == k }
                        if (index < 0) return@detectDragGestures
                        if (offset > 0 && index < order.lastIndex) {
                            val step = (heights[key(order[index + 1])] ?: 0) + spacingPx
                            if (offset > step / 2) {
                                order = order.swapped(index, index + 1)
                                offset -= step
                            }
                        } else if (offset < 0 && index > 0) {
                            val step = (heights[key(order[index - 1])] ?: 0) + spacingPx
                            if (-offset > step / 2) {
                                order = order.swapped(index, index - 1)
                                offset += step
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) offset else 0f
                            scaleX = if (dragging) 1.02f else 1f
                            scaleY = if (dragging) 1.02f else 1f
                        }
                        .onSizeChanged { heights[k] = it.height },
                ) {
                    item(entry, dragging, handle)
                }
            }
        }
    }
}

private fun <T> List<T>.swapped(a: Int, b: Int): List<T> = toMutableList().also {
    val tmp = it[a]
    it[a] = it[b]
    it[b] = tmp
}
