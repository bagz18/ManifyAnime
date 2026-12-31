package com.zax.manifyanime
import android.app.*
import android.graphics.Color
import android.view.*
import android.widget.*
import java.time.LocalDate
import java.util.Locale
import org.json.*

fun MainActivity.ranks(parent:Box,expanded:Boolean){
    if(expanded)parent.heading("Peringkat") else parent.heading("Peringkat","Semua"){push("rank")}
    val tabs=box(true);val rows=box();parent.addView(tabs);parent.addView(rows)
    var choice=""
    fun switch(type:String){
        choice=type
        tabs.removeAllViews()
        listOf("level" to "Level","donor" to "Donatur").forEach{(k,t)->
            tabs.addView(button(t,k==type){switch(k)},params(0,WRAP,1f));if(k=="level")tabs.gap(6)
        }
        rows.removeAllViews();rows.message("Memuat peringkat…")
        request("leaderboard?type="+type,fail={if(choice==type){rows.removeAllViews();rows.message(it)}}){r->
            if(choice!=type)return@request
            rows.removeAllViews()
            if(type=="donor")rows.message("Berdasarkan frekuensi pembelian Manify Plus.")
            if(r.rows().isEmpty())rows.message("Belum ada peringkat.")
            r.rows().take(if(expanded)50 else 3).forEach{a->
                val row=box(true);row.pad(0,8)
                row.addView(label(a.str("rank"),16,true,red),params(dp(32)))
                row.addView(photo(a.str("avatar_url"),20),params(dp(38),dp(38)));row.gap(9)
                row.addView(label(a.str("username"),14,true).apply{maxLines=2},params(0,WRAP,1f))
                row.addView(label(a.str("score_label"),13,true,muted));rows.addView(row)
            }
        }
    }
    switch("level")
}
fun MainActivity.profile(){
    body.heading("Profil",if(night)"Mode terang" else "Mode gelap"){
        prefs.edit().putBoolean("night",!night).apply();render()
    }
    if(!bridge.signed()){
        val card=box().apply{background=rounded(soft,20);pad(18)}
        card.addView(label("Penonton tamu",22,true));card.message("Masuk untuk menyinkronkan progres, ikut berdiskusi, dan mengatur profil.")
        card.addView(button("Masuk dengan Google",true){bridge.login()})
        body.addView(card)
        request("guest/keys",fail={}){r->card.message("Kunci tamu tersisa  "+r.getJSONObject("data").optInt("remaining_keys"))}
    }else load("auth/me"){r->
        val u=r.getJSONObject("data");me=u
        val card=box().apply{background=rounded(0xff20332c.toInt(),21);pad(18)}
        val info=box(true)
        info.addView(photo(u.str("avatar_url"),34),params(dp(66),dp(66)));info.gap()
        val col=box()
        col.addView(label(u.str("name"),21,true,Color.WHITE))
        col.addView(label("@"+u.str("username"),15,false,0xfff4d497.toInt()))
        info.addView(col,params(0,WRAP,1f));card.addView(info);card.gap()
        card.addView(label(u.str("email"),14,false,Color.WHITE))
        card.gap(6);card.addView(label("Level "+u.optInt("level")+(if(u.optBoolean("is_premium"))"   ·   Manify Plus" else ""),14,true,Color.WHITE))
        card.gap(12);card.addView(button("Edit profil"){push("edit")})
        body.addView(card);body.gap()
        val stats=box(true)
        val m=u.optInt("total_minutes_watched")
        listOf("Anime" to u.str("total_anime_watched","0"),"Durasi" to ("${m/60}j ${m%60}m"),"EXP" to u.str("exp","0")).forEachIndexed{i,(t,v)->
            if(i>0)stats.gap(6)
            val tile=box();tile.background=rounded(soft);tile.pad(7,14);tile.gravity=Gravity.CENTER
            tile.addView(label(v,16,true));tile.gap(5);tile.addView(label(t,12,false,muted))
            stats.addView(tile,params(0,WRAP,1f))
        }
        body.addView(stats)
        body.message("Durasi dari progres episode tersimpan · EXP level saat ini")
        body.addView(label("Tanggal lahir",13,true,muted));body.addView(label(u.str("birthday","Belum diatur"),16,true))
        if(u.str("role") in listOf("admin","developer")){
            body.heading("Admin Manify Plus")
            val buyer=input("ID pembeli");val ref=input("Referensi transaksi terverifikasi")
            body.addView(buyer);body.gap(6);body.addView(ref);body.gap(6)
            body.addView(button("Catat pembelian Plus"){
                val id=buyer.text.toString().toIntOrNull()
                val code=ref.text.toString().trim()
                if(id==null||id<=0||code.length<4){toast("Lengkapi ID dan referensi transaksi.");return@button}
                AlertDialog.Builder(this).setMessage("Catat satu pembelian Plus yang telah dibayar untuk ID $id dengan referensi $code?")
                  .setNegativeButton("Batal",null).setPositiveButton("Catat"){_,_->
                    request("devcp/plus-purchases",pack("user_id" to id,"reference" to code)){
                        toast("Pembelian dicatat.");ref.text.clear()
                    }
                  }.show()
            })
        }
        body.gap()
        body.addView(button("Keluar dari akun"){
            bridge.pool.execute{bridge.logout();runOnUiThread{if(!isDestroyed){me=null;tab("profile")}}}
        })
    }
    body.gap();body.addView(button("Nonton bareng"){push("party")});body.gap(6)
    body.addView(button("Chat global"){push("chat")})
}
fun MainActivity.editProfile(){
    val u=me
    if(u==null||!bridge.signed()){body.message("Buka Profil dan masuk lagi.");return}
    body.heading("Edit profil")
    fun field(title:String,key:String):EditText{
        body.message(title);return input(title,u.str(key)).also{body.addView(it)}
    }
    val name=field("Nama tampilan","name")
    val user=field("@username","username")
    body.message("Email dari Google");body.addView(label(u.str("email"),16,true))
    var birthday=u.str("birthday")
    body.message("Tanggal lahir")
    val pick=button(birthday.ifEmpty{"Pilih tanggal"}){}
    pick.setOnClickListener{
        val d=runCatching{LocalDate.parse(birthday)}.getOrDefault(LocalDate.now().minusYears(18))
        val dialog=DatePickerDialog(this,{_,y,m,day->
            birthday=LocalDate.of(y,m+1,day).toString();pick.text=birthday
        },d.year,d.monthValue-1,d.dayOfMonth)
        dialog.datePicker.maxDate=System.currentTimeMillis()
        dialog.show()
    }
    body.addView(pick);body.gap()
    body.addView(button("Simpan perubahan",true){
        val n=name.text.toString().trim();val handle=user.text.toString().trim().removePrefix("@")
        if(n.length !in 1..64 || handle.length !in 2..32){toast("Nama 1–64 karakter dan username 2–32 karakter.");return@button}
        request("auth/profile",pack("name" to n,"username" to handle,"birthday" to birthday)){r->
            me=r.optJSONObject("data");toast("Profil diperbarui");onBackPressed()
        }
    })
}
fun MainActivity.chat(){
    body.heading("Chat global")
    val target=box();body.addView(target)
    messages(target,true)
}
fun MainActivity.messages(target:Box,full:Boolean,anime:Int=0,ep:Int=0){
    val global=anime==0
    val path=if(global)"chat/messages" else "anime/$anime/comments"
    val list=box()
    var page=1
    val token=epoch
    var fetching=false
    fun refresh(){
        if(fetching||epoch!=token)return
        fetching=true
        val skip=if(global)"?room=global&limit="+(if(full)"30" else "3") else "?episode=$ep&page=$page"
        request(path+skip,fail={
            fetching=false
            if(list.childCount<=1){list.removeAllViews();list.message(it);list.addView(button("Coba lagi"){refresh()})}
        }){r->
            fetching=false;list.removeAllViews()
            val items=if(global)r.rows("messages").asReversed() else r.rows()
            if(items.isEmpty())list.message(if(global)"Belum ada percakapan." else "Belum ada komentar untuk episode ini.")
            items.forEach{msg->
                val card=box().apply{background=rounded(soft);pad(12)}
                val name=msg.str("display_name",msg.str("username","Member"))
                card.addView(label(name,14,true,red));card.gap(4)
                val text=msg.str("text",msg.str("content","Lampiran"))
                val hidden=msg.optBoolean("is_spoiler")
                val content=label(if(hidden)"Spoiler · Sentuh untuk membuka" else text,15)
                if(!full)content.maxLines=2
                if(hidden)content.hit{content.text=text}
                card.addView(content)
                if(!global){
                    val like=button((if(msg.optBoolean("liked_by_me"))"♥ " else "♡ ")+msg.optInt("likes")){
                        if(!bridge.signed())toast("Masuk untuk menyukai komentar.")
                        else request(path+"/"+msg.optInt("id")+"/like",JSONObject()){refresh()}
                    }
                    card.addView(like,params(WRAP))
                }
                list.addView(card);list.gap(7)
            }
            if(!global && (items.size>=30||page>1)){
                val row=box(true)
                if(page>1)row.addView(button("Sebelumnya"){page--;refresh()})
                if(items.size>=30)row.addView(button("Selanjutnya"){page++;refresh()})
                list.addView(row)
            }
        }
    }
    if(full){
        if(bridge.signed()){
            val row=box(true)
            val field=input(if(global)"Tulis pesan" else "Komentar episode")
            row.addView(field,params(0,WRAP,1f));row.gap(6)
            val spoiler=CheckBox(this).apply{text="Tandai sebagai spoiler";setTextColor(ink)}
            val send=button("Kirim",true){}
            send.setOnClickListener{
                val text=field.text.toString().trim()
                if(text.isEmpty())return@setOnClickListener
                val payload=if(global)pack("room" to "global","text" to text)
                    else pack("episode_number" to ep,"content" to text,"is_spoiler" to spoiler.isChecked)
                send.isEnabled=false
                request(path,payload,fail={send.isEnabled=true;toast(it)}){
                    send.isEnabled=true;field.text.clear();spoiler.isChecked=false;hideKeyboard();page=1;refresh()
                }
            }
            row.addView(send);target.addView(row)
            if(!global)target.addView(spoiler)
        }else target.addView(button("Masuk untuk menulis"){bridge.login()})
        target.gap()
    }
    target.addView(list);list.message("Memuat…");refresh()
    if(global&&full)ui.postDelayed(object:Runnable{
        override fun run(){
            if(epoch!=token)return
            if(foregroundActive)refresh()
            ui.postDelayed(this,6000)
        }
    },6000)
}
