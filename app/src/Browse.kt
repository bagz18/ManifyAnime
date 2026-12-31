package com.zax.manifyanime
import android.graphics.*
import android.graphics.drawable.*
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.*
import java.time.*
import java.time.format.*
import java.util.Locale

fun MainActivity.strip(parent:Box):Box{
    val scrollRow=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
    val row=box(true);scrollRow.addView(row);parent.addView(scrollRow)
    return row
}
fun MainActivity.grid(parent:Box,items:List<JSONObject>,episode:Boolean=false){
    val columns=Layout.columns(resources.configuration.screenWidthDp)
    val height=dp(Layout.posterHeight(resources.configuration.screenWidthDp))
    items.chunked(columns).forEach{group->
        val row=box(true).apply{gravity=Gravity.TOP}
        repeat(columns){i->
            if(i>0)row.gap(9)
            val col=box()
            group.getOrNull(i)?.let{a->
                val cover=FrameLayout(this)
                cover.addView(photo(a.str("poster_url")),FrameLayout.LayoutParams(MATCH,MATCH))
                if(episode){
                    val ep=label("Ep "+a.str("episode_number"),11,true,Color.WHITE).apply{
                        background=rounded(0xed18211f.toInt(),7);pad(6,4)
                    }
                    cover.addView(ep,FrameLayout.LayoutParams(WRAP,WRAP,Gravity.BOTTOM or Gravity.START).apply{setMargins(dp(6),0,0,dp(6))})
                }
                col.addView(cover,params(MATCH,height));col.gap(6)
                col.addView(label(a.title(),13,true).apply{maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END})
                col.hit{openDetail(a.aid())}
            }
            row.addView(col,params(0,WRAP,1f))
        }
        parent.addView(row);parent.gap(14)
    }
}
fun MainActivity.openDetail(id:Int)=push("detail",pack("id" to id))
fun MainActivity.animeRow(parent:Box,a:JSONObject,sub:String,action:()->Unit){
    val row=box(true);row.pad(0,7)
    row.addView(photo(a.str("poster_url"),10),params(dp(52),dp(70)));row.gap()
    val col=box();col.addView(label(a.title(),15,true).apply{maxLines=2});col.gap(4)
    col.addView(label(sub,13,false,muted))
    row.addView(col,params(0,WRAP,1f));row.addView(label("›",23,false,muted))
    row.hit(action);parent.addView(row)
}
fun MainActivity.spot(items:List<JSONObject>){
    if(items.isEmpty())return
    val h=dp((resources.configuration.screenWidthDp*.79f).toInt().coerceIn(270,426))
    val row=box(true);val side=box()
    val hero=FrameLayout(this)
    row.addView(hero,params(0,h,1.62f));row.gap(10);row.addView(side,params(0,h,1f))
    val date=nowWib()
    val cal=FrameLayout(this).apply{background=rounded(0xfff1dfbf.toInt(),19);clipToOutline=true;hit{tab("schedule")}}
    cal.addView(Landscape(this))
    val dateBox=box().apply{pad(11)}
    val brown=0xff42251c.toInt()
    dateBox.addView(label(date.format(DateTimeFormatter.ofPattern("EEEE",Locale("id","ID"))),13,true,brown))
    dateBox.addView(label(date.dayOfMonth.toString(),33,true,brown))
    dateBox.addView(label(date.format(DateTimeFormatter.ofPattern("MMM yyyy",Locale("id","ID"))),12,true,brown))
    cal.addView(dateBox)
    cal.addView(label("Jadwal  ↗",12,true,brown).apply{pad(8,5);background=rounded(0xfffff8e9.toInt(),8)},
      FrameLayout.LayoutParams(WRAP,WRAP,Gravity.BOTTOM).apply{setMargins(dp(10),0,0,dp(9))})
    side.addView(cal,params(MATCH,0,1.2f));side.gap(10)
    val party=box().apply{
        background=rounded(0xff203631.toInt(),19);pad(12);hit{push("party")}
        addView(label("◉   ◉   ◉",18,true,0xffffd494.toInt()),params(MATCH,0,1f))
        addView(label("Nonton\nbareng",18,true,Color.WHITE))
    }
    side.addView(party,params(MATCH,0,1f))
    fun draw(i:Int){
        val a=items[i];hero.removeAllViews()
        hero.addView(photo(a.str("poster_url"),19),FrameLayout.LayoutParams(MATCH,MATCH))
        val shade=box().apply{
            background=GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,intArrayOf(0xef101514.toInt(),0x00101514)).apply{cornerRadius=dp(19).toFloat()}
            gravity=Gravity.BOTTOM;pad(12)
            addView(label(a.title(),21,true,Color.WHITE).apply{maxLines=3;ellipsize=android.text.TextUtils.TruncateAt.END})
            gap(5);addView(label(a.str("type")+"  ·  "+a.optInt("episode_count")+" episode",12,true,Color.WHITE))
        }
        hero.addView(shade,FrameLayout.LayoutParams(MATCH,h*2/3,Gravity.BOTTOM))
        hero.addView(label("SPOTLIGHT",10,true,Color.WHITE).apply{pad(9,6);background=rounded(0xd81c2422.toInt(),8)},FrameLayout.LayoutParams(WRAP,WRAP).apply{setMargins(dp(9),dp(9),0,0)})
        hero.hit{openDetail(a.aid())}
        if(items.size>1)hero.addView(button("›"){draw((i+1)%items.size)}.apply{
            textSize=27f;contentDescription="Sorotan berikutnya";setTextColor(Color.WHITE);background=rounded(0xa518211e.toInt(),24);pad(0)
        },FrameLayout.LayoutParams(dp(48),dp(48),Gravity.END or Gravity.CENTER_VERTICAL))
    }
    draw(0);body.addView(row)
}
fun MainActivity.home(){
    val header=box(true)
    header.addView(ImageView(this).apply{setImageResource(applicationInfo.icon)},params(dp(35),dp(35)));header.gap(8)
    header.addView(label("Manify Anime",22,true).apply{letterSpacing=-.04f},params(0,WRAP,1f))
    header.addView(button("Acak"){
        request("catalog?limit=60"){r->r.rows().randomOrNull()?.let{openDetail(it.aid())}}
    })
    body.addView(header);body.gap()
    load("home","home"){response->
        val d=response.getJSONObject("data")
        spot(d.rows("spotlight"))
        val resume=box();body.addView(resume);history(resume,false)
        body.heading("Baru diperbarui","Semua"){push("search")}
        grid(body,d.rows("latest_episodes").distinctBy{it.aid()}.take(9),true)
        body.heading("Genre")
        val genres=box();body.addView(genres)
        fun show(names:List<String>){
            genres.removeAllViews()
            val strip=strip(genres)
            names.chunked(2).forEach{pair->
                val col=box()
                pair.forEach{g->col.addView(button(g){push("search",pack("genre" to g))},params());col.gap(6)}
                strip.addView(col);strip.gap(6)
            }
        }
        val local=(d.rows("spotlight")+d.rows("popular_anime")).flatMap{a->
            val arr=a.optJSONArray("genres")?:JSONArray();(0 until arr.length()).map{arr.optString(it)}
        }.distinct()
        show(local)
        request("genres",fail={}){r->if(r.rows().isNotEmpty())show(r.rows().map{it.str("name")})}
        body.heading("Anime tamat","Semua"){push("finished")}
        grid(body,d.rows("completed_anime").take(6))
        val lb=box();body.addView(lb);ranks(lb,false)
        body.heading("Chat global","Buka"){push("chat")}
        val chat=box();body.addView(chat);messages(chat,false)
        body.heading("Populer")
        grid(body,d.rows("popular_anime").take(6))
        body.addView(button("Muat ulang beranda"){render()})
        body.gap()
    }
}
fun MainActivity.search(){
    val args=screen.arg
    val genre=args.str("genre")
    body.addView(label(genre.ifEmpty{"Jelajah"},27,true));body.gap()
    val row=box(true)
    val query=input("Cari judul anime",args.str("q"))
    fun submit(){args.put("q",query.text.toString().trim());screen.y=0;render()}
    query.imeOptions=EditorInfo.IME_ACTION_SEARCH
    query.setOnEditorActionListener{_,id,_->if(id==EditorInfo.IME_ACTION_SEARCH){submit();true}else false}
    row.addView(query,params(0,WRAP,1f));row.gap(6);row.addView(button("Cari",true){submit()})
    body.addView(row);body.gap()
    val list=strip(body)
    val sort=args.str("sort","updated")
    listOf("updated" to "Baru","popular" to "Populer","score" to "Skor","title" to "A–Z").forEach{(id,s)->
        list.addView(button(s,id==sort){args.put("sort",id);submit()});list.gap(6)
    }
    body.gap()
    fun page(i:Int){
        val busy=label("Memuat…");body.addView(busy)
        request("catalog?q="+encoded(args.str("q"))+"&genre="+encoded(genre)+"&order_by="+sort+"&page="+i+"&limit=24",fail={
            body.removeView(busy);body.message(it);body.addView(button("Coba lagi"){render()})
        }){r->
            body.removeView(busy);grid(body,r.rows())
            if(r.rows().isEmpty())body.message("Tidak ada judul yang cocok.")
            if(i<(r.optJSONObject("pagination")?.optInt("total_pages")?:1)){
                val more=box();body.addView(more)
                more.addView(button("Muat lebih banyak"){body.removeView(more);page(i+1)})
            }
        }
    }
    page(1)
}
fun MainActivity.schedule(){
    val now=nowWib()
    body.heading("Jadwal","Segarkan"){render()}
    body.message("Estimasi subtitle Indonesia · WIB")
    val pills=strip(body);val output=box();body.addView(output)
    load("schedule","schedule"){r->
        val data=r.getJSONObject("data")
        val day=DateTimeFormatter.ofPattern("EEEE",Locale("id","ID"))
        val buttons=mutableListOf<TextView>()
        fun choose(n:Int){
            buttons.forEachIndexed{i,b->b.background=rounded(if(i==n)0xffb73822.toInt() else soft);b.setTextColor(if(i==n)Color.WHITE else ink)}
            output.removeAllViews()
            val name=now.plusDays(n.toLong()).format(day)
            output.heading(name)
            val rows=data.rows(name)
            if(rows.isEmpty())output.message("Belum ada jadwal untuk hari ini.")
            rows.forEach{a->animeRow(output,a,a.str("release_time","Belum pasti")+(if(a.str("release_time").isEmpty())"" else " WIB")+(if(a.optInt("next_episode")>0)" · Ep "+a.optInt("next_episode") else "")){openDetail(a.aid())}}
        }
        for(i in 0..6){
            val d=now.plusDays(i.toLong())
            val b=button(d.format(day).take(3)+"\n"+d.dayOfMonth){choose(i)}
            pills.addView(b);pills.gap(5);buttons.add(b)
        }
        choose(0)
    }
}
fun MainActivity.saved(){
    body.heading("Koleksi")
    val marks=read("bookmarks")
    val items=marks.keys().asSequence().map{marks.getJSONObject(it)}.sortedByDescending{it.optLong("saved")}.toList()
    if(items.isEmpty())body.message("Simpan anime dari halaman detail agar tampil di sini.")
    else grid(body,items)
    history(body,true)
}
