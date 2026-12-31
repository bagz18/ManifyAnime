package com.zax.manifyanime;

import android.content.*;
import android.net.Uri;

import android.util.Base64;
import android.security.keystore.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.security.*;
import java.security.spec.*;
import javax.crypto.*;
import javax.crypto.spec.*;

public final class Bridge {
  static final String BASE="https://api-anime.zax.biz.id/keiplay/v1/";
  final MainActivity app;
  final SharedPreferences prefs;
  final ExecutorService pool=Executors.newFixedThreadPool(4);
  final ExecutorService progress=Executors.newSingleThreadExecutor();
  final String guest;
  private volatile String session="";
  
  private KeyPair recipient;
  private static final int URL_FLAGS=Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP;
  Bridge(MainActivity activity) {
    app=activity;
    prefs=app.getSharedPreferences("manify-session",Context.MODE_PRIVATE);
    guest=prefs.getString("guest",UUID.randomUUID().toString());
    prefs.edit().putString("guest",guest).apply();
    try{
      if(prefs.contains("session")){
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,storageKey(),new GCMParameterSpec(128,decode(prefs.getString("iv",""))));
        session=new String(c.doFinal(decode(prefs.getString("session",""))),StandardCharsets.UTF_8);
      }
    }catch(Exception invalid){forget();}
  }
  private SecretKey storageKey() throws Exception {
    String alias="manify-login";
    KeyStore store=KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if(store.containsAlias(alias)) return (SecretKey)store.getKey(alias,null);
    KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
    gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
    return gen.generateKey();
  }
  static byte[] decode(String s){return Base64.decode(s,Base64.DEFAULT);}
  static String encode(byte[] b){return Base64.encodeToString(b,Base64.NO_WRAP);}
  private void remember(String token)throws Exception{
    if(token.isEmpty())throw new IOException();
    Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE,storageKey());
    prefs.edit().putString("iv",encode(c.getIV())).putString("session",encode(c.doFinal(token.getBytes(StandardCharsets.UTF_8)))).apply();
    session=token;
  }
  private void forget(){session="";prefs.edit().remove("session").remove("iv").remove("verifier").remove("state").apply();}
  static JSONObject obj(Object... values){
    JSONObject o=new JSONObject();
    try{for(int i=0;i<values.length;i+=2)o.put((String)values[i],values[i+1]);}catch(JSONException ignored){}
    return o;
  }
  static final class UserError extends IOException{ UserError(String message){super(message);} }
  static String reason(Exception ex){return ex instanceof UserError?ex.getMessage():"Koneksi gagal. Coba lagi.";}
  JSONObject http(String route,JSONObject body)throws Exception{
    if(!route.matches("[A-Za-z0-9_?&=+%./~-]+")||route.contains("..")||route.startsWith("/"))throw new IOException();
    String bearer=session;
    HttpURLConnection c=(HttpURLConnection)new URL(BASE+route).openConnection();
    c.setConnectTimeout(10000);c.setReadTimeout(route.contains("streams")?50000:16000);
    c.setInstanceFollowRedirects(false);c.setUseCaches(false);
    c.setRequestProperty("Accept","application/json");
    c.setRequestProperty("X-Guest-Device-Hash",guest);
    c.setRequestProperty("X-Device-Id",guest);
    c.setRequestProperty("User-Agent","ManifyAnime/0.2 Android");
    if(!bearer.isEmpty()) c.setRequestProperty("Authorization","Bearer "+bearer);
    try{
      if(body!=null){
        c.setRequestMethod(route.equals("auth/profile")?"PATCH":"POST");c.setDoOutput(true);
        c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
      }
      int status=c.getResponseCode();
      if(status==401 && !bearer.isEmpty() && bearer.equals(session)){
        forget();app.send("session",obj("signed",false));
        throw new UserError("Sesi berakhir. Masuk kembali.");
      }
      InputStream input=status>=400?c.getErrorStream():c.getInputStream();
      if(input==null)throw new IOException();
      try(InputStream in=input; ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(out.size()+n>4000000)throw new IOException();out.write(buf,0,n);}
        JSONObject json=new JSONObject(out.toString("UTF-8"));
        if(status!=200 && status!=201 || !json.optBoolean("success",true))
          throw new UserError(status>=500?"Layanan sedang sibuk.":json.optString("message",json.optString("detail","Permintaan gagal ("+status+").")));
        return json;
      }
    }finally{c.disconnect();}
  }
  String accountKey(){try{return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(session.getBytes(StandardCharsets.UTF_8)),URL_FLAGS);}catch(Exception e){throw new IllegalStateException(e);}}
  public boolean signed(){return !session.isEmpty();}
  public void login(){
    try{
      byte[] random=new byte[32];new SecureRandom().nextBytes(random);
      String verifier=Base64.encodeToString(random,URL_FLAGS);
      String state="ma1_"+Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.UTF_8)),URL_FLAGS);
      prefs.edit().putString("verifier",verifier).putString("state",state).putLong("since",System.currentTimeMillis()).apply();
      app.runOnUiThread(()->{
        try{ app.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://zax.biz.id/keiplay-login/oauth?app_state="+state))); }
        catch(Exception ex){app.send("error",obj("message","Browser tidak tersedia."));}
      });
    }catch(Exception ex){app.send("error",obj("message","Tidak dapat memulai login."));}
  }
  void callback(Uri uri){
    if(uri==null||!"com.zax.manifyanime".equals(uri.getScheme())||!"auth-callback".equals(uri.getHost()))return;
    String state=uri.getQueryParameter("state"),code=uri.getQueryParameter("code");
    if(state==null||code==null||!state.equals(prefs.getString("state",null))||System.currentTimeMillis()-prefs.getLong("since",0)>600000){
      app.send("error",obj("message","Sesi login tidak cocok. Coba lagi."));return;
    }
    String verifier=prefs.getString("verifier","");
    prefs.edit().remove("state").remove("verifier").apply();
    pool.execute(()->{
      try{
        JSONObject auth=http("auth/exchange",obj("code",code,"state",state,"verifier",verifier));
        remember(auth.getString("token"));
        app.send("session",obj("signed",true));
      }catch(Exception e){app.send("error",obj("message",reason(e)));}
    });
  }
  synchronized JSONObject media(int anime,int episode)throws Exception{
    if(!signed()){
      JSONObject quota=http("guest/keys/consume",obj("anime_id",anime,"episode_id",episode)).getJSONObject("data");
      if(!quota.getBoolean("allowed"))throw new UserError("Kunci tamu habis. Coba lagi dalam "+quota.optInt("cooldown_seconds")+" detik.");
    }
    if(recipient==null){
      KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);recipient=g.generateKeyPair();
    }
    JSONObject box=http("android/episode/"+episode+"/streams",obj("recipient",encode(recipient.getPublic().getEncoded()))).getJSONObject("data");
    Cipher rsa=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
    rsa.init(Cipher.DECRYPT_MODE,recipient.getPrivate(),new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA256,PSource.PSpecified.DEFAULT));
    byte[] key=rsa.doFinal(decode(box.getString("wrapped")));
    Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
    aes.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,decode(box.getString("iv"))));
    aes.updateAAD(("manify:episode:"+episode).getBytes(StandardCharsets.UTF_8));
    return new JSONObject(new String(aes.doFinal(decode(box.getString("body"))),StandardCharsets.UTF_8));
  }
  public void logout(){try{http("auth/logout",obj());}catch(Exception ignored){}finally{forget();}}
  void save(JSONObject item,int seconds,int duration){
    String identity=session;
    JSONObject progressData=obj("anime_id",item.optInt("anime_id"),"episode_id",item.optInt("episode_id"),
      "progress_seconds",seconds,"duration_seconds",duration);
    if(!identity.isEmpty())progress.execute(()->{
      if(!identity.equals(session))return;
      try{http("user/history",progressData);}
      catch(Exception e){app.send("syncError",obj());}
    });
  }
  void shutdown(){pool.shutdown();progress.shutdown();}
}
