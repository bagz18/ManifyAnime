import com.zax.manifyanime.Layout;
public final class Checks {
 public static void main(String[] args){
   Layout ui=Layout.INSTANCE;
   for(int width:new int[]{280,320,360,390,411,480,600,720,820,1080}){
      int count=ui.columns(width), available=width-30-(count-1)*9;
      int item=available/count;
      if(count<3 || item<48 || Math.abs(ui.posterHeight(width)-1.5*item)>2) throw new AssertionError(width);
      System.out.println(width+" dp : "+count+" posters, "+item+" x "+ui.posterHeight(width));
   }
   for(int sys:new int[]{0,16,24,48,64,92})for(int ime:new int[]{0,228,360}){
      int bottom=ui.usableBottom(sys,ime);
      if(bottom!=Math.max(sys,ime))throw new AssertionError("insets");
   }
   if(!ui.remaining(60,1200)||ui.remaining(0,1200)||ui.remaining(1198,1200)||!ui.remaining(36,0))throw new AssertionError("resume");
   if(!ui.clock(385).equals("6:25"))throw new AssertionError("time");
   System.out.println("PASS 10 widths, 18 system bar and IME combinations, 5 playback checks");
 }
}
