package com.zax.manifyanime
object Layout {
    fun columns(width:Int)=maxOf(3,(width-20)/111)
    fun posterHeight(width:Int)=maxOf(105,(width-30-9*(columns(width)-1))*3/(2*columns(width)))
    fun usableBottom(bars:Int,ime:Int)=maxOf(bars,ime)
    fun remaining(position:Int,duration:Int)=position>0 && (duration<=0 || position<duration-10)
    fun clock(seconds:Int) = "%d:%02d".format(java.util.Locale.ROOT,seconds/60,seconds%60)
}
