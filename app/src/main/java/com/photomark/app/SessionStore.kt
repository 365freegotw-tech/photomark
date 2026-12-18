package com.photomark.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Private, offline recovery of the current document. No photo or metadata is uploaded. */
object SessionStore {
    @Synchronized fun save(dir: File,d: Document) {
        dir.mkdirs()
        val image=File(dir,"photo.tmp")
        image.outputStream().use { check(d.photo.compress(Bitmap.CompressFormat.PNG,100,it)) }
        check(image.renameTo(File(dir,"photo.png")))
        val marks=JSONArray()
        d.marks.forEach { m -> val j=JSONObject()
            when(m) {
                is Stroke -> { j.put("kind","stroke"); j.put("tool",m.tool.name); j.put("color",m.color); j.put("width",m.width); j.put("points",JSONArray().apply { m.points.forEach { put(JSONArray().put(it.x).put(it.y)) } }) }
                is TextMark -> { j.put("kind","text"); j.put("id",m.id); j.put("text",m.text); j.put("x",m.center.x); j.put("y",m.center.y); j.put("size",m.size); j.put("color",m.color); j.put("style",m.style.name); j.put("scale",m.scale); j.put("rotation",m.rotation) }
            }; marks.put(j)
        }
        val temp=File(dir,"document.tmp"); temp.writeText(JSONObject().put("next",d.nextNumber).put("marks",marks).toString()); check(temp.renameTo(File(dir,"document.json")))
    }
    @Synchronized fun load(dir: File): Document {
        val photo=BitmapFactory.decodeFile(File(dir,"photo.png").absolutePath)?:error("無法讀取照片")
        val json=JSONObject(File(dir,"document.json").readText()); val marks=json.getJSONArray("marks")
        return Document(photo,(0 until marks.length()).map { index-> val j=marks.getJSONObject(index)
            if(j.getString("kind")=="stroke") {
                val points=j.getJSONArray("points")
                Stroke(Tool.valueOf(j.getString("tool")),(0 until points.length()).map { val a=points.getJSONArray(it); Point(a.getDouble(0).toFloat(),a.getDouble(1).toFloat()) },j.getInt("color"),j.getDouble("width").toFloat())
            } else TextMark(j.getLong("id"),j.getString("text"),Point(j.getDouble("x").toFloat(),j.getDouble("y").toFloat()),j.getDouble("size").toFloat(),j.getInt("color"),TextStyle.valueOf(j.getString("style")),j.getDouble("scale").toFloat(),j.getDouble("rotation").toFloat())
        },json.getInt("next"))
    }
}
