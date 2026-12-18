package com.photomark.app

import kotlin.math.*

data class Point(val x: Float, val y: Float)
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    fun contains(p: Point) = p.x in left..right && p.y in top..bottom
}
class History<T>(initial: T) {
    private val undo = mutableListOf<T>()
    private val redo = mutableListOf<T>()
    var current: T = initial; private set
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    fun commit(next: T) { if (next == current) return; undo.add(current); current = next; redo.clear() }
    fun undo(): T { if (canUndo) { redo.add(current); current = undo.removeAt(undo.lastIndex) }; return current }
    fun redo(): T { if (canRedo) { undo.add(current); current = redo.removeAt(redo.lastIndex) }; return current }
}
object Geometry {
    fun imagePoint(screen: Point, scale: Float, offset: Point) = Point((screen.x-offset.x)/scale, (screen.y-offset.y)/scale)
    fun localPoint(p: Point, center: Point, scale: Float, degrees: Float): Point {
        val r = Math.toRadians(-degrees.toDouble()); val x=(p.x-center.x)/scale; val y=(p.y-center.y)/scale
        return Point((x*cos(r)-y*sin(r)).toFloat(), (x*sin(r)+y*cos(r)).toFloat())
    }
    fun cropBox(w: Float, h: Float, ratio: Float): Box {
        if (ratio <= 0) return Box(0f,0f,w,h)
        val cw=min(w,h*ratio); val ch=cw/ratio
        return Box((w-cw)/2,(h-ch)/2,(w+cw)/2,(h+ch)/2)
    }
    fun distance(a: Point,b: Point) = hypot(a.x-b.x,a.y-b.y)
    fun segmentDistance(p: Point,a: Point,b: Point): Float {
        val dx=b.x-a.x; val dy=b.y-a.y; val l=dx*dx+dy*dy
        val t=if(l==0f) 0f else (((p.x-a.x)*dx+(p.y-a.y)*dy)/l).coerceIn(0f,1f)
        return distance(p, Point(a.x+t*dx,a.y+t*dy))
    }
}
object SequenceLabel {
    fun label(number: Int): String = when(number) { in 1..20 -> (0x2460+number-1).toChar().toString(); in 21..35 -> (0x3251+number-21).toChar().toString(); in 36..50 -> (0x32B1+number-36).toChar().toString(); else -> "($number)" }
}
enum class Tool { SELECT, PEN, HIGHLIGHT, ARROW, RECT, OVAL, LINE, MOSAIC, BLUR, ERASER, NUMBER }
enum class TextStyle { PLAIN, OUTLINE, LABEL, BUBBLE }
sealed interface Mark
data class Stroke(val tool: Tool, val points: List<Point>, val color: Int, val width: Float): Mark
data class TextMark(val id: Long, val text: String, val center: Point, val size: Float, val color: Int, val style: TextStyle, val scale: Float=1f, val rotation: Float=0f): Mark
