package com.zax.manifyanime
import android.app.AlertDialog
import android.net.Uri
import android.graphics.Color
import android.os.*
import android.view.*
import android.widget.*
import org.json.*
import java.util.Locale

class Player(private val a:MainActivity,private val item:JSONObject){
    val panel=a.box()
    private val surface=FrameLayout(a)
    private var video=VideoView(a)
    private val status=a.label("Menyiapkan video…",14,true,Color.WHITE).apply{gravity=Gravity.CENTER}
    private val time=a.label("0:00",13,true,Color.WHITE)
    private val seek=SeekBar(a)
    private val toggle=a.button("Ⅱ"){control()}
    private val choice=a.button("Kualitas"){choose()}
    private val expand=a.button("⛶"){fullscreen()}
    private val handler=Handler(Looper.getMainLooper())
    private var closed=false
    private var ready=false
    private var moving=false
    private var playing=item.str("playback_state")!="paused"
    private var start=item.optInt("position_ms",item.optInt("progress_seconds")*1000)
    private val room=item.str("party_code")
    private val host=item.optBoolean("is_host")
    private val follow=room.isNotEmpty()&&!host
    private var choices=listOf<JSONObject>()
    private var common=JSONObject()
    private var active=0
    private var attempt=0
    private var saved=-1
    private var lastPoll=0L
    private var syncing=false
    private var inBackground=!a.foregroundActive
    private var lastSave=0L
    var full=false
    private val token=a.epoch
    fun position()=if(ready)video.currentPosition.coerceAtLeast(0) else start
    fun duration()=if(ready)video.duration.coerceAtLeast(0) else 0
    private fun current()=!closed&&a.epoch==token
    private fun frameHeight()=a.dp(((a.resources.configuration.screenWidthDp-30)*9/16).coerceIn(152,380))
    fun open(){
        panel.setBackgroundColor(Color.BLACK)
        panel.addView(surface,a.params(MATCH,frameHeight()))
        surface.addView(status,FrameLayout.LayoutParams(MATCH,MATCH))
        val bar=a.box(true)
        bar.addView(seek,a.params(0,a.dp(48),1f))
        bar.addView(time);a.run{bar.gap(10)};panel.addView(bar)
        val controls=a.box(true)
        toggle.contentDescription="Putar atau jeda";expand.contentDescription="Layar penuh"
        controls.addView(toggle,a.params(a.dp(52),a.dp(48)));a.run{controls.gap(5)}
        controls.addView(choice,a.params(0,a.dp(48),1f));a.run{controls.gap(5)}
        controls.addView(expand,a.params(a.dp(52),a.dp(48)))
        panel.addView(controls);a.body.addView(panel)
        seek.isEnabled=!follow;toggle.isEnabled=!follow
        seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(s:SeekBar,v:Int,user:Boolean){if(user)time.text=Layout.clock(v/1000)}
            override fun onStartTrackingTouch(s:SeekBar){moving=true}
            override fun onStopTrackingTouch(s:SeekBar){
                moving=false
                if(ready&&!follow){video.seekTo(s.progress);sync("seek",s.progress)}
            }
        })
        a.bridge.pool.execute{
            try{
                val result=a.bridge.media(item.aid(),item.optInt("episode_id"))
                val rows=result.rows("streams").filter{it.str("direct_url").startsWith("https://")}.distinctBy{it.str("direct_url")}
                a.runOnUiThread{
                    if(current()){
                        common=result.optJSONObject("stream_headers")?:JSONObject();choices=rows
                        if(rows.isEmpty())error("Video belum tersedia.") else{
                            val preferred=a.prefs.getString("quality","")
                            load(rows.indexOfFirst{quality(it)==preferred}.coerceAtLeast(0))
                        }
                    }
                }
            }catch(e:Exception){a.runOnUiThread{if(current())error(Bridge.reason(e))}}
        }
        handler.post(tick)
    }
    private fun quality(v:JSONObject)=v.str("resolution",v.str("quality","Otomatis"))
    private fun choose(){
        if(choices.isEmpty())return
        val titles=choices.mapIndexed{i,v->quality(v)+" · "+v.str("format","Video")+" · "+(i+1)}.toTypedArray()
        AlertDialog.Builder(a).setTitle("Kualitas dan sumber").setSingleChoiceItems(titles,active){d,index->
            d.dismiss();a.prefs.edit().putString("quality",quality(choices[index])).apply()
            start=position();attempt=0;load(index)
        }.show()
    }
    private fun error(message:String){
        ready=false;status.visibility=View.VISIBLE;status.text=message+"\nKetuk untuk mencoba lagi"
        status.setOnClickListener{if(current())a.render()}
    }
    private fun load(index:Int){
        active=index;ready=false;attempt++
        video.stopPlayback();surface.removeView(video)
        status.visibility=View.VISIBLE;status.text="Memuat "+quality(choices[index])+"…"
        status.setOnClickListener(null)
        val v=VideoView(a);video=v
        surface.addView(v,0,FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER))
        val stream=choices[index];choice.text=quality(stream)+"  ▾"
        val headers=mutableMapOf<String,String>()
        val src=stream.optJSONObject("stream_headers")?:common
        for(k in src.keys())if(k.lowercase(Locale.ROOT) in listOf("user-agent","referer","origin","accept")){
            val value=src.str(k);if(!value.contains('\r')&&!value.contains('\n'))headers[k]=value
        }
        fun failed(){
            if(!current()||v!==video)return
            if(ready)start=position()
            ready=false
            if(attempt<minOf(choices.size,5))load((active+1)%choices.size)
            else error("Sumber tidak dapat diputar. Pilih kualitas lain.")
        }
        v.setOnErrorListener{_,_,_->handler.post{failed()};true}
        v.setOnPreparedListener{media->
            if(v===video&&current()){
                ready=true;status.visibility=View.GONE
                seek.max=media.duration.coerceAtLeast(1)
                if(start>0)v.seekTo(start.coerceAtMost(seek.max))
                if(playing&&!inBackground)v.start()
                if(host)sync(if(playing)"play" else "pause",start)
            }
        }
        v.setOnCompletionListener{
            if(current()&&v===video){
                playing=false;save(true)
                if(room.isEmpty()){start=0;toggle.text="▶"}
                else poll(true)
            }
        }
        try{v.setVideoURI(Uri.parse(stream.getString("direct_url")),headers)}catch(_:Exception){failed()}
        handler.postDelayed({if(current()&&v===video&&!ready&&status.hasOnClickListeners().not())failed()},23000)
    }
    private fun control(){
        if(!ready||follow)return
        playing=!video.isPlaying
        if(playing){if(position()>=duration()-500)video.seekTo(0);video.start()}else video.pause()
        sync(if(playing)"play" else "pause",position())
    }
    private fun sync(action:String,pos:Int){
        if(!host||room.isEmpty())return
        val b=pack("action" to action,"position_ms" to pos,"duration_ms" to duration())
        a.bridge.progress.execute{runCatching{a.bridge.http("watch-parties/$room/sync",b)}}
    }
    private fun poll(force:Boolean=false){
        val now=SystemClock.elapsedRealtime()
        if(room.isEmpty()||syncing||inBackground||(!force&&now-lastPoll<4000))return
        lastPoll=now;syncing=true
        a.request("watch-parties/$room",fail={reason->
            syncing=false
            if(reason.contains("berakhir")){a.toast(reason);a.onBackPressed()}
        }){r->
            syncing=false
            val p=r.optJSONObject("party")?:return@request
            if(p.str("playback_state")=="ended"){a.toast("Ruang telah berakhir.");a.onBackPressed();return@request}
            if(p.optInt("episode_id")!=item.optInt("episode_id")){
                save();ready=false;item.put("episode_id",p.getInt("episode_id"));item.put("episode_number",p.getInt("episode_number"))
                item.put("position_ms",p.optInt("position_ms"));item.put("playback_state",p.str("playback_state"))
                a.render();return@request
            }
            if(follow&&ready){
                val target=p.optInt("position_ms")
                if(kotlin.math.abs(position()-target)>2400)video.seekTo(target)
                playing=p.str("playback_state")=="playing"
                if(playing&&!video.isPlaying&&!inBackground)video.start()
                if(!playing&&video.isPlaying)video.pause()
            }
        }
    }
    private fun save(done:Boolean=false){
        if(!ready||!current())return
        val length=duration()/1000
        val pos=if(done&&length>0)length else position()/1000
        if(pos<=0||saved==pos)return
        saved=pos;lastSave=SystemClock.elapsedRealtime()
        item.put("progress_seconds",pos);a.record(item,pos,length)
        if(done){
            val marks=a.read("watched");marks.put(item.str("episode_id"),true);a.store("watched",marks)
        }
    }
    private val tick=object:Runnable{
        override fun run(){
            if(!current())return
            if(ready&&!inBackground){
                if(!moving){
                    seek.progress=position()
                    time.text=Layout.clock(position()/1000)+" / "+Layout.clock(duration()/1000)
                }
                toggle.text=if(video.isPlaying)"Ⅱ" else "▶"
                if(video.isPlaying&&SystemClock.elapsedRealtime()-lastSave>=30000)save()
                poll()
            }
            handler.postDelayed(this,700)
        }
    }
    fun fullscreen(){
        if(closed)return
        val pos=position()
        full=!full
        if(full){
            a.body.removeView(panel);a.scroll.visibility=View.GONE
            a.root.addView(panel,0,a.params(MATCH,0,1f))
            surface.layoutParams=a.params(MATCH,0,1f)
        }else{
            a.root.removeView(panel);a.scroll.visibility=View.VISIBLE
            a.body.addView(panel,1,a.params());surface.layoutParams=a.params(MATCH,frameHeight())
        }
        start=pos
        if(choices.isNotEmpty()){attempt=0;load(active)}
    }
    fun background(){inBackground=true;if(ready){start=position();save();video.pause()}}
    fun foreground(){inBackground=false;if(ready&&playing)video.start();poll(true)}
    fun close(){
        if(closed)return
        save();closed=true;handler.removeCallbacksAndMessages(null);video.stopPlayback()
        if(full){a.root.removeView(panel);a.scroll.visibility=View.VISIBLE}
        if(follow&&item.has("party_code")&&a.screen.arg!==item)
            a.bridge.pool.execute{runCatching{a.bridge.http("watch-parties/$room/leave",JSONObject())}}
    }
}
