package com.photomark.app

import android.graphics.*
import android.content.Intent
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RendererDeviceTest {
    private fun photo(): Bitmap=Bitmap.createBitmap(400,300,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
    @Test fun exportKeepsOriginalDimensionsAndPaintsArrow() {
        val p=photo(); val out=Renderer.render(Document(p,listOf(Stroke(Tool.ARROW,listOf(Point(50f,100f),Point(300f,100f)),Color.RED,12f))))
        assertEquals(400,out.width); assertEquals(300,out.height); assertEquals(Color.RED,out.getPixel(150,100)); assertEquals(Color.WHITE,p.getPixel(150,100))
    }
    @Test fun highlighterPreservesBackground() {
        val out=Renderer.render(Document(photo(),listOf(Stroke(Tool.HIGHLIGHT,listOf(Point(50f,100f),Point(300f,100f)),Color.RED,20f))))
        assertTrue(Color.green(out.getPixel(150,100)) in 140..200)
    }
    @Test fun geometryHitTestsHollowShapeEdges() {
        val s=Stroke(Tool.RECT,listOf(Point(20f,20f),Point(200f,200f)),Color.RED,8f)
        assertTrue(Renderer.hitStroke(s,Point(20f,100f),2f)); assertFalse(Renderer.hitStroke(s,Point(100f,100f),2f))
    }
    @Test fun filtersChangeOnlyMaskedPixels() {
        val p=photo(); val canvas=Canvas(p); val paint=Paint().apply { color=Color.BLACK }
        for(x in 0..399 step 4) canvas.drawRect(x.toFloat(),0f,x+2f,300f,paint)
        for(t in listOf(Tool.MOSAIC,Tool.BLUR)) {
            val out=Renderer.render(Document(p,listOf(Stroke(t,listOf(Point(20f,100f),Point(350f,100f)),Color.RED,30f))))
            assertEquals(p.getPixel(102,50),out.getPixel(102,50)); assertNotEquals(p.getPixel(102,100),out.getPixel(102,100))
        }
    }
    @Test fun cropCancelApplyAndUndoAreTransactional() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val e=EditorView(instrumentation.targetContext,Document(photo(),listOf(TextMark(1,"A",Point(120f,100f),40f,Color.RED,TextStyle.OUTLINE))))
            e.layout(0,0,800,600); e.beginCropWith(Renderer.render(e.document)); e.setRatio(1f); e.endCrop(false)
            assertEquals(400,e.document.photo.width); assertEquals(1,e.document.marks.size)
            e.beginCropWith(Renderer.render(e.document)); e.setRatio(1f); e.endCrop(true)
            assertEquals(300,e.document.photo.width); assertEquals(300,e.document.photo.height); assertTrue(e.document.marks.isEmpty())
            e.undo(); assertEquals(400,e.document.photo.width); assertEquals(1,e.document.marks.size)
        }
    }
    @Test fun privateSessionRoundTripsTextAndStrokes() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=java.io.File(context.cacheDir,"test-session")
        val d=Document(photo(),listOf(TextMark(42,"工作說明",Point(100f,150f),54f,Color.RED,TextStyle.BUBBLE,1.5f,45f),Stroke(Tool.MOSAIC,listOf(Point(10f,10f),Point(20f,20f)),Color.RED,14f)),8)
        try { SessionStore.save(dir,d); val restored=SessionStore.load(dir); assertEquals(d.marks,restored.marks); assertEquals(8,restored.nextNumber); assertEquals(400,restored.photo.width) } finally { dir.deleteRecursively() }
    }
    @Test fun gesturesCommitOnceAndEraserUndoRestoresStroke() {
        val i=InstrumentationRegistry.getInstrumentation()
        i.runOnMainSync {
            val e=EditorView(i.targetContext,Document(photo())); e.layout(0,0,800,600); e.tool=Tool.PEN
            fun event(action: Int,x: Float,y: Float,time: Long) { val event=MotionEvent.obtain(1000,time,action,x,y,0); e.onTouchEvent(event); event.recycle() }
            event(MotionEvent.ACTION_DOWN,100f,200f,1000); event(MotionEvent.ACTION_MOVE,600f,200f,1100); event(MotionEvent.ACTION_UP,600f,200f,1200)
            assertEquals(1,e.document.marks.size); val stroke=e.document.marks.single() as Stroke; assertEquals(50f,stroke.points.first().x,0.01f)
            e.tool=Tool.ERASER; event(MotionEvent.ACTION_DOWN,300f,200f,2000); event(MotionEvent.ACTION_UP,300f,200f,2100)
            assertTrue(e.document.marks.isEmpty()); e.undo(); assertEquals(1,e.document.marks.size); e.undo(); assertTrue(e.document.marks.isEmpty()); e.redo(); assertEquals(1,e.document.marks.size)
        }
    }
    @Test fun numberTapsAndUndoMaintainSequence() {
        val i=InstrumentationRegistry.getInstrumentation()
        i.runOnMainSync {
            val e=EditorView(i.targetContext,Document(photo())); e.layout(0,0,800,600); e.tool=Tool.NUMBER
            repeat(2) { n-> for(action in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) { val event=MotionEvent.obtain(1000,1000L+n*500,action,200f+n*100,200f,0); e.onTouchEvent(event); event.recycle() } }
            assertEquals(listOf("①","②"),e.document.marks.filterIsInstance<TextMark>().map { it.text }); assertEquals(3,e.document.nextNumber)
            e.undo(); assertEquals(2,e.document.nextNumber); e.redo(); assertEquals(3,e.document.nextNumber)
        }
    }
    @Test fun allTextStylesRenderWithoutChangingSource() {
        for(style in TextStyle.values()) {
            val p=photo(); val out=Renderer.render(Document(p,listOf(TextMark(1,"說明",Point(180f,130f),50f,Color.RED,style,1.2f,20f))))
            val pixels=IntArray(out.width*out.height); out.getPixels(pixels,0,out.width,0,0,out.width,out.height)
            assertTrue(pixels.any { it!=Color.WHITE }); assertEquals(Color.WHITE,p.getPixel(180,130))
        }
    }

    @Test fun imageDecoderNormalizesCameraExifRotation() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=java.io.File(context.cacheDir,"orientation-test.jpg")
        try {
            file.outputStream().use { photo().compress(Bitmap.CompressFormat.JPEG,95,it) }
            android.media.ExifInterface(file).apply { setAttribute(android.media.ExifInterface.TAG_ORIENTATION,"6"); saveAttributes() }
            val decoded=ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder,_,_-> decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE }
            assertEquals(300,decoded.width); assertEquals(400,decoded.height)
        } finally { file.delete() }
    }

    private fun touch(e: EditorView,action: Int,points: List<Point>,time: Long) {
        val properties=Array(points.size) { index-> MotionEvent.PointerProperties().apply { id=index; toolType=MotionEvent.TOOL_TYPE_FINGER } }
        val coordinates=Array(points.size) { index-> MotionEvent.PointerCoords().apply { x=points[index].x; y=points[index].y; pressure=1f; size=1f } }
        val event=MotionEvent.obtain(1000,time,action,points.size,properties,coordinates,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
        e.onTouchEvent(event); event.recycle()
    }
    @Test fun textTwoFingerGestureScalesRotatesAndUndoes() {
        val i=InstrumentationRegistry.getInstrumentation()
        i.runOnMainSync {
            val original=TextMark(1,"說明",Point(100f,100f),40f,Color.RED,TextStyle.OUTLINE)
            val e=EditorView(i.targetContext,Document(photo(),listOf(original))); e.layout(0,0,800,600); e.tool=Tool.SELECT
            touch(e,MotionEvent.ACTION_DOWN,listOf(Point(200f,200f)),1000)
            touch(e,MotionEvent.ACTION_POINTER_DOWN or (1 shl 8),listOf(Point(180f,200f),Point(220f,200f)),1050)
            touch(e,MotionEvent.ACTION_MOVE,listOf(Point(200f,160f),Point(200f,240f)),1100)
            touch(e,MotionEvent.ACTION_POINTER_UP or (1 shl 8),listOf(Point(200f,160f),Point(200f,240f)),1150)
            touch(e,MotionEvent.ACTION_UP,listOf(Point(200f,160f)),1200)
            val result=e.document.marks.single() as TextMark
            assertEquals(2f,result.scale,0.01f); assertEquals(90f,result.rotation,0.01f); assertEquals(original.center,result.center)
            e.undo(); assertEquals(original,e.document.marks.single()); assertFalse(e.history.canUndo)
        }
    }
    @Test fun viewportPinchDoesNotLeaveAccidentalPenStroke() {
        val i=InstrumentationRegistry.getInstrumentation()
        i.runOnMainSync {
            val e=EditorView(i.targetContext,Document(photo())); e.layout(0,0,800,600); e.tool=Tool.PEN
            touch(e,MotionEvent.ACTION_DOWN,listOf(Point(200f,200f)),1000)
            touch(e,MotionEvent.ACTION_POINTER_DOWN or (1 shl 8),listOf(Point(180f,200f),Point(220f,200f)),1050)
            touch(e,MotionEvent.ACTION_MOVE,listOf(Point(150f,200f),Point(250f,200f)),1100)
            touch(e,MotionEvent.ACTION_POINTER_UP or (1 shl 8),listOf(Point(150f,200f),Point(250f,200f)),1150)
            touch(e,MotionEvent.ACTION_UP,listOf(Point(150f,200f)),1200)
            assertTrue(e.scale>2f); assertTrue(e.document.marks.isEmpty()); assertFalse(e.history.canUndo)
        }
    }

    @Test fun doubleTapOnTextRequestsEditorWithoutMutatingDocument() {
        val i=InstrumentationRegistry.getInstrumentation()
        i.runOnMainSync {
            val original=TextMark(9,"內容",Point(100f,100f),40f,Color.RED,TextStyle.OUTLINE)
            val e=EditorView(i.targetContext,Document(photo(),listOf(original))); e.layout(0,0,800,600); e.tool=Tool.SELECT
            var requested: TextMark?=null; e.editText={ requested=it }
            touch(e,MotionEvent.ACTION_DOWN,listOf(Point(200f,200f)),1000); touch(e,MotionEvent.ACTION_UP,listOf(Point(200f,200f)),1040)
            touch(e,MotionEvent.ACTION_DOWN,listOf(Point(200f,200f)),1180); touch(e,MotionEvent.ACTION_UP,listOf(Point(200f,200f)),1220)
            assertEquals(original,requested); assertEquals(listOf(original),e.document.marks); assertFalse(e.history.canUndo)
        }
    }

}
