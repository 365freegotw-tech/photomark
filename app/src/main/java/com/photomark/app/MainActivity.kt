package com.photomark.app

import android.app.*
import android.os.Bundle
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.net.Uri
import android.provider.MediaStore
import android.view.*
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity: Activity() {
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var options: LinearLayout
    private lateinit var hint: TextView
    private var editor: EditorView?=null
    private var cameraUri: Uri?=null
    private var category=0
    private var busy=false
    private var undoButton: Button?=null
    private var redoButton: Button?=null
    private var cropMode=false
    private val accent=Color.rgb(101,216,196)
    private var activeButtons=mutableMapOf<Tool,Button>()
    private val categoryTabs=mutableListOf<Button>()
    private val palette=listOf("紅" to Color.rgb(255,61,71),"黃" to Color.rgb(255,221,64),"白" to Color.WHITE,"黑" to Color.BLACK,"藍" to Color.rgb(59,145,255),"綠" to Color.rgb(43,212,116))
    private fun dp(v: Int)=(v*resources.displayMetrics.density).toInt()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor=Color.rgb(16,19,24); window.navigationBarColor=Color.rgb(16,19,24)
        cameraUri=state?.getString("camera")?.let(Uri::parse)
        showHome()
        if(state==null) handleIntent(intent)
        // App-private session files restore edits after the system reclaims this activity.
        if(state?.getBoolean("session")==true) restoreSession()
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); cameraUri?.let { out.putString("camera",it.toString()) }; out.putBoolean("session",editor!=null) }
    override fun onStop() { super.onStop(); if(!isChangingConfigurations && !busy) editor?.let { val snapshot=it.document; Thread { saveSession(snapshot) }.start() } }
    override fun onConfigurationChanged(config: Configuration) { super.onConfigurationChanged(config); editor?.post { editor?.resetView() } }
    override fun onNewIntent(next: Intent) { super.onNewIntent(next); if(busy) { toast("請稍候再開啟照片"); return }; if(editor!=null) AlertDialog.Builder(this).setTitle("開啟另一張照片？").setMessage("目前編輯若未存檔，將不會保留。").setNegativeButton("取消",null).setPositiveButton("開啟") { _,_-> setIntent(next); handleIntent(next) }.show() else { setIntent(next); handleIntent(next) } }
    private fun handleIntent(i: Intent) {
        val uri=when(i.action) {
            Intent.ACTION_SEND -> i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?:i.clipData?.getItemAt(0)?.uri
            Intent.ACTION_EDIT -> i.data
            else -> null
        }; if(uri!=null) load(uri)
    }
    private fun base() {
        root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(16,19,24)); fitsSystemWindows=true }
        setContentView(root)
    }
    private fun label(text: String,size: Float=14f)=TextView(this).apply { this.text=text; textSize=size; setTextColor(Color.rgb(226,232,239)); gravity=Gravity.CENTER_VERTICAL; setPadding(dp(12),dp(5),dp(12),dp(5)) }
    private fun button(text: String, action: ()->Unit)=Button(this).apply { this.text=text; textSize=13f; isAllCaps=false; minWidth=0; minimumWidth=0; minHeight=dp(48); minimumHeight=dp(48); setTextColor(Color.WHITE); setPadding(dp(8),0,dp(8),0); contentDescription=text; setOnClickListener { if(!busy) action() } }
    private fun row(parent: LinearLayout,scroll: Boolean=true): LinearLayout {
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        if(scroll) parent.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false; addView(line) },LinearLayout.LayoutParams(-1,-2)) else parent.addView(line,LinearLayout.LayoutParams(-1,-2))
        return line
    }
    private fun showHome() {
        editor=null; cropMode=false; base()
        val wrap=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER; setPadding(dp(28),dp(20),dp(28),dp(20)) }
        root.addView(wrap,LinearLayout.LayoutParams(-1,0,1f))
        wrap.addView(label("PhotoMark",34f)); wrap.addView(label("工作照片，清楚說明。",19f))
        wrap.addView(label("離線編輯 · 無廣告 · 無浮水印",14f).apply { setTextColor(accent) })
        wrap.addView(button("從相簿選照片") { pick() },LinearLayout.LayoutParams(-1,dp(64)).apply { topMargin=dp(30) })
        wrap.addView(button("直接拍照") { capture() },LinearLayout.LayoutParams(-1,dp(64)).apply { topMargin=dp(12) })
        root.addView(label("也可在相簿或通訊軟體分享照片至 PhotoMark。"))
    }
    private fun pick() { try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="image/*"; addCategory(Intent.CATEGORY_OPENABLE); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) },101) } catch(_: ActivityNotFoundException) { toast("找不到相簿應用程式") } }
    private fun capture() {
        val dir=File(cacheDir,"photos").apply { mkdirs() }
        val file=File(dir,"camera-${System.currentTimeMillis()}.jpg")
        cameraUri=FileProvider.getUriForFile(this,"$packageName.files",file)
        try { startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply { putExtra(MediaStore.EXTRA_OUTPUT,cameraUri); clipData=ClipData.newRawUri("照片",cameraUri); addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION) },102) }
        catch(_: ActivityNotFoundException) { cameraUri=null; toast("找不到相機應用程式") }
    }
    @Deprecated("System activity result callback")
    override fun onActivityResult(request: Int,result: Int,data: Intent?) {
        super.onActivityResult(request,result,data)
        if(result==RESULT_OK) { if(request==101) data?.data?.let { load(it) }; if(request==102) cameraUri?.let { load(it) } }
    }
    private fun load(uri: Uri) {
        task("正在讀取原圖…",{
            val image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,uri)) { decoder,_,_-> decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE; decoder.isMutableRequired=false }
            Document(image)
        }) { d -> showEditor(d) }
    }
    private fun showEditor(d: Document) {
        base(); cropMode=false
        val top=row(root,false)
        top.addView(button("返回") { leave() },LinearLayout.LayoutParams(0,-2,1f))
        undoButton=button("復原") { editor?.undo() }.also { top.addView(it,LinearLayout.LayoutParams(0,-2,1f)) }
        redoButton=button("重做") { editor?.redo() }.also { top.addView(it,LinearLayout.LayoutParams(0,-2,1f)) }
        top.addView(button("存檔") { export(false) },LinearLayout.LayoutParams(0,-2,1f)); top.addView(button("分享") { export(true) },LinearLayout.LayoutParams(0,-2,1f))
        hint=label("雙指縮放／平移 · 原圖 ${d.photo.width} × ${d.photo.height}",12f); root.addView(hint)
        editor=EditorView(this,d).apply { changed={ updateState() }; editText={ textDialog(it) } }
        root.addView(editor,LinearLayout.LayoutParams(-1,0,1f))
        body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }; root.addView(body)
        options=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        body.addView(options)
        val tabs=row(body,false); categoryTabs.clear()
        listOf("工具","文字","筆刷").forEachIndexed { n,s -> val tab=button(s) { if(cropMode) toast("請先套用或取消裁切") else { category=n; categoryTools() } }; categoryTabs.add(tab); tabs.addView(tab,LinearLayout.LayoutParams(0,-2,1f)) }
        categoryTools(); updateState()
    }
    private fun updateState() {
        val e=editor?:return
        undoButton?.isEnabled=!cropMode && e.history.canUndo; redoButton?.isEnabled=!cropMode && e.history.canRedo
        activeButtons.forEach { (t,b)-> b.setTextColor(if(t==e.tool) accent else Color.WHITE) }
        categoryTabs.forEachIndexed { index,b-> b.setTextColor(if(index==category) accent else Color.WHITE); b.isSelected=index==category }
        if(!cropMode) hint.text=when(e.tool) { Tool.SELECT -> "點選文字可移動 · 雙指縮放旋轉 · 雙擊修改"; Tool.NUMBER -> "點一下照片放序號 ${SequenceLabel.label(e.document.nextNumber)} · 雙指移動畫布"; Tool.ERASER -> "滑過筆畫或遮罩可整筆擦除 · 文字請選取後刪除"; else -> "單指標記 · 雙指縮放／平移 · 重設視角可回到全圖" }
    }
    private fun toolButton(line: LinearLayout,text: String,t: Tool) {
        val b=button(text) { val e=editor?:return@button; e.tool=t; if(t==Tool.BLUR || t==Tool.MOSAIC) task("正在準備遮罩…",{ Renderer.filtered(e.document.photo,t) }) { e.invalidate() }; if(t!=Tool.SELECT) e.selected=null; e.invalidate(); updateState() }; activeButtons[t]=b; line.addView(b)
    }
    private fun colors(parent: LinearLayout) {
        val line=row(parent)
        palette.forEach { (name,c)-> line.addView(button(name) { val e=editor?:return@button; e.ink=c; if(category==1) e.selectedText()?.let { e.replaceText(it.copy(color=c)) }; toast("已選$name 色") }.apply { setTextColor(if(c==Color.BLACK) Color.WHITE else c); if(c==Color.BLACK) text="黑色" }) }
    }
    private fun slider(parent: LinearLayout,title: String,initial: Int,range: IntRange,onChange: (Int)->Unit) {
        val line=row(parent,false); val text=label("$title $initial",12f); line.addView(text,LinearLayout.LayoutParams(dp(92),-2))
        val seek=SeekBar(this).apply { max=range.last-range.first; progress=initial.coerceIn(range)-range.first; contentDescription=title; minimumHeight=dp(48) }
        line.addView(seek,LinearLayout.LayoutParams(0,dp(48),1f))
        seek.setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar,p: Int,user: Boolean) { text.text="$title ${p+range.first}"; if(user) onChange(p+range.first) }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { if(title=="文字大小") editor?.let { e-> e.selectedText()?.let { e.replaceText(it.copy(size=e.textSize)) } } }
        })
    }
    private fun categoryTools() {
        val e=editor?:return; options.removeAllViews(); activeButtons.clear()
        val line=row(options)
        when(category) {
            0 -> {
                e.tool=Tool.SELECT
                line.addView(button("裁切／旋轉") { beginCrop() }); toolButton(line,"移動文字",Tool.SELECT); toolButton(line,"馬賽克",Tool.MOSAIC); toolButton(line,"高斯模糊",Tool.BLUR); line.addView(button("重設視角") { e.resetView() })
                slider(options,"遮罩粗細",e.brush.toInt(),4..maxOf(200,(maxOf(e.document.photo.width,e.document.photo.height)*0.08f).toInt())) { e.brush=it.toFloat() }
            }
            1 -> {
                e.tool=Tool.SELECT
                line.addView(button("新增文字") { textDialog(null) }); toolButton(line,"選取／移動",Tool.SELECT); toolButton(line,"序號標籤",Tool.NUMBER); line.addView(button("刪除文字") { if(e.selectedText()!=null) e.deleteSelected() else toast("請先點選文字") }); line.addView(button("重設視角") { e.selected=null; e.resetView() })
                val styles=row(options)
                listOf("純文字" to TextStyle.PLAIN,"外框描邊" to TextStyle.OUTLINE,"背景標籤" to TextStyle.LABEL,"對話氣泡" to TextStyle.BUBBLE).forEach { (s,t)-> styles.addView(button(s) { e.textStyle=t; e.selectedText()?.let { e.replaceText(it.copy(style=t)) }; toast("已選$s") }) }
                colors(options); slider(options,"文字大小",e.textSize.toInt(),18..maxOf(300,(maxOf(e.document.photo.width,e.document.photo.height)*0.15f).toInt())) { e.textSize=it.toFloat() }
            }
            else -> {
                e.tool=Tool.PEN; e.selected=null
                listOf("畫筆" to Tool.PEN,"螢光筆" to Tool.HIGHLIGHT,"箭頭" to Tool.ARROW,"方框" to Tool.RECT,"圓圈" to Tool.OVAL,"直線" to Tool.LINE,"橡皮擦" to Tool.ERASER).forEach { (s,t)-> toolButton(line,s,t) }
                line.addView(button("重設視角") { e.resetView() }); colors(options); slider(options,"筆刷粗細",e.brush.toInt(),2..maxOf(150,(maxOf(e.document.photo.width,e.document.photo.height)*0.08f).toInt())) { e.brush=it.toFloat() }
            }
        }; updateState()
    }
    private fun textDialog(existing: TextMark?) {
        val e=editor?:return
        val input=EditText(this).apply { setText(existing?.text?:""); hint="輸入標記文字"; maxLines=6; inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE; setPadding(dp(20),dp(12),dp(20),dp(12)); filters=arrayOf(android.text.InputFilter.LengthFilter(500)) }
        AlertDialog.Builder(this).setTitle(if(existing==null) "新增文字" else "修改文字").setView(input).setNegativeButton("取消",null).setPositiveButton("確定") { _,_->
            val text=input.text.toString().trim()
            if(text.isNotEmpty()) { if(existing!=null) e.replaceText(existing.copy(text=text)) else {
                val t=TextMark(System.nanoTime(),text,e.viewportCenter(),e.textSize,e.ink,e.textStyle)
                e.commit(e.document.copy(marks=e.document.marks+t)); e.selected=t.id; e.tool=Tool.SELECT; e.invalidate(); updateState()
            } } else toast("請輸入文字")
        }.show().also { input.requestFocus(); it.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE) }
    }
    private fun beginCrop() {
        val e=editor?:return
        task("正在準備裁切…",{ Renderer.render(e.document) }) { preview ->
            e.beginCropWith(preview); cropMode=true; options.removeAllViews(); activeButtons.clear()
            hint.text="拖曳四個角調整裁切框；拖曳框內移動。套用後標記會合併，可復原。"
            val ratios=row(options)
            listOf("自由" to 0f,"1:1" to 1f,"4:3" to 4f/3,"3:4" to 3f/4,"16:9" to 16f/9).forEach { (s,r)->ratios.addView(button(s) { e.setRatio(r) }) }
            val transforms=row(options)
            transforms.addView(button("左轉 90°") { cropTransform(-90f) }); transforms.addView(button("右轉 90°") { cropTransform(90f) }); transforms.addView(button("水平鏡像") { cropTransform(0f,true,false) }); transforms.addView(button("垂直鏡像") { cropTransform(0f,false,true) })
            val actions=row(options,false)
            actions.addView(button("取消") { e.endCrop(false); cropMode=false; categoryTools() },LinearLayout.LayoutParams(0,-2,1f))
            actions.addView(button("套用裁切") { try { e.endCrop(true); cropMode=false; categoryTools() } catch(_: OutOfMemoryError) { toast("記憶體不足，請取消後重試") } },LinearLayout.LayoutParams(0,-2,1f)); updateState()
        }
    }
    private fun cropTransform(degrees: Float,x: Boolean=false,y: Boolean=false) { try { editor?.transformCrop(degrees,x,y) } catch(_: OutOfMemoryError) { toast("記憶體不足，請取消後重試") } }
    private fun export(share: Boolean) {
        if(cropMode) { toast("請先套用或取消裁切"); return }
        val d=editor?.document?:return
        task(if(share) "正在準備原尺寸分享…" else "正在存入相簿…",{
            val bitmap=Renderer.render(d)
            try {
                if(share) {
                    val dir=File(cacheDir,"photos").apply { mkdirs() }; val file=File(dir,"PhotoMark-${stamp()}.png")
                    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                    FileProvider.getUriForFile(this,"$packageName.files",file)
                } else {
                    val values=ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME,"PhotoMark-${stamp()}.png"); put(MediaStore.Images.Media.MIME_TYPE,"image/png"); put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/PhotoMark/"); put(MediaStore.Images.Media.IS_PENDING,1) }
                    val uri=contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values)?:error("無法建立相簿檔案")
                    try { contentResolver.openOutputStream(uri)?.use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }?:error("無法寫入相簿"); contentResolver.update(uri,ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) },null,null) }
                    catch(t: Throwable) { contentResolver.delete(uri,null,null); throw t }; uri
                }
            } finally { bitmap.recycle() }
        }) { uri -> if(share) {
            try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type="image/png"; putExtra(Intent.EXTRA_STREAM,uri); clipData=ClipData.newRawUri("標記照片",uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) },"分享標記照片")) }
            catch(_: ActivityNotFoundException) { toast("找不到可分享的應用程式") }
        } else toast("已存至相簿 Pictures/PhotoMark，原圖保持完整") }
    }
    private fun stamp()=SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.TAIWAN).apply { timeZone=TimeZone.getTimeZone("Asia/Taipei") }.format(Date())
    private fun leave() {
        if(busy) return
        if(cropMode) { AlertDialog.Builder(this).setTitle("取消這次裁切？").setNegativeButton("繼續編輯",null).setPositiveButton("取消裁切") { _,_-> editor?.endCrop(false); cropMode=false; categoryTools() }.show(); return }
        if(editor==null) { finish(); return }
        AlertDialog.Builder(this).setTitle("返回首頁？").setMessage("請先存檔或分享需要的照片。返回後會清除本次編輯。").setNegativeButton("繼續編輯",null).setPositiveButton("返回首頁") { _,_-> File(filesDir,"session").deleteRecursively(); showHome() }.show()
    }
    @Deprecated("Legacy back callback") override fun onBackPressed() { leave() }
    private fun toast(s: String) { Toast.makeText(this,s,Toast.LENGTH_LONG).show() }
    private fun <T> task(message: String,work: ()->T,done: (T)->Unit) {
        if(busy) return; busy=true
        val dialog=ProgressDialog(this).apply { setMessage(message); setCancelable(false); show() }
        Thread {
            val result=try { Result.success(work()) } catch(t: Throwable) { Result.failure(t) }
            runOnUiThread { busy=false; if(!isDestroyed) { dialog.dismiss(); result.fold(done) { t-> toast(if(t is OutOfMemoryError) "照片過大或記憶體不足，請關閉其他應用程式後重試" else "無法完成，請確認照片可讀取及儲存空間足夠") } } }
        }.start()
    }
    private fun saveSession(d: Document) { try { SessionStore.save(File(filesDir,"session"),d) } catch(_: Throwable) { /* The user can still export. */ } }
    private fun restoreSession() { val dir=File(filesDir,"session"); if(dir.isDirectory) task("正在還原編輯…",{ SessionStore.load(dir) }) { showEditor(it) } }
}
