package com.photomark.app

import android.graphics.*
import kotlin.math.*

data class Document(val photo: Bitmap, val marks: List<Mark> = emptyList(), val nextNumber: Int=1)

object Renderer {
    private val filterCache = java.util.WeakHashMap<Bitmap, MutableMap<Tool,Bitmap>>()
    fun path(s: Stroke): Path {
        val p=Path(); if(s.points.isEmpty()) return p
        val a=s.points.first(); val b=s.points.last()
        val r=RectF(min(a.x,b.x),min(a.y,b.y),max(a.x,b.x),max(a.y,b.y))
        when(s.tool) {
            Tool.RECT -> p.addRect(r,Path.Direction.CW)
            Tool.OVAL -> p.addOval(r,Path.Direction.CW)
            Tool.ARROW -> {
                p.moveTo(a.x,a.y); p.lineTo(b.x,b.y)
                val angle=atan2(b.y-a.y,b.x-a.x); val length=max(s.width*4,Geometry.distance(a,b)*0.16f).coerceAtMost(Geometry.distance(a,b)*0.45f)
                for(d in listOf(-0.55,0.55)) { p.moveTo(b.x,b.y); p.lineTo(b.x-length*cos(angle+d).toFloat(),b.y-length*sin(angle+d).toFloat()) }
            }
            Tool.LINE -> { p.moveTo(a.x,a.y); p.lineTo(b.x,b.y) }
            else -> { p.moveTo(a.x,a.y); s.points.drop(1).forEach { p.lineTo(it.x,it.y) }; if(s.points.size==1) p.lineTo(a.x+0.01f,a.y) }
        }; return p
    }
    fun textBounds(t: TextMark): RectF {
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=t.size; typeface=Typeface.DEFAULT_BOLD }
        val lines=t.text.lines(); val pad=t.size*0.26f
        val w=(lines.maxOfOrNull { p.measureText(it) } ?: 0f)+pad*2
        val h=lines.size*t.size*1.25f+pad*2
        return RectF(-w/2,-h/2,w/2,h/2)
    }
    fun drawText(c: Canvas,t: TextMark) {
        c.save(); c.translate(t.center.x,t.center.y); c.rotate(t.rotation); c.scale(t.scale,t.scale)
        val rect=textBounds(t); val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=t.size; typeface=Typeface.DEFAULT_BOLD }
        val dark=Color.luminance(t.color)>0.48f
        val backing=if(dark) Color.rgb(20,24,30) else Color.WHITE
        if(t.style==TextStyle.LABEL || t.style==TextStyle.BUBBLE) {
            p.color=t.color; c.drawRoundRect(rect,t.size*0.2f,t.size*0.2f,p)
            if(t.style==TextStyle.BUBBLE) { val tail=Path(); tail.moveTo(rect.left+t.size*0.4f,rect.bottom-1); tail.lineTo(rect.left+t.size*0.3f,rect.bottom+t.size*0.45f); tail.lineTo(rect.left+t.size*0.95f,rect.bottom-1); tail.close(); c.drawPath(tail,p) }
        }
        var y=rect.top+t.size*0.26f-p.fontMetrics.top
        for(line in t.text.lines()) {
            if(t.style==TextStyle.OUTLINE) { p.style=Paint.Style.STROKE; p.strokeWidth=t.size*0.13f; p.strokeJoin=Paint.Join.ROUND; p.color=backing; c.drawText(line,rect.left+t.size*0.26f,y,p) }
            p.style=Paint.Style.FILL; p.color=if(t.style==TextStyle.LABEL || t.style==TextStyle.BUBBLE) backing else t.color
            c.drawText(line,rect.left+t.size*0.26f,y,p); y+=t.size*1.25f
        }; c.restore()
    }
    @Synchronized fun filtered(photo: Bitmap, tool: Tool): Bitmap {
        val cache=filterCache.getOrPut(photo) { mutableMapOf() }; cache[tool]?.let { return it }
        val factor=if(tool==Tool.MOSAIC) (max(photo.width,photo.height)/100f).coerceAtLeast(1f) else (max(photo.width,photo.height)/1200f).coerceAtLeast(1f)
        val small=Bitmap.createScaledBitmap(photo,max(1,(photo.width/factor).toInt()),max(1,(photo.height/factor).toInt()),true)
        val result=if(tool==Tool.MOSAIC) small else gaussian(small)
        cache[tool]=result; return result
    }
    // Separable Gaussian convolution, performed on a bounded preview then sampled into source coordinates.
    private fun gaussian(b: Bitmap): Bitmap {
        val w=b.width; val h=b.height; val src=IntArray(w*h); b.getPixels(src,0,w,0,0,w,h)
        val tmp=IntArray(src.size); val out=IntArray(src.size); val radius=8; val sigma=4.0
        val weights=FloatArray(radius*2+1) { exp(-((it-radius)*(it-radius))/(2*sigma*sigma)).toFloat() }; val total=weights.sum(); weights.indices.forEach { weights[it]/=total }
        fun pass(input: IntArray,output: IntArray,horizontal: Boolean) {
            for(y in 0 until h) for(x in 0 until w) { var r=0f; var g=0f; var blue=0f
                for(k in -radius..radius) { val xx=if(horizontal) (x+k).coerceIn(0,w-1) else x; val yy=if(horizontal) y else (y+k).coerceIn(0,h-1); val v=input[yy*w+xx]; val f=weights[k+radius]; r+=Color.red(v)*f; g+=Color.green(v)*f; blue+=Color.blue(v)*f }
                output[y*w+x]=Color.rgb(r.toInt(),g.toInt(),blue.toInt())
            }
        }; pass(src,tmp,true); pass(tmp,out,false)
        return Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
    }
    fun draw(c: Canvas,d: Document,marks: List<Mark> = d.marks) {
        c.drawBitmap(d.photo,0f,0f,null)
        marks.forEach { m -> when(m) {
            is TextMark -> drawText(c,m)
            is Stroke -> {
                val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=m.color; strokeWidth=m.width; style=Paint.Style.STROKE; strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND; if(m.tool==Tool.HIGHLIGHT) alpha=90 }
                val path=path(m)
                if(m.tool==Tool.MOSAIC || m.tool==Tool.BLUR) {
                    val mask=Path(); p.getFillPath(path,mask); c.save(); c.clipPath(mask)
                    val texture=filtered(d.photo,m.tool)
                    c.drawBitmap(texture,null,RectF(0f,0f,d.photo.width.toFloat(),d.photo.height.toFloat()),Paint().apply { isFilterBitmap=m.tool==Tool.BLUR }); c.restore()
                } else c.drawPath(path,p)
            }
        } }
    }
    fun render(d: Document): Bitmap { val result=Bitmap.createBitmap(d.photo.width,d.photo.height,Bitmap.Config.ARGB_8888); draw(Canvas(result),d); return result }
    fun hitStroke(s: Stroke,p: Point,tolerance: Float): Boolean {
        val paint=Paint().apply { style=Paint.Style.STROKE; strokeWidth=s.width+tolerance*2; strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
        val fill=Path(); paint.getFillPath(path(s),fill); val bounds=RectF(); fill.computeBounds(bounds,true)
        val region=Region(); region.setPath(fill,Region(floor(bounds.left).toInt()-1,floor(bounds.top).toInt()-1,ceil(bounds.right).toInt()+1,ceil(bounds.bottom).toInt()+1)); return region.contains(p.x.toInt(),p.y.toInt())
    }
}
