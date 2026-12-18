package com.photomark.app

import android.app.*
import android.os.Bundle
import android.os.Build
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.RippleDrawable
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
    private lateinit var workspace: LinearLayout
    private lateinit var optionsScroll: ScrollView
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
    private val styleButtons=mutableMapOf<TextStyle,Button>()
    private val swatches=mutableListOf<ColorSwatch>()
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
    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        if(editor!=null) { arrangeWorkspace(); editor?.post { editor?.resetView() } }
    }
    private fun arrangeWorkspace() {
        val landscape=resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
        workspace.orientation=if(landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        editor?.layoutParams=if(landscape) LinearLayout.LayoutParams(0,-1,1f) else LinearLayout.LayoutParams(-1,0,1f)
        body.layoutParams=if(landscape) LinearLayout.LayoutParams(dp(320),-1) else LinearLayout.LayoutParams(-1,-2)
        optionsScroll.layoutParams=if(landscape) LinearLayout.LayoutParams(-1,0,1f) else LinearLayout.LayoutParams(-1,-2)
    }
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
    private val surface=Color.rgb(29,35,43)
    private val muted=Color.rgb(169,181,195)
    private fun shape(color: Int,radius: Int=14,border: Int=Color.TRANSPARENT)=GradientDrawable().apply {
        setColor(color); cornerRadius=dp(radius).toFloat(); setStroke(dp(1),border)
    }
    private fun iconFor(text: String)=when(text) {
        "返回" -> R.drawable.ic_back; "重設視角" -> R.drawable.ic_reset
        "復原" -> R.drawable.ic_undo; "重做" -> R.drawable.ic_redo
        "存檔" -> R.drawable.ic_save; "分享" -> R.drawable.ic_share
        "工具" -> R.drawable.ic_tools; "文字","純文字" -> R.drawable.ic_text; "筆刷" -> R.drawable.ic_brush
        "裁切／旋轉","自由","1:1","4:3","3:4","16:9" -> R.drawable.ic_crop
        "移動文字","選取／移動" -> R.drawable.ic_move; "馬賽克" -> R.drawable.ic_mosaic
        "高斯模糊" -> R.drawable.ic_blur; "新增文字" -> R.drawable.ic_add_text
        "序號 ①②③" -> R.drawable.ic_number; "刪除文字" -> R.drawable.ic_delete
        "外框描邊" -> R.drawable.ic_outline; "背景標籤" -> R.drawable.ic_label; "對話氣泡" -> R.drawable.ic_bubble
        "畫筆" -> R.drawable.ic_pen; "螢光筆" -> R.drawable.ic_highlight; "箭頭" -> R.drawable.ic_arrow
        "方框" -> R.drawable.ic_rect; "圓圈" -> R.drawable.ic_oval; "直線" -> R.drawable.ic_line; "橡皮擦" -> R.drawable.ic_eraser
        "左轉 90°" -> R.drawable.ic_rotate_left; "右轉 90°" -> R.drawable.ic_rotate_right
        "水平鏡像" -> R.drawable.ic_flip_h; "垂直鏡像" -> R.drawable.ic_flip_v
        "取消" -> R.drawable.ic_close; "從相簿選照片" -> R.drawable.ic_photo; "直接拍照" -> R.drawable.ic_camera
        else -> R.drawable.ic_check
    }
    private fun button(text: String,stacked: Boolean=false,action: ()->Unit)=Button(this).apply {
        this.text=text; textSize=if(stacked) 11f else 13f; isAllCaps=false; minWidth=0; minimumWidth=0
        minHeight=dp(48); minimumHeight=dp(48); gravity=Gravity.CENTER; includeFontPadding=false
        setPadding(dp(if(stacked) 2 else 12),dp(8),dp(if(stacked) 2 else 12),dp(8))
        val states=arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf(android.R.attr.state_selected),intArrayOf())
        val tint=ColorStateList(states,intArrayOf(Color.rgb(93,105,119),accent,Color.rgb(226,232,239)))
        setTextColor(tint); compoundDrawableTintList=tint
        val icon=getDrawable(iconFor(text))!!.mutate().apply { setBounds(0,0,dp(22),dp(22)) }
        if(stacked) setCompoundDrawables(null,icon,null,null) else setCompoundDrawables(icon,null,null,null)
        compoundDrawablePadding=dp(if(stacked) 4 else 7)
        background=RippleDrawable(ColorStateList.valueOf(0x3365D8C4),StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_selected),shape(Color.rgb(31,64,61),if(stacked) 20 else 14,accent))
            addState(intArrayOf(),shape(if(stacked) Color.TRANSPARENT else surface))
        },null)
        layoutParams=LinearLayout.LayoutParams(-2,dp(if(stacked) 64 else 48)).apply { setMargins(dp(3),dp(3),dp(3),dp(3)) }
        contentDescription=text; tooltipText=text; setOnClickListener { if(!busy) action() }
    }
    private fun row(parent: LinearLayout,scroll: Boolean=true): LinearLayout {
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        if(scroll) parent.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false; addView(line) },LinearLayout.LayoutParams(-1,-2)) else parent.addView(line,LinearLayout.LayoutParams(-1,-2))
        return line
    }
    private fun showHome() {
        editor=null; cropMode=false; base()
        val scroll=ScrollView(this).apply { isFillViewport=true }
        root.addView(scroll,LinearLayout.LayoutParams(-1,-1))
        val wrap=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(24),dp(28),dp(24),dp(28)) }
        scroll.addView(wrap)
        wrap.addView(ImageView(this).apply { setImageResource(R.drawable.ic_photomark); importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO },LinearLayout.LayoutParams(dp(64),dp(64)).apply { leftMargin=dp(8); bottomMargin=dp(20) })
        wrap.addView(label("PhotoMark",34f).apply { typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL) })
        wrap.addView(label("工作照片，清楚說明。",21f))
        wrap.addView(label("圈出重點、加上說明，\n每張照片都能一目瞭然。",15f).apply { setTextColor(muted); setLineSpacing(dp(4).toFloat(),1f) })
        val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; background=shape(surface,24,Color.rgb(49,59,71)); setPadding(dp(16),dp(18),dp(16),dp(18)) }
        wrap.addView(card,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(28) })
        card.addView(label("開始一張新照片",17f))
        card.addView(button("從相簿選照片") { pick() }.apply {
            textSize=17f; setTextColor(Color.rgb(12,37,33)); compoundDrawableTintList=ColorStateList.valueOf(Color.rgb(12,37,33))
            background=RippleDrawable(ColorStateList.valueOf(0x33000000),shape(accent,18),null)
        },LinearLayout.LayoutParams(-1,dp(64)).apply { topMargin=dp(14) })
        card.addView(button("直接拍照") { capture() }.apply {
            textSize=17f; background=RippleDrawable(ColorStateList.valueOf(0x3365D8C4),shape(Color.rgb(39,48,59),18,Color.rgb(83,99,116)),null)
        },LinearLayout.LayoutParams(-1,dp(64)).apply { topMargin=dp(12) })
        card.addView(label("找截圖？選照片後，切到「相簿」。",12f).apply { setTextColor(muted); gravity=Gravity.CENTER; setPadding(0,dp(16),0,0) })
        wrap.addView(label("離線編輯 · 無廣告 · 無浮水印",13f).apply { setTextColor(accent); gravity=Gravity.CENTER },LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(24) })
        wrap.addView(label("也可從相簿或通訊軟體分享照片至 PhotoMark。",12f).apply { setTextColor(muted); gravity=Gravity.CENTER })
    }
    private fun pick() {
        if(!PhotoPicker.launch(Build.VERSION.SDK_INT) { startActivityForResult(it,101) }) toast("找不到可選取照片的應用程式")
    }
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
        val top=row(root,false).apply { setPadding(dp(4),dp(2),dp(4),dp(2)) }
        top.addView(button("返回",true) { leave() },LinearLayout.LayoutParams(0,-2,1f))
        top.addView(button("重設視角",true) { editor?.resetView() },LinearLayout.LayoutParams(0,-2,1f))
        undoButton=button("復原",true) { editor?.undo() }.also { top.addView(it,LinearLayout.LayoutParams(0,-2,1f)) }
        redoButton=button("重做",true) { editor?.redo() }.also { top.addView(it,LinearLayout.LayoutParams(0,-2,1f)) }
        top.addView(button("存檔",true) { export(false) },LinearLayout.LayoutParams(0,-2,1f)); top.addView(button("分享",true) { export(true) },LinearLayout.LayoutParams(0,-2,1f))
        hint=label("雙指縮放／平移 · 原圖 ${d.photo.width} × ${d.photo.height}",12f); root.addView(hint)
        workspace=LinearLayout(this); root.addView(workspace,LinearLayout.LayoutParams(-1,0,1f))
        editor=EditorView(this,d).apply { ink=palette.first().second; changed={ updateState() }; editText={ textDialog(it) } }
        workspace.addView(editor,LinearLayout.LayoutParams(-1,0,1f))
        body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(21,26,33)); setPadding(dp(5),dp(5),dp(5),dp(5)) }; workspace.addView(body)
        options=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        optionsScroll=ScrollView(this).apply { isVerticalScrollBarEnabled=true; addView(options) }; body.addView(optionsScroll)
        val tabs=row(body,false); categoryTabs.clear()
        listOf("工具","文字","筆刷").forEachIndexed { n,s -> val tab=button(s,true) { if(cropMode) toast("請先套用或取消裁切") else { category=n; categoryTools() } }; categoryTabs.add(tab); tabs.addView(tab,LinearLayout.LayoutParams(0,-2,1f)) }
        arrangeWorkspace(); categoryTools(); updateState()
    }
    private fun updateState() {
        val e=editor?:return
        undoButton?.isEnabled=!cropMode && e.history.canUndo; redoButton?.isEnabled=!cropMode && e.history.canRedo
        activeButtons.forEach { (t,b)-> b.isSelected=t==e.tool }
        val selectedText=e.selectedText()
        styleButtons.forEach { (style,b)-> b.isSelected=style==(selectedText?.style?:e.textStyle) }
        swatches.forEach { it.isSelected=it.color==(selectedText?.color?:e.ink) }
        categoryTabs.forEachIndexed { index,b-> b.isSelected=index==category }
        if(!cropMode) hint.text=when(e.tool) { Tool.SELECT -> "點選文字可移動 · 雙指縮放旋轉 · 雙擊修改"; Tool.NUMBER -> "點一下照片放序號 ${SequenceLabel.label(e.document.nextNumber)} · 雙指移動畫布"; Tool.ERASER -> "滑過筆畫或遮罩可整筆擦除 · 文字請選取後刪除"; else -> "單指標記 · 雙指縮放／平移 · 重設視角可回到全圖" }
    }
    private fun toolButton(line: LinearLayout,text: String,t: Tool) {
        val b=button(text) { val e=editor?:return@button; e.tool=t; if(t==Tool.BLUR || t==Tool.MOSAIC) task("正在準備遮罩…",{ Renderer.filtered(e.document.photo,t) }) { e.invalidate() }; if(t!=Tool.SELECT) e.selected=null; e.invalidate(); updateState() }; activeButtons[t]=b; line.addView(b)
    }
    private fun colors(parent: LinearLayout) {
        val line=row(parent,false).apply { gravity=Gravity.CENTER }
        palette.forEach { (name,c)->
            val swatch=ColorSwatch(this,c,name).apply { setOnClickListener {
                if(!busy) { val e=editor?:return@setOnClickListener; e.ink=c
                    if(category==1) e.selectedText()?.let { e.replaceText(it.copy(color=c)) }
                    updateState()
                }
            } }
            swatches.add(swatch); line.addView(swatch,LinearLayout.LayoutParams(dp(48),dp(48)))
        }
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
        val e=editor?:return; options.removeAllViews(); activeButtons.clear(); styleButtons.clear(); swatches.clear()
        val line=row(options)
        when(category) {
            0 -> {
                e.tool=Tool.SELECT
                line.addView(button("裁切／旋轉") { beginCrop() }); toolButton(line,"移動文字",Tool.SELECT); toolButton(line,"馬賽克",Tool.MOSAIC); toolButton(line,"高斯模糊",Tool.BLUR)
                slider(options,"遮罩粗細",e.brush.toInt(),4..maxOf(200,(maxOf(e.document.photo.width,e.document.photo.height)*0.08f).toInt())) { e.brush=it.toFloat() }
            }
            1 -> {
                e.tool=Tool.SELECT
                line.addView(button("新增文字") { textDialog(null) }); toolButton(line,"選取／移動",Tool.SELECT); toolButton(line,"序號 ①②③",Tool.NUMBER); line.addView(button("刪除文字") { if(e.selectedText()!=null) e.deleteSelected() else toast("請先點選文字") })
                val styles=row(options)
                listOf("純文字" to TextStyle.PLAIN,"外框描邊" to TextStyle.OUTLINE,"背景標籤" to TextStyle.LABEL,"對話氣泡" to TextStyle.BUBBLE).forEach { (s,t)-> val b=button(s) { e.textStyle=t; e.selectedText()?.let { e.replaceText(it.copy(style=t)) }; updateState() }; styleButtons[t]=b; styles.addView(b) }
                colors(options); slider(options,"文字大小",e.textSize.toInt(),18..maxOf(300,(maxOf(e.document.photo.width,e.document.photo.height)*0.15f).toInt())) { e.textSize=it.toFloat() }
            }
            else -> {
                e.tool=Tool.PEN; e.selected=null
                listOf("畫筆" to Tool.PEN,"螢光筆" to Tool.HIGHLIGHT,"箭頭" to Tool.ARROW,"方框" to Tool.RECT,"圓圈" to Tool.OVAL,"直線" to Tool.LINE,"橡皮擦" to Tool.ERASER).forEach { (s,t)-> toolButton(line,s,t) }
                colors(options); slider(options,"筆刷粗細",e.brush.toInt(),2..maxOf(150,(maxOf(e.document.photo.width,e.document.photo.height)*0.08f).toInt())) { e.brush=it.toFloat() }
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
            e.beginCropWith(preview); cropMode=true; options.removeAllViews(); activeButtons.clear(); styleButtons.clear(); swatches.clear()
            hint.text="拖曳四個角調整裁切框；拖曳框內移動。套用後標記會合併，可復原。"
            val ratios=row(options)
            val ratioButtons=mutableListOf<Button>()
            listOf("自由" to 0f,"1:1" to 1f,"4:3" to 4f/3,"3:4" to 3f/4,"16:9" to 16f/9).forEach { (s,r)->val b=button(s) { e.setRatio(r); ratioButtons.forEach { it.isSelected=it.text==s } }; b.isSelected=r==0f; ratioButtons.add(b); ratios.addView(b) }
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
