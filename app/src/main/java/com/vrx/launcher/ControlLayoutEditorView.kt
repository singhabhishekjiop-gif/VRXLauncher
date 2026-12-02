package com.vrx.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min

class ControlLayoutEditorView(
    context: Context,
    initialJson: String?,
    customPreset: Boolean
) : View(context) {
    private data class Item(
        var label: String, var x: Float, var y: Float,
        var w: Float, var h: Float, var round: Boolean = false
    )

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB8000000.toInt() }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE0D5EB.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; textSize = 17f
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB52BFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private val items = ArrayList<Item>()
    private var selected = -1
    private var dragDx = 0f
    private var dragDy = 0f
    private val density = resources.displayMetrics.density

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        val parsed = initialJson?.let { runCatching { JSONArray(it) }.getOrNull() }
        if (parsed != null && parsed.length() > 0) {
            for (i in 0 until parsed.length()) {
                val o = parsed.optJSONObject(i) ?: continue
                items.add(Item(o.optString("label"), o.optDouble("x", .5).toFloat(),
                    o.optDouble("y", .5).toFloat(), o.optDouble("w", .08).toFloat(),
                    o.optDouble("h", .1).toFloat(), o.optBoolean("round", false)))
            }
        } else {
            items.addAll(if (customPreset) referencePreset() else defaultPreset())
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF09090D.toInt())
        val w = width.toFloat()
        val h = height.toFloat()
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x18FFFFFF; strokeWidth = 1f
        }
        for (i in 1..3) {
            canvas.drawLine(w * i / 4f, 0f, w * i / 4f, h, grid)
            canvas.drawLine(0f, h * i / 4f, w, h * i / 4f, grid)
        }
        val scale = (resources.displayMetrics.density / 1.0f).coerceIn(.8f, 1.4f)
        items.forEachIndexed { index, item ->
            val cx = item.x * w
            val cy = item.y * h
            val rw = item.w * w * scale
            val rh = item.h * h * scale
            val rect = RectF(cx - rw / 2f, cy - rh / 2f, cx + rw / 2f, cy + rh / 2f)
            canvas.drawRoundRect(rect, if (item.round) rh / 2f else 9f * density, 9f * density, fill)
            canvas.drawRoundRect(rect, if (item.round) rh / 2f else 9f * density, 9f * density, border)
            if (index == selected) canvas.drawRoundRect(rect, 9f * density, 9f * density, selectedPaint)
            text.textSize = min(18f * density, (rw / item.label.length.coerceAtLeast(3)) * 1.55f).coerceAtLeast(10f * density)
            canvas.drawText(item.label, cx, cy + text.textSize * .34f, text)
        }
        if (selected >= 0) {
            val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCB79FF.toInt(); textSize = 12f * density }
            canvas.drawText("Selected: ${items[selected].label}  •  Drag to move", 14f * density, h - 12f * density, hint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                selected = items.indices.minByOrNull { i ->
                    val item = items[i]
                    abs(event.x - item.x * w) + abs(event.y - item.y * h)
                } ?: -1
                if (selected >= 0) {
                    val item = items[selected]
                    dragDx = event.x - item.x * w
                    dragDy = event.y - item.y * h
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (selected >= 0) {
                    val item = items[selected]
                    item.x = ((event.x - dragDx) / w).coerceIn(.025f, .975f)
                    item.y = ((event.y - dragDy) / h).coerceIn(.06f, .94f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun exportJson(): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("label", item.label).put("x", item.x.toDouble())
                .put("y", item.y.toDouble()).put("w", item.w.toDouble())
                .put("h", item.h.toDouble()).put("round", item.round))
        }
        return array.toString()
    }

    companion object {
        private fun item(label: String, x: Float, y: Float, w: Float, h: Float, round: Boolean = false) =
            Item(label, x, y, w, h, round)

        fun referencePreset() = listOf(
            item("F3", .05f, .04f, .10f, .09f), item("TAB", .05f, .16f, .10f, .09f),
            item("CHAT", .16f, .16f, .10f, .09f), item("F5", .05f, .29f, .10f, .09f),
            item("KEYBOARD", .05f, .42f, .10f, .09f), item("CTRL", .05f, .54f, .10f, .09f),
            item("ALT", .20f, .28f, .10f, .09f), item("ESC", .20f, .46f, .10f, .09f),
            item("PRI", .35f, .15f, .18f, .30f), item("⚙", .50f, .10f, .07f, .12f, true),
            item("SEC", .63f, .40f, .16f, .26f), item("MOUSE", .31f, .49f, .16f, .25f),
            item("JOYSTICK", .19f, .76f, .15f, .34f, true), item("B", .05f, .65f, .10f, .14f),
            item("C", .05f, .86f, .10f, .14f), item("F", .70f, .70f, .08f, .15f),
            item("E", .77f, .88f, .09f, .16f), item("□", .91f, .86f, .12f, .16f)
        )

        fun defaultPreset() = listOf(
            item("W", .13f, .64f, .08f, .12f), item("A", .06f, .78f, .08f, .12f),
            item("S", .13f, .91f, .08f, .12f), item("D", .20f, .78f, .08f, .12f),
            item("JUMP", .90f, .78f, .12f, .18f, true), item("SNEAK", .78f, .88f, .10f, .14f),
            item("INVENTORY", .91f, .56f, .12f, .14f), item("CHAT", .08f, .12f, .10f, .10f),
            item("PAUSE", .94f, .10f, .08f, .10f, true), item("ATTACK", .78f, .59f, .12f, .18f, true),
            item("USE", .90f, .43f, .10f, .15f, true)
        )
    }
}
