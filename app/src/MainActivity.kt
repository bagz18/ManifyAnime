package com.zax.manifyanime

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.*
import android.content.res.ColorStateList
import android.os.*
import android.view.*
import android.view.inputmethod.*
import android.widget.*
import android.util.LruCache
import org.json.*
import java.net.*
import java.util.concurrent.Executors
import java.time.*
import java.io.File

fun JSONObject.str(k:String, fallback:String="") = if(isNull(k)) fallback else optString(k).ifBlank { fallback }
fun JSONObject.rows(k:String="data"):List<JSONObject> {
    val a=optJSONArray(k) ?: return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}
fun JSONObject.aid()=optInt("anime_id",optInt("id"))
fun JSONObject.title()=str("anime_title",str("title","Tanpa judul"))
fun pack(vararg fields:Pair<String,Any>):JSONObject=JSONObject().apply{fields.forEach{put(it.first,it.second)}}
fun encoded(s:String)=URLEncoder.encode(s,"UTF-8")
fun nowWib()=LocalDate.now(ZoneOffset.ofHours(7))
const val MATCH=-1
const val WRAP=-2
typealias Box=LinearLayout
typealias LP=LinearLayout.LayoutParams
class Screen(val name:String,val arg:JSONObject=JSONObject(),var y:Int=0)
class MainActivity:Activity(){
    lateinit var bridge:Bridge
    lateinit var root:Box
    lateinit var scroll:ScrollView
    lateinit var body:Box
    lateinit var nav:Box
    val prefs by lazy{getSharedPreferences("manify-native",MODE_PRIVATE)}
    val stack=mutableListOf(Screen("home"))
    val screen get()=stack.last()
    val ui=Handler(Looper.getMainLooper())
    @Volatile var epoch=0
    var player:Player?=null
    var me:JSONObject?=null
    var foregroundActive=true
    val photos=Executors.newFixedThreadPool(3)
    val images=object:LruCache<String,Bitmap>(12*1024*1024){override fun sizeOf(k:String,b:Bitmap)=b.byteCount}
    val night get()=prefs.getBoolean("night",false)
    val paper get()=if(night)0xff161b19.toInt() else 0xfff9f7f1.toInt()
    val ink get()=if(night)0xfffaf7ef.toInt() else 0xff18231f.toInt()
    val muted get()=if(night)0xffc3c9c2.toInt() else 0xff5d645d.toInt()
    val soft get()=if(night)0xff28312e.toInt() else 0xffeeece3.toInt()
    val red get()=if(night)0xffffa18a.toInt() else 0xffad321d.toInt()
    val family by lazy{runCatching{Typeface.createFromAsset(assets,"jakarta.ttf")}.getOrDefault(Typeface.DEFAULT)}
    val bold by lazy{if(Build.VERSION.SDK_INT>=28)Typeface.create(family,760,false) else Typeface.create(family,Typeface.BOLD)}
    fun dp(n:Int)=(resources.displayMetrics.density*n+.5f).toInt()
    fun params(w:Int=MATCH,h:Int=WRAP,weight:Float=0f)=LP(w,h,weight)
    fun rounded(color:Int,r:Int=16)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    fun View.pad(x:Int,y:Int=x){setPadding(dp(x),dp(y),dp(x),dp(y))}
    fun View.hit(action:()->Unit){
        isClickable=true;isFocusable=true
        foreground=RippleDrawable(ColorStateList.valueOf(0x335d645d),null,rounded(Color.WHITE))
        setOnClickListener{action()}
    }
    fun box(horizontal:Boolean=false)=Box(this).apply{
        orientation=if(horizontal)Box.HORIZONTAL else Box.VERTICAL
        if(horizontal)gravity=Gravity.CENTER_VERTICAL
    }
    fun Box.gap(n:Int=12)=addView(Space(this@MainActivity),params(dp(n),dp(n)))
    fun label(s:String,size:Int=15,strong:Boolean=false,c:Int=ink)=TextView(this).apply{
        text=s;textSize=size.toFloat();typeface=if(strong)bold else family;setTextColor(c)
        includeFontPadding=false;setLineSpacing(dp(2).toFloat(),1f)
    }
    fun button(s:String,primary:Boolean=false,action:()->Unit)=label(s,14,true,if(primary)Color.WHITE else ink).apply{
        minHeight=dp(48);gravity=Gravity.CENTER;pad(12,8)
        background=rounded(if(primary)0xffb73822.toInt() else soft)
        hit(action)
    }
    fun Box.heading(title:String,link:String="",action:()->Unit={}){
        gap(17)
        val row=box(true)
        row.minimumHeight=dp(48)
        row.addView(label(title,20,true),params(0,WRAP,1f))
        if(link.isNotBlank())row.addView(button(link){action()}.apply{background=null;setTextColor(red)})
        addView(row);gap(6)
    }
    fun Box.message(t:String){addView(label(t,14,false,muted).apply{pad(0,12)})}
    fun input(hintText:String,initial:String="")=EditText(this).apply{
        hint=hintText;setText(initial);setTextColor(ink);setHintTextColor(muted);textSize=16f;typeface=family
        isSingleLine=true;minHeight=dp(54);pad(14,8);background=rounded(soft)
    }
    fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    fun photo(src:String,r:Int=12):ImageView {
        val pic=ImageView(this).apply{
            scaleType=ImageView.ScaleType.CENTER_CROP;background=rounded(soft,r);clipToOutline=true
            setImageResource(applicationInfo.icon)
        }
        val url=if(src.startsWith("/storage/"))Bridge.BASE+src.drop(1) else if(src.startsWith("/"))"https://api-anime.zax.biz.id"+src else src
        if(!url.startsWith("https://"))return pic
        images.get(url)?.let{pic.setImageBitmap(it);return pic}
        val token=epoch
        photos.execute{
            if(epoch!=token)return@execute
            try{
                val connection=URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout=6000;connection.readTimeout=8000
                val bmp=try{
                    connection.inputStream.use{stream->
                        val bytes=java.io.ByteArrayOutputStream()
                        val block=ByteArray(8192)
                        while(true){val n=stream.read(block);if(n<0)break;if(bytes.size()+n>6_000_000)return@execute;bytes.write(block,0,n)}
                        val data=bytes.toByteArray()
                        val opts=BitmapFactory.Options().apply{inSampleSize=1;inJustDecodeBounds=true}
                        BitmapFactory.decodeByteArray(data,0,data.size,opts)
                        opts.inJustDecodeBounds=false
                        while(opts.outWidth/opts.inSampleSize>960 || opts.outHeight/opts.inSampleSize>1280)opts.inSampleSize*=2
                        BitmapFactory.decodeByteArray(data,0,data.size,opts)
                    }
                }finally{connection.disconnect()}
                if(bmp!=null){images.put(url,bmp);runOnUiThread{if(epoch==token)pic.setImageBitmap(bmp)}}
            }catch(_:Exception){}
        }
        return pic
    }
    fun request(route:String,post:JSONObject?=null,fail:(String)->Unit={toast(it)},ok:(JSONObject)->Unit){
        val token=epoch
        bridge.pool.execute{
            try{
                val result=bridge.http(route,post)
                runOnUiThread{if(epoch==token&&!isDestroyed)ok(result)}
            }catch(e:Exception){runOnUiThread{if(epoch==token&&!isDestroyed)fail(Bridge.reason(e))}}
        }
    }
    fun load(route:String,cache:String="",show:(JSONObject)->Unit){
        val msg=label("Memuat…",15,false,muted).apply{pad(0,20)}
        body.addView(msg)
        request(route,fail={reason->
            body.removeView(msg)
            val old=if(cache.isNotEmpty())read(cache) else JSONObject()
            if(old.has("data")){body.message("Salinan offline");show(old)}
            else{body.message(reason);body.addView(button("Coba lagi"){render()})}
        }){r->
            body.removeView(msg)
            if(cache.isNotEmpty())store(cache,r)
            show(r)
        }
    }
    fun store(k:String,v:JSONObject){prefs.edit().putString(k,v.toString()).apply()}
    fun read(k:String)=runCatching{JSONObject(prefs.getString(k,"{}")!!)}.getOrDefault(JSONObject())
    fun send(event:String,payload:JSONObject){runOnUiThread{
        if(!isDestroyed)when(event){
            "session"->{me=null;toast(if(bridge.signed())"Berhasil masuk" else "Sesi berakhir");render()}
            "syncError"->toast("Progres tersimpan lokal. Sinkronisasi gagal.")
            else->toast(payload.str("message","Coba lagi."))
        }
    }}
    fun hideKeyboard(){(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)}
    fun push(name:String,data:JSONObject=JSONObject()){
        screen.y=scroll.scrollY;stack.add(Screen(name,data));render()
    }
    fun tab(name:String){stack.clear();stack.add(Screen(name));render()}
    override fun onBackPressed(){
        if(player?.full==true){player?.fullscreen();return}
        if(stack.size>1){stack.removeAt(stack.lastIndex);render()}
        else if(screen.name!="home")tab("home") else super.onBackPressed()
    }
    fun render(){
        player?.close();player=null
        epoch++
        hideKeyboard()
        root.setBackgroundColor(paper)
        window.statusBarColor=paper;window.navigationBarColor=paper
        if(Build.VERSION.SDK_INT>=30){
            val appearance=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if(night)0 else appearance,appearance)
        }else window.decorView.systemUiVisibility=if(night)0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        scroll.removeAllViews()
        body=box().apply{pad(15,8)}
        scroll.addView(body,FrameLayout.LayoutParams(MATCH,WRAP))
        nav.removeAllViews();nav.setBackgroundColor(paper)
        nav.visibility=if(screen.name=="stream"||screen.name=="edit")View.GONE else View.VISIBLE
        val items=listOf("home" to "Beranda","search" to "Jelajah","schedule" to "Jadwal","saved" to "Koleksi","profile" to "Profil")
        items.forEachIndexed{i,(id,title)->
            val active=stack.first().name==id
            val cell=box().apply{
                gravity=Gravity.CENTER;pad(0,5);contentDescription=title;isSelected=active
                addView(NavIcon(this@MainActivity,i,if(active)Color.WHITE else muted).apply{
                    if(active)background=rounded(0xffb73822.toInt(),18)
                },params(dp(50),dp(31)))
                gap(3);addView(label(title,11,active,if(active)ink else muted))
                hit{tab(id)}
            }
            nav.addView(cell,params(0,dp(68),1f))
        }
        if(stack.size>1){
            val bar=box(true);bar.addView(button("‹  Kembali"){onBackPressed()}.apply{background=null;setTextColor(red)})
            body.addView(bar)
        }
        when(screen.name){
            "home"->home()
            "finished"->{body.heading("Anime tamat");load("home","home"){grid(body,it.getJSONObject("data").rows("completed_anime"))}}
            "search"->search()
            "schedule"->schedule()
            "saved"->saved()
            "detail"->detail()
            "stream"->stream()
            "profile"->profile()
            "edit"->editProfile()
            "chat"->chat()
            "party"->parties()
            "rank"->ranks(body,true)
        }
        scroll.scrollTo(0,0)
        val where=screen;val at=where.y
        if(at>0)body.addOnLayoutChangeListener{v,_,_,_,_,_,_,_,_->
            if(where.y>0 && v.height>scroll.height && screen===where){
                scroll.post{if(screen===where)scroll.scrollTo(0,at)};where.y=0
            }
        }
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        bridge=Bridge(this)
        root=box()
        if(Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener{v,insets->
                val bars=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.mandatorySystemGestures())
                val ime=insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(bars.left,bars.top,bars.right,Layout.usableBottom(bars.bottom,ime.bottom))
                if(::nav.isInitialized) nav.visibility=if(ime.bottom>bars.bottom||screen.name in listOf("stream","edit")) View.GONE else View.VISIBLE
                WindowInsets.CONSUMED
            }
        }else root.fitsSystemWindows=true
        scroll=ScrollView(this).apply{isFillViewport=true}
        nav=box(true)
        root.addView(scroll,params(MATCH,0,1f));root.addView(nav,params(MATCH,dp(68)))
        setContentView(root);root.requestApplyInsets()
        state?.getString("screens")?.let{raw->
            val history=JSONObject(raw).rows()
            if(history.isNotEmpty()){stack.clear();history.forEach{stack.add(Screen(it.str("name"),it.getJSONObject("arg"),it.optInt("y")))}}
        }
        render()
        bridge.callback(intent.data)
        migrate()
    }
    override fun onSaveInstanceState(state:Bundle){
        super.onSaveInstanceState(state)
        screen.y=scroll.scrollY
        val data=JSONArray()
        stack.takeLast(8).forEach{data.put(pack("name" to it.name,"arg" to it.arg,"y" to it.y))}
        state.putString("screens",pack("data" to data).toString())
    }
    override fun onNewIntent(i:Intent){super.onNewIntent(i);setIntent(i);bridge.callback(i.data)}
    override fun onPause(){foregroundActive=false;player?.background();super.onPause()}
    override fun onResume(){super.onResume();foregroundActive=true;player?.foreground()}
    override fun onDestroy(){epoch++;player?.close();ui.removeCallbacksAndMessages(null);photos.shutdownNow();bridge.shutdown();super.onDestroy()}
}
