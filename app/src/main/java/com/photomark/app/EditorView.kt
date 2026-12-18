package com.photomark.app

import android.content.Context
import android.graphics.*
import android.view.*
import kotlin.math.*

class EditorView(context: Context, initial: Document): View(context) {
    val history=History(initial)
    var tool=Tool.SELECT
    var ink=Color.RED
    var brush=max(3f,max(initial.photo.width,initial.photo.height)*0.009f)
    var textSize=max(28f,max(initial.photo.width,initial.photo.height)*0.055f)
    var textStyle=TextStyle.OUTLINE
    var selected: Long?=null
    var changed: ()->Unit={}
    var editText: (TextMark)->Unit={}
    var scale=1f; private set
    private var ox=0f; private var oy=0f
    private var fitted=false
    private var points=mutableListOf<Point>()
    private var working: Document?=null
    private var startText: TextMark?=null
    private var start=Point(0f,0f)
    private var pinchCenter=Point(0f,0f)
    private var pinchDistance=1f; private var pinchAngle=0f; private var pinchScale=1f
    private var pinchOffset=Point(0f,0f)
    private var pinching=false; private var multiUsed=false
    private var lastTap=0L; private var lastId: Long?=null
    var cropPhoto: Bitmap?=null; private set
    var crop=Box(0f,0f,1f,1f); private set
    private var cropStart=crop
    private var cropHandle=-1
    private var ratio=0f
    val document get()=history.current
    private val activePhoto get()=cropPhoto?:document.photo
    init { setLayerType(LAYER_TYPE_SOFTWARE,null); contentDescription="照片標記畫布；雙指縮放與平移"; isFocusable=true }
    private fun point(e: MotionEvent,index: Int=0)=Geometry.imagePoint(Point(e.getX(index),e.getY(index)),scale,Point(ox,oy))
    fun resetView() { if(width<=0 || height<=0) { fitted=false; return }; val b=activePhoto; scale=min(width.toFloat()/b.width,height.toFloat()/b.height); ox=(width-b.width*scale)/2; oy=(height-b.height*scale)/2; fitted=true; invalidate() }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) { resetView() }
    fun commit(d: Document) { history.commit(d); selected=null; working=null; invalidate(); changed() }
    fun undo() { history.undo(); selected=null; working=null; resetView(); changed() }
    fun redo() { history.redo(); selected=null; working=null; resetView(); changed() }
    fun viewportCenter() = Geometry.imagePoint(Point(width/2f,height/2f),scale,Point(ox,oy)).let { Point(it.x.coerceIn(0f,document.photo.width.toFloat()),it.y.coerceIn(0f,document.photo.height.toFloat())) }
    fun beginCropWith(preview: Bitmap) { cropPhoto=preview; ratio=0f; crop=Geometry.cropBox(activePhoto.width.toFloat(),activePhoto.height.toFloat(),ratio); selected=null; resetView() }
    fun setRatio(r: Float) { ratio=r; crop=Geometry.cropBox(activePhoto.width.toFloat(),activePhoto.height.toFloat(),r); invalidate() }
    fun transformCrop(degrees: Float=0f,flipX: Boolean=false,flipY: Boolean=false) {
        val b=cropPhoto?:return; val m=Matrix(); m.postScale(if(flipX) -1f else 1f,if(flipY) -1f else 1f); m.postRotate(degrees)
        cropPhoto=Bitmap.createBitmap(b,0,0,b.width,b.height,m,true); setRatio(ratio); resetView()
    }
    fun endCrop(apply: Boolean) {
        val b=cropPhoto?:return
        if(apply) { val x=crop.left.roundToInt().coerceIn(0,b.width-1); val y=crop.top.roundToInt().coerceIn(0,b.height-1); val w=crop.width.roundToInt().coerceIn(1,b.width-x); val h=crop.height.roundToInt().coerceIn(1,b.height-y)
            commit(Document(Bitmap.createBitmap(b,x,y,w,h),nextNumber=document.nextNumber)) }
        cropPhoto=null; resetView(); changed()
    }
    fun selectedText()=document.marks.filterIsInstance<TextMark>().find { it.id==selected }
    private fun hitText(p: Point)=document.marks.filterIsInstance<TextMark>().asReversed().firstOrNull { t -> val local=Geometry.localPoint(p,t.center,t.scale,t.rotation); Renderer.textBounds(t).apply { inset(-12/scale,-12/scale) }.contains(local.x,local.y) }
    fun replaceText(t: TextMark) { commit(document.copy(marks=document.marks.map { if(it is TextMark && it.id==t.id) t else it })); selected=t.id; invalidate() }
    fun deleteSelected() { val id=selected?:return; commit(document.copy(marks=document.marks.filterNot { it is TextMark && it.id==id })) }
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(8,10,13)); if(!fitted) resetView(); if(!fitted) return
        canvas.save(); canvas.translate(ox,oy); canvas.scale(scale,scale)
        val b=activePhoto; canvas.clipRect(0f,0f,b.width.toFloat(),b.height.toFloat())
        if(cropPhoto!=null) {
            canvas.drawBitmap(b,0f,0f,null)
            val p=Paint().apply { color=0x99000000.toInt() }
            canvas.drawRect(0f,0f,b.width.toFloat(),crop.top,p); canvas.drawRect(0f,crop.bottom,b.width.toFloat(),b.height.toFloat(),p); canvas.drawRect(0f,crop.top,crop.left,crop.bottom,p); canvas.drawRect(crop.right,crop.top,b.width.toFloat(),crop.bottom,p)
            p.color=Color.WHITE; p.strokeWidth=2*resources.displayMetrics.density/scale; p.style=Paint.Style.STROKE
            canvas.drawRect(crop.left,crop.top,crop.right,crop.bottom,p)
            for(i in 1..2) { canvas.drawLine(crop.left+crop.width*i/3,crop.top,crop.left+crop.width*i/3,crop.bottom,p); canvas.drawLine(crop.left,crop.top+crop.height*i/3,crop.right,crop.top+crop.height*i/3,p) }
            p.style=Paint.Style.FILL; for(pt in corners()) canvas.drawCircle(pt.x,pt.y,7*resources.displayMetrics.density/scale,p)
        } else {
            val d=working?:document
            if(points.isNotEmpty()) {
                val stroke=Stroke(tool,points,ink,brush)
                // Re-render with the provisional stroke to keep export and live shape geometry identical.
                Renderer.draw(canvas,d,d.marks+stroke)
            } else Renderer.draw(canvas,d)
            val t=d.marks.filterIsInstance<TextMark>().find { it.id==selected }
            if(t!=null) { canvas.save(); canvas.translate(t.center.x,t.center.y); canvas.rotate(t.rotation); canvas.scale(t.scale,t.scale)
                val p=Paint().apply { color=Color.rgb(101,216,196); style=Paint.Style.STROKE; strokeWidth=2/(scale*t.scale); pathEffect=DashPathEffect(floatArrayOf(8/scale,5/scale),0f) }
                canvas.drawRect(Renderer.textBounds(t).apply { inset(-5/scale,-5/scale) },p); canvas.restore() }
        }; canvas.restore()
    }
    private fun corners()=listOf(Point(crop.left,crop.top),Point(crop.right,crop.top),Point(crop.right,crop.bottom),Point(crop.left,crop.bottom))
    private fun erase(p: Point) {
        val d=working?:document
        val remaining=d.marks.filterNot { it is Stroke && Renderer.hitStroke(it,p,12/scale) }
        working=d.copy(marks=remaining); invalidate()
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                multiUsed=false; pinching=false; start=point(e); points.clear(); working=null; startText=null
                if(cropPhoto!=null) { cropStart=crop; cropHandle=corners().indexOfFirst { Geometry.distance(it,start)<30*resources.displayMetrics.density/scale }; if(cropHandle<0 && crop.contains(start)) cropHandle=4; return true }
                if(tool==Tool.SELECT) {
                    val t=hitText(start); selected=t?.id; startText=t
                    if(t!=null && e.eventTime-lastTap<320 && lastId==t.id) { editText(t); startText=null }
                    lastTap=e.eventTime; lastId=t?.id; changed(); invalidate()
                } else if(tool==Tool.ERASER) erase(start)
                else if(tool!=Tool.NUMBER) points.add(start)
            }
            MotionEvent.ACTION_POINTER_DOWN -> if(e.pointerCount==2) {
                multiUsed=true; pinching=true; points.clear()
                if(tool==Tool.ERASER) working=null
                val a=Point(e.getX(0),e.getY(0)); val b=Point(e.getX(1),e.getY(1))
                pinchCenter=Point((a.x+b.x)/2,(a.y+b.y)/2); pinchDistance=Geometry.distance(a,b).coerceAtLeast(1f); pinchAngle=atan2(b.y-a.y,b.x-a.x); pinchScale=scale; pinchOffset=Point(ox,oy)
                startText=if(tool==Tool.SELECT && cropPhoto==null) (working?:document).marks.filterIsInstance<TextMark>().find { it.id==selected } else null
            }
            MotionEvent.ACTION_MOVE -> {
                if(pinching && e.pointerCount>=2) {
                    val a=Point(e.getX(0),e.getY(0)); val b=Point(e.getX(1),e.getY(1)); val center=Point((a.x+b.x)/2,(a.y+b.y)/2)
                    val factor=Geometry.distance(a,b)/pinchDistance
                    val t=startText
                    if(t!=null) {
                        val angle=(atan2(b.y-a.y,b.x-a.x)-pinchAngle)*180f/PI.toFloat()
                        val next=t.copy(center=Point(t.center.x+(center.x-pinchCenter.x)/scale,t.center.y+(center.y-pinchCenter.y)/scale),scale=(t.scale*factor).coerceIn(0.1f,20f),rotation=t.rotation+angle)
                        working=document.copy(marks=document.marks.map { if(it is TextMark && it.id==t.id) next else it })
                    } else {
                        val fit=min(width.toFloat()/activePhoto.width,height.toFloat()/activePhoto.height)
                        scale=(pinchScale*factor).coerceIn(fit*0.5f,fit*15)
                        ox=center.x-(pinchCenter.x-pinchOffset.x)*scale/pinchScale; oy=center.y-(pinchCenter.y-pinchOffset.y)*scale/pinchScale
                    }; invalidate()
                } else if(!multiUsed) {
                    val p=point(e)
                    if(cropPhoto!=null) updateCrop(p)
                    else if(tool==Tool.SELECT) {
                        startText?.let { t -> working=document.copy(marks=document.marks.map { if(it is TextMark && it.id==t.id) t.copy(center=Point(t.center.x+p.x-start.x,t.center.y+p.y-start.y)) else it }); invalidate() }
                    } else if(tool==Tool.ERASER) {
                        // Interpolate motion so fast swipes do not skip thin strokes.
                        val steps=max(1,(Geometry.distance(start,p)/(8/scale)).toInt()).coerceAtMost(200)
                        for(i in 1..steps) erase(Point(start.x+(p.x-start.x)*i/steps,start.y+(p.y-start.y)*i/steps)); start=p
                    } else if(tool!=Tool.NUMBER) { points.add(p); invalidate() }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> { pinching=false }
            MotionEvent.ACTION_UP -> {
                if(cropPhoto==null) {
                    val w=working
                    if(w!=null) { val id=selected; history.commit(w); selected=id; working=null; changed() }
                    else if(!multiUsed && tool==Tool.NUMBER && Geometry.distance(start,point(e))<20/scale) {
                        val p=point(e); if(p.x in 0f..document.photo.width.toFloat() && p.y in 0f..document.photo.height.toFloat()) {
                            val t=TextMark(System.nanoTime(),SequenceLabel.label(document.nextNumber),p,textSize,ink,textStyle)
                            commit(document.copy(marks=document.marks+t,nextNumber=document.nextNumber+1))
                        }
                    } else if(!multiUsed && points.isNotEmpty()) commit(document.copy(marks=document.marks+Stroke(tool,points.toList(),ink,brush)))
                }; points.clear(); working=null; startText=null; pinching=false; invalidate(); performClick()
            }
            MotionEvent.ACTION_CANCEL -> { points.clear(); working=null; startText=null; pinching=false; invalidate() }
        }; return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    private fun updateCrop(p: Point) {
        val w=activePhoto.width.toFloat(); val h=activePhoto.height.toFloat(); val dx=p.x-start.x; val dy=p.y-start.y
        if(cropHandle==4) { val x=dx.coerceIn(-cropStart.left,w-cropStart.right); val y=dy.coerceIn(-cropStart.top,h-cropStart.bottom); crop=Box(cropStart.left+x,cropStart.top+y,cropStart.right+x,cropStart.bottom+y) }
        else if(cropHandle in 0..3) {
            val opposite=listOf(Point(cropStart.right,cropStart.bottom),Point(cropStart.left,cropStart.bottom),Point(cropStart.left,cropStart.top),Point(cropStart.right,cropStart.top))[cropHandle]
            val sx=if(cropHandle==0 || cropHandle==3) -1 else 1; val sy=if(cropHandle<2) -1 else 1
            val maxW=if(sx<0) opposite.x else w-opposite.x; val maxH=if(sy<0) opposite.y else h-opposite.y
            var cw=((p.x-opposite.x)*sx).coerceIn(min(16f,maxW),maxW); var ch=((p.y-opposite.y)*sy).coerceIn(min(16f,maxH),maxH)
            if(ratio>0) { cw=min(max(cw,ch*ratio),min(maxW,maxH*ratio)); ch=cw/ratio }
            crop=Box(min(opposite.x,opposite.x+sx*cw),min(opposite.y,opposite.y+sy*ch),max(opposite.x,opposite.x+sx*cw),max(opposite.y,opposite.y+sy*ch))
        }; invalidate()
    }
}
