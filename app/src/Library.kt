package com.zax.manifyanime
import android.app.*
import android.graphics.*
import android.widget.*
import android.view.*
import org.json.*

fun MainActivity.localKey()="history-"+if(bridge.signed())bridge.accountKey() else "guest"
fun MainActivity.histList():List<JSONObject> = read(localKey()).rows()
fun MainActivity.record(a:JSONObject,position:Int,duration:Int){
    if(position<=0)return
    val item=JSONObject(a.toString())
    item.remove("position_ms");item.remove("playback_state");item.remove("party_code");item.remove("is_host")
    item.put("progress_seconds",position);item.put("duration_seconds",duration);item.put("updated_at",System.currentTimeMillis())
    val arr=JSONArray().put(item)
    histList().filter{it.optInt("episode_id")!=item.optInt("episode_id")}.take(59).forEach{arr.put(it)}
    store(localKey(),pack("data" to arr))
    bridge.save(item,position,duration)
}
fun MainActivity.history(target:Box,all:Boolean){
    fun display(){
        val items=histList().filter{all||Layout.remaining(it.optInt("progress_seconds"),it.optInt("duration_seconds"))}
        target.removeAllViews()
        if(items.isNotEmpty()||all)target.heading(if(all)"Riwayat tontonan" else "Lanjut menonton")
        if(all&&items.isEmpty())target.message("Belum ada riwayat tontonan.")
        val rows=if(all)items else items.distinctBy{it.aid()}.take(2)
        rows.forEach{a->
            animeRow(target,a,"Episode "+a.optInt("episode_number")+"   ·   "+Layout.clock(a.optInt("progress_seconds"))){play(a)}
        }
    }
    display()
    if(bridge.signed())request("user/history",fail={if(all)target.message("Riwayat lokal · belum tersinkron")}){r->
        val arr=JSONArray()
        (histList()+r.rows()).sortedByDescending{it.optLong("updated_at")}.distinctBy{it.optInt("episode_id")}.take(60).forEach{arr.put(it)}
        store(localKey(),pack("data" to arr));display()
    }
}
fun MainActivity.detail(){
    val id=screen.arg.optInt("id")
    val marks=read("bookmarks")
    load("anime/$id",if(marks.has(id.toString()))"anime-$id" else ""){r->
        val a=r.getJSONObject("data")
        val info=box(true)
        info.addView(photo(a.str("poster_url")),params(dp(108),dp(158)));info.gap()
        val meta=box()
        meta.addView(label(a.title(),19,true).apply{maxLines=5})
        meta.gap(7);meta.addView(label(listOf(a.str("type"),a.str("status")).filter{it.isNotBlank()}.joinToString(" · "),13,true,red))
        meta.gap(6);meta.addView(label(a.str("studio"),13,false,muted))
        info.addView(meta,params(0,WRAP,1f));body.addView(info);body.gap()
        val key=id.toString()
        fun markText()=if(marks.has(key))"✓  Tersimpan di koleksi" else "+  Simpan ke koleksi"
        val save=button(markText(),true){}
        save.setOnClickListener{
            if(marks.has(key)){
                marks.remove(key);prefs.edit().remove("anime-$id").apply()
            }else{
                marks.put(key,pack("id" to id,"title" to a.title(),"poster_url" to a.str("poster_url"),"saved" to System.currentTimeMillis()))
                store("anime-$id",r)
            }
            store("bookmarks",marks);save.text=markText()
        }
        body.addView(save)
        val genres=a.optJSONArray("genres")
        if(genres!=null)body.message((0 until genres.length()).joinToString("  ·  "){genres.optString(it)})
        val synopsis=label(a.str("synopsis","Sinopsis belum tersedia."),15).apply{
            maxLines=4;ellipsize=android.text.TextUtils.TruncateAt.END;setLineSpacing(dp(4).toFloat(),1f)
        }
        body.addView(synopsis)
        val expand=button("Selengkapnya"){}.apply{background=null;setTextColor(red)}
        expand.setOnClickListener{
            val short=synopsis.maxLines==4
            synopsis.maxLines=if(short)Int.MAX_VALUE else 4
            expand.text=if(short)"Ringkas" else "Selengkapnya"
        }
        body.addView(expand)
        val episodes=a.rows("episodes")
        var descending=screen.arg.optBoolean("desc",true)
        var offset=screen.arg.optInt("offset")
        val controls=box(true);controls.addView(label("Episode · "+episodes.size,18,true),params(0,WRAP,1f))
        val order=button(""){}
        controls.addView(order);body.addView(controls);body.gap()
        val target=box();body.addView(target)
        fun draw(){
            screen.arg.put("desc",descending);screen.arg.put("offset",offset)
            order.text=if(descending)"Terbaru ↓" else "Terlama ↑"
            target.removeAllViews()
            val watched=read("watched")
            val history=histList().associateBy{it.optInt("episode_id")}
            val selection=if(descending)episodes.asReversed() else episodes
            if(episodes.isEmpty())target.message("Belum ada episode.")
            val pages=strip(target)
            if(episodes.size>30){
                episodes.indices.step(30).forEach{p->
                    val first=selection[p].optInt("episode_number")
                    val last=selection[minOf(p+29,episodes.lastIndex)].optInt("episode_number")
                    pages.addView(button("$first–$last",p==offset){offset=p;draw()});pages.gap(6)
                }
                target.gap()
            }
            selection.drop(offset).take(30).forEach{e->
                val ep=e.optInt("episode_id");val num=e.optInt("episode_number")
                val item=pack("anime_id" to id,"anime_title" to a.title(),"anime_slug" to a.str("slug"),"poster_url" to a.str("poster_url"),
                    "episode_id" to ep,"episode_number" to num)
                val row=box(true)
                val pos=history[ep]?.optInt("progress_seconds")?:0
                val play=button("▶   Episode $num"+if(pos>0)"   ·   "+Layout.clock(pos) else ""){play(item)}
                play.gravity=Gravity.START or Gravity.CENTER_VERTICAL
                row.addView(play,params(0,WRAP,1f));row.gap(6)
                val mark=button(if(watched.has(ep.toString()))"✓" else "○"){}
                mark.contentDescription="Tandai episode $num sudah ditonton"
                mark.setOnClickListener{
                    if(watched.has(ep.toString()))watched.remove(ep.toString()) else watched.put(ep.toString(),true)
                    store("watched",watched);mark.text=if(watched.has(ep.toString()))"✓" else "○"
                }
                row.addView(mark,params(dp(48)));target.addView(row);target.gap(6)
            }
        }
        order.setOnClickListener{descending=!descending;offset=0;draw()};draw()
    }
}
fun MainActivity.play(a:JSONObject){
    val item=JSONObject(a.toString())
    if(item.str("party_code").isEmpty()){
        histList().firstOrNull{it.optInt("episode_id")==a.optInt("episode_id")}?.let{
            val pos=it.optInt("progress_seconds")
            item.put("progress_seconds",if(Layout.remaining(pos,it.optInt("duration_seconds")))pos else 0)
        }
    }
    if(!bridge.signed()){
        AlertDialog.Builder(this).setTitle("Tonton sebagai tamu")
          .setMessage("Membuka episode baru memakai satu kunci tamu. Episode yang sudah dibuka tidak memakai kunci lagi.")
          .setPositiveButton("Tonton"){_,_->push("stream",item)}.setNegativeButton("Batal",null).show()
    }else push("stream",item)
}
fun MainActivity.parties(){
    body.heading("Nonton bareng")
    body.message("Gabung dengan kode ruang. Anggota Manify Plus bisa membuat ruang dari halaman pemutar.")
    val row=box(true);val code=input("KP-XXXXXX")
    row.addView(code,params(0,WRAP,1f));row.gap(7)
    fun join(raw:String){
        val suffix=raw.trim().uppercase().removePrefix("KP-")
        if(!Regex("[A-Z0-9]{6}").matches(suffix)){toast("Kode ruang tidak valid.");return}
        if(!bridge.signed()){toast("Masuk untuk bergabung.");bridge.login();return}
        request("watch-parties/KP-$suffix/join",JSONObject()){r->
            val p=r.getJSONObject("party")
            val item=pack("party_code" to "KP-$suffix","is_host" to p.optBoolean("is_host"),"anime_id" to p.aid(),
              "anime_title" to p.title(),"poster_url" to p.str("poster_url"),"episode_id" to p.optInt("episode_id"),
              "episode_number" to p.optInt("episode_number"),"position_ms" to p.optInt("position_ms"),
              "playback_state" to p.str("playback_state"))
            play(item)
        }
    }
    row.addView(button("Gabung",true){join(code.text.toString())});body.addView(row)
    body.heading("Sedang tayang","Segarkan"){render()}
    load("watch-parties"){r->
        if(r.rows().isEmpty())body.message("Belum ada ruang aktif.")
        r.rows().forEach{p->animeRow(body,p,p.str("party_code")+" · "+p.str("host_name")){join(p.str("party_code"))}}
    }
}
fun MainActivity.stream(){
    val a=screen.arg
    player=Player(this,a)
    player!!.open()
    body.gap();body.addView(label(a.title(),20,true))
    body.message("Episode "+a.optInt("episode_number"))
    val code=a.str("party_code")
    if(code.isEmpty()){
        if(bridge.signed())body.addView(button("Buat ruang nonton bareng"){
            val payload=JSONObject(a.toString()).put("position_ms",player?.position()?:0).put("duration_ms",player?.duration()?:0)
            request("watch-parties",payload){r->
                a.put("party_code",r.getString("party_code")).put("is_host",true).put("position_ms",payload.optInt("position_ms"))
                render()
            }
        })
    }else{
        body.message("Ruang $code · "+if(a.optBoolean("is_host"))"Kamu host" else "Mengikuti host")
        val end=a.optBoolean("is_host")
        body.addView(button(if(end)"Akhiri ruang" else "Tinggalkan ruang"){
            request("watch-parties/$code/"+if(end)"disband" else "leave",JSONObject()){
                a.remove("party_code");onBackPressed()
            }
        })
    }
    body.heading("Komentar episode")
    val comments=box();body.addView(comments)
    messages(comments,true,a.aid(),a.optInt("episode_number"))
}
