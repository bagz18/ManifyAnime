package com.zax.manifyanime.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** One set drawn for this app: 24 unit grid, 2.1 unit round stroke to echo the logo's rounded ends. */
object Icons {
    private fun make(name: String, line: String = "", solid: String = "") = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            if (solid.isNotEmpty()) addPath(addPathNodes(solid), fill = SolidColor(Color.Black))
            if (line.isNotEmpty()) addPath(addPathNodes(line), stroke = SolidColor(Color.Black), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val Box by make("box", "M6 3.5h12a2.5 2.5 0 0 1 2.5 2.5v12a2.5 2.5 0 0 1-2.5 2.5H6A2.5 2.5 0 0 1 3.5 18V6A2.5 2.5 0 0 1 6 3.5zM13 3.500v17M13 11.500h7.500")
    val Search by make("search", "M10.500 4a6.500 6.500 0 1 0 0 13a6.500 6.500 0 1 0 0-13zM15.500 15.500l5 5")
    val Calendar by make("calendar", "M6 5h12a2.500 2.500 0 0 1 2.500 2.500V18a2.500 2.500 0 0 1-2.500 2.500H6A2.500 2.500 0 0 1 3.500 18V7.500A2.500 2.500 0 0 1 6 5zM3.500 10.500h17M8 2.500v4M16 2.500v4")
    val Shelf by make("shelf", "M7 3.500h10a2 2 0 0 1 2 2V20.500l-7-4.500l-7 4.500V5.500a2 2 0 0 1 2-2z")
    val ShelfFull by make("shelf-full", "M7 3.500h10a2 2 0 0 1 2 2V20.500l-7-4.500l-7 4.500V5.500a2 2 0 0 1 2-2z", "M7 3.500h10a2 2 0 0 1 2 2V20.500l-7-4.500l-7 4.500V5.500a2 2 0 0 1 2-2z")
    val Person by make("person", "M12 3.500a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM4.500 20.500c.5-4 3.500-6 7.500-6s7 2 7.500 6")
    val People by make("people", "M9 4.500a3.500 3.500 0 1 0 0 7a3.500 3.500 0 1 0 0-7zM2.500 20c.4-3.600 3-5.500 6.500-5.500s6.100 1.900 6.500 5.500M16 4.800a3.500 3.500 0 0 1 0 6.400M18 14.900c2 .7 3.200 2.400 3.500 5.100")
    val Play by make("play", solid = "M7 4.600v14.800c0 1.200 1.300 1.900 2.300 1.300l11.300-7.400c.9-.6.9-2 0-2.600L9.300 3.300C8.300 2.700 7 3.400 7 4.600z")
    val Pause by make("pause", solid = "M7.500 4h1.500a1.500 1.500 0 0 1 1.500 1.500v13a1.500 1.500 0 0 1-1.500 1.500H7.500a1.500 1.500 0 0 1-1.500-1.500v-13A1.500 1.500 0 0 1 7.500 4zM15 4h1.500A1.500 1.500 0 0 1 18 5.500v13a1.500 1.500 0 0 1-1.500 1.500H15a1.500 1.500 0 0 1-1.500-1.500v-13A1.500 1.500 0 0 1 15 4z")
    val Next by make("next", "M19 5v14", "M5 5.700v12.600c0 1 1.100 1.600 1.900 1l8.700-6.300c.7-.5.7-1.500 0-2L6.900 4.700C6.100 4.100 5 4.700 5 5.700z")
    val Previous by make("previous", "M5 5v14", "M19 5.700v12.600c0 1-1.100 1.600-1.900 1l-8.700-6.300c-.7-.5-.7-1.500 0-2l8.700-6.300c.8-.6 1.900 0 1.900 1z")
    val Rewind by make("rewind", "M11 5l-7 7l7 7M20 5l-7 7l7 7")
    val Skip by make("skip", "M13 5l7 7l-7 7M4 5l7 7l-7 7")
    val Replay by make("replay", "M4 4.500v5h5M4.500 9.500a8 8 0 1 1-.5 4")
    val Back by make("back", "M14.500 5l-7 7l7 7")
    val Forward by make("forward", "M9.500 5l7 7l-7 7")
    val Expand by make("expand", "M4 9V6a2 2 0 0 1 2-2h3M20 9V6a2 2 0 0 0-2-2h-3M4 15v3a2 2 0 0 0 2 2h3M20 15v3a2 2 0 0 1-2 2h-3")
    val Shrink by make("shrink", "M9 4v3a2 2 0 0 1-2 2H4M15 4v3a2 2 0 0 0 2 2h3M9 20v-3a2 2 0 0 0-2-2H4M15 20v-3a2 2 0 0 1 2-2h3")
    val Fill by make("fill", "M5 6h14a1.500 1.500 0 0 1 1.500 1.500v9A1.500 1.500 0 0 1 19 18H5a1.500 1.500 0 0 1-1.500-1.500v-9A1.500 1.500 0 0 1 5 6zM9.500 9.500L7 12l2.500 2.500M14.500 9.500L17 12l-2.500 2.500")
    val Tune by make("tune", "M4 7h9M18 7h2M4 17h2M11 17h9M15.500 4.700a2.300 2.300 0 1 0 0 4.600a2.300 2.300 0 1 0 0-4.600zM8.500 14.700a2.300 2.300 0 1 0 0 4.600a2.300 2.300 0 1 0 0-4.600z")
    val Speed by make("speed", "M4.500 18.500a9 9 0 1 1 15 0M12 14l4-5")
    val Lock by make("lock", "M7 10.500h10a2 2 0 0 1 2 2V18.500a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V12.500a2 2 0 0 1 2-2zM8 10.500V7.500a4 4 0 0 1 8 0v3")
    val Check by make("check", "M4.500 12.500l5 5l10-11")
    val Close by make("close", "M5.500 5.500l13 13M18.500 5.500l-13 13")
    val Heart by make("heart", "M12 20C5 15.500 3 12 3 8.800A4.800 4.800 0 0 1 12 6.700a4.800 4.800 0 0 1 9 2.100C21 12 19 15.500 12 20z")
    val HeartFull by make("heart-full", "M12 20C5 15.500 3 12 3 8.800A4.800 4.800 0 0 1 12 6.700a4.800 4.800 0 0 1 9 2.100C21 12 19 15.500 12 20z", "M12 20C5 15.500 3 12 3 8.800A4.800 4.800 0 0 1 12 6.700a4.800 4.800 0 0 1 9 2.100C21 12 19 15.500 12 20z")
    val Dice by make("dice", "M7 3.500h10A3.500 3.500 0 0 1 20.500 7v10a3.500 3.500 0 0 1-3.500 3.500H7A3.500 3.500 0 0 1 3.500 17V7A3.500 3.500 0 0 1 7 3.500z", "M8.500 7a1.500 1.500 0 1 0 0 3a1.500 1.500 0 1 0 0-3zM15.500 14a1.500 1.500 0 1 0 0 3a1.500 1.500 0 1 0 0-3zM12 10.500a1.500 1.500 0 1 0 0 3a1.500 1.500 0 1 0 0-3z")
    val Chat by make("chat", "M6 4h12a2.500 2.500 0 0 1 2.500 2.500V14a2.500 2.500 0 0 1-2.500 2.500h-6L7 20.500V16.500H6A2.500 2.500 0 0 1 3.500 14V6.500A2.500 2.500 0 0 1 6 4z")
    val Send by make("send", "M4 11.500L20 4l-5.500 16l-3.500-6.500zM11 13.500L20 4")
    val Star by make("star", solid = "M12 2.800c.4 0 .7.200.9.600l2.300 4.900l5.300.7c.9.100 1.200 1.200.6 1.800l-3.900 3.700l1 5.300c.2.900-.7 1.500-1.500 1.100L12 18.300l-4.700 2.600c-.8.4-1.700-.2-1.500-1.100l1-5.300l-3.900-3.700c-.6-.6-.3-1.700.6-1.800l5.300-.7l2.300-4.900c.2-.4.500-.6.900-.6z")
    val Sort by make("sort", "M8 4v16M4 16l4 4l4-4M16 20V4M12 8l4-4l4 4")
    val Share by make("share", "M12 15V3.500M7.500 8L12 3.500L16.500 8M5 12v6.500a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V12")
    val Key by make("key", "M8 11.500a4.500 4.500 0 1 0 0 9a4.500 4.500 0 1 0 0-9zM11.500 12.500L20 4M16 8l3 3")
    val Trophy by make("trophy", "M7.500 4h9v6a4.500 4.500 0 0 1-9 0zM7.500 6H4c0 3 1 5 4 5.500M16.500 6H20c0 3-1 5-4 5.500M12 14.500V20M8 20.500h8")
    val Pip by make("pip", "M20.500 10.500V7A2.500 2.500 0 0 0 18 4.500H6A2.500 2.500 0 0 0 3.500 7v9A2.500 2.500 0 0 0 6 18.500h4", "M14.500 13h5a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-5a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2z")
    val Volume by make("volume", "M4 9.500h3l5-4.500v14l-5-4.500H4zM16 9a4.500 4.500 0 0 1 0 6M18.500 6a8.500 8.500 0 0 1 0 12")
    val Sun by make("sun", "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M5.300 18.700l1.400-1.400M17.300 6.700l1.400-1.400")
    val Loop by make("loop", "M17 3.500l3 3l-3 3M20 6.500H8a4 4 0 0 0-4 4v.5M7 20.500l-3-3l3-3M4 17.500h12a4 4 0 0 0 4-4V13")
    val Offline by make("offline", "M3.500 3.500l17 17M8.500 14.700a5 5 0 0 1 3.200-1.400M5 11.200a10 10 0 0 1 3.800-2.500M13 8.200a10 10 0 0 1 6 3M12 18.500h.01")
    val Befriend by make("befriend", "M9.500 4a3.700 3.700 0 1 0 0 7.400a3.700 3.700 0 1 0 0-7.400zM2.800 20c.4-3.700 3-5.500 6.700-5.500c2 0 3.700.5 4.900 1.600M18.500 12.500v7M15 16h7")
    val Bell by make("bell", "M12 3.500a6 6 0 0 0-6 6c0 5-2 6-2 7.500h16c0-1.500-2-2.500-2-7.500a6 6 0 0 0-6-6zM9.800 20.300h4.400")
    val Block by make("block", "M12 3.500a8.500 8.500 0 1 0 0 17a8.500 8.500 0 1 0 0-17zM6 6l12 12")
    val Sticker by make("sticker", "M7 3.500h10A3.500 3.500 0 0 1 20.500 7v6.500l-7 7H7A3.500 3.500 0 0 1 3.500 17V7A3.500 3.500 0 0 1 7 3.500zM20.500 13.500H17a3.500 3.500 0 0 0-3.500 3.500v3.500M8.500 9v.5M14.500 9v.5M8.500 13c1 1.300 2.300 1.800 4 1.500")
    val Picture by make("picture", "M6.500 4h11A2.500 2.500 0 0 1 20 6.500v11a2.500 2.500 0 0 1-2.500 2.500h-11A2.500 2.500 0 0 1 4 17.500v-11A2.500 2.500 0 0 1 6.500 4zM4.500 16.500l4.500-4.500l7.500 7.500M15 8.500v.1")
    val Mail by make("mail", "M5.500 5h13A2.500 2.500 0 0 1 21 7.500v9a2.500 2.500 0 0 1-2.500 2.500h-13A2.500 2.500 0 0 1 3 16.500v-9A2.500 2.500 0 0 1 5.500 5zM3.800 7.800L12 13.200l8.200-5.400")
    val Crown by make("crown", "M4.500 19h15M5 15.500L3.500 7.500l5 3.500L12 5l3.500 6l5-3.500l-1.500 8z")
    val Exit by make("exit", "M10 4H7a2.500 2.500 0 0 0-2.500 2.500v11A2.500 2.500 0 0 0 7 20h3M15 8l4 4l-4 4M19 12H10")
    val Thumb by make("thumb", "M7.500 10.500L11 3.800c1.700 0 2.700 1.200 2.500 2.800L13 10h5a2.200 2.200 0 0 1 2.200 2.600l-1 5.600a2.200 2.200 0 0 1-2.200 1.800H7.500zM7.500 10.500H4.800a1 1 0 0 0-1 1V19a1 1 0 0 0 1 1h2.700")
    val Reply by make("reply", "M9.500 5L4 10.500l5.500 5.500M4.500 10.500h9a6.500 6.500 0 0 1 6.500 6.500V19.500")
    val More by make("more", solid = "M5 10.200a1.800 1.800 0 1 0 0 3.600a1.800 1.800 0 1 0 0-3.600zM12 10.200a1.800 1.800 0 1 0 0 3.600a1.800 1.800 0 1 0 0-3.600zM19 10.200a1.800 1.800 0 1 0 0 3.600a1.800 1.800 0 1 0 0-3.600z")
    val Trash by make("trash", "M4.500 6.800h15M9 6.500V4.500a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M6.500 7l.8 11.700a2 2 0 0 0 2 1.800h5.400a2 2 0 0 0 2-1.800L17.500 7M10.200 11v5.500M13.800 11v5.500")
    val Flag by make("flag", "M5.500 21V3.800M5.500 4.500h12.500l-3 4.300l3 4.300H5.500")
    val Copy by make("copy", "M10 8.500h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2zM4 15.500V5.500a2 2 0 0 1 2-2h9.500")
    val Down by make("down", "M12 3.500v11.500M7 10.300l5 5l5-5M5 20.300h14")
    val Pencil by make("pencil", "M4 20l1-4.500L16 4.500a2 2 0 0 1 2.800 0l.7.700a2 2 0 0 1 0 2.800L8.500 19zM14 6.500l3.500 3.500")
}
