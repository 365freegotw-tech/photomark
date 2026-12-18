package com.photomark.app

import android.content.Context
import android.graphics.*
import android.view.View

/** A 48 dp accessible touch target around a real circular ink swatch. */
internal class ColorSwatch(context: Context, val color: Int, name: String): View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    init { contentDescription = "${name}色"; isFocusable = true; isClickable = true }
    override fun setSelected(selected: Boolean) {
        super.setSelected(selected)
        if (android.os.Build.VERSION.SDK_INT >= 30) stateDescription = if(selected) "已選取" else "未選取"
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        val x = width / 2f; val y = height / 2f
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f * density
        paint.color = if(isSelected || isPressed || isFocused) Color.rgb(101,216,196) else Color.rgb(105,117,131)
        canvas.drawCircle(x,y,19f*density,paint)
        paint.style = Paint.Style.FILL; paint.color = color
        canvas.drawCircle(x,y,14f*density,paint)
        if(isSelected) {
            paint.color = if(Color.luminance(color) > 0.5f) Color.BLACK else Color.WHITE
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f*density; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(Path().apply { moveTo(x-5*density,y); lineTo(x-1*density,y+4*density); lineTo(x+6*density,y-4*density) },paint)
        }
    }
}
