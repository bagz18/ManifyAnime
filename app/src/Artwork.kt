package com.zax.manifyanime
import android.graphics.*
import android.view.View
import android.content.Context
import android.webkit.*
import org.json.*

class NavIcon(c:Context,val glyph:Int,val tint:Int):View(c){
    override fun onDraw(canvas:Canvas){
        val scale=height/32f
        canvas.translate((width-24*scale)/2,4*scale);canvas.scale(scale,scale)
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{
            color=tint;style=Paint.Style.STROKE;strokeWidth=2f;strokeJoin=Paint.Join.ROUND;strokeCap=Paint.Cap.ROUND
        }
        fun lines(vararg points:Int){
            val path=Path()
            path.moveTo(points[0].toFloat(),points[1].toFloat())
            for(i in 2 until points.size step 2)path.lineTo(points[i].toFloat(),points[i+1].toFloat())
            canvas.drawPath(path,p)
        }
        when(glyph){
            0->lines(3,10,12,3,21,10,21,21,15,21,15,14,9,14,9,21,3,21,3,10)
            1->{canvas.drawCircle(10f,10f,7f,p);lines(15,15,21,21)}
            2->{canvas.drawRoundRect(3f,5f,21f,21f,3f,3f,p);lines(7,3,7,7);lines(17,3,17,7);lines(3,11,21,11);lines(8,16,11,16)}
            3->lines(5,3,19,3,19,21,12,16,5,21,5,3)
            4->{canvas.drawCircle(12f,8f,4f,p);canvas.drawArc(4f,15f,20f,27f,180f,180f,false,p)}
        }
    }
}
class Landscape(c:Context):View(c){
    override fun onDraw(canvas:Canvas){
        canvas.scale(width/140f,height/150f)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        p.color=0xffd94b2f.toInt()
        canvas.drawCircle(123f,76f,37f,p)
        p.color=0xfff9ead1.toInt();p.strokeWidth=2f
        canvas.drawLine(61f,72f,137f,72f,p);canvas.drawLine(84f,78f,111f,78f,p)
        fun ridge(color:Int,vararg coords:Int){
            val path=Path();path.moveTo(0f,150f)
            for(i in coords.indices step 2)path.lineTo(coords[i].toFloat(),coords[i+1].toFloat())
            path.lineTo(140f,150f);path.close();p.color=color;canvas.drawPath(path,p)
        }
        ridge(0xffb33e27.toInt(),0,122,44,98,63,110,103,79,122,94,140,83)
        ridge(0xff552e28.toInt(),0,128,62,111,89,121,140,98)
    }
}
// Read the v0.1 offline store once. No external script, network or native bridge.
fun MainActivity.migrate(){
    if(prefs.getBoolean("migrated",false))return
    val info=packageManager.getPackageInfo(packageName,0)
    if(info.firstInstallTime==info.lastUpdateTime){prefs.edit().putBoolean("migrated",true).apply();return}
    runCatching{
        val old=WebView(this)
        old.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;blockNetworkLoads=true;allowContentAccess=false;allowFileAccess=false}
        old.webViewClient=object:WebViewClient(){
            override fun onPageFinished(v:WebView,url:String){
                v.evaluateJavascript("JSON.stringify([localStorage.bookmarks,localStorage.watched,localStorage.night])"){res->
                    runCatching{
                        val a=JSONArray(JSONTokener(res).nextValue().toString())
                        for((i,key) in listOf("bookmarks","watched").withIndex()){
                            if(!a.isNull(i)){
                                val data=JSONObject(a.getString(i));val recent=read(key)
                                recent.keys().forEach{data.put(it,recent.get(it))}
                                store(key,data)
                            }
                        }
                        if(!a.isNull(2)&&!prefs.contains("night"))prefs.edit().putBoolean("night",a.getString(2)=="true").apply()
                        prefs.edit().putBoolean("migrated",true).apply()
                    }
                    old.destroy()
                }
            }
        }
        old.loadDataWithBaseURL("https://appassets.androidplatform.net/index.html","<html></html>","text/html","UTF-8",null)
    }
}
