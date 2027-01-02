package com.zax.manifyanime.play

import com.zax.manifyanime.data.Stream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** What stands in front of a video host says when the host behind it is gone. Asking again does not help, another address does. */
fun gone(code: Int) = code == 502 || code == 504 || code in 520..530

/** Asks for two bytes of a video. True when they come, false when the host is gone or silent, and null when it merely has objections, which the player deals with. */
suspend fun answers(s: Stream): Boolean? = withContext(Dispatchers.IO) {
    runCatching {
        val line = URL(s.url).openConnection() as HttpURLConnection
        try {
            line.connectTimeout = 5_000; line.readTimeout = 5_000
            s.manners.forEach { (k, v) -> line.setRequestProperty(k, v) }; line.setRequestProperty("Range", "bytes=0-1")
            val code = line.responseCode
            if (code in 200..299) true else if (gone(code)) false else null
        } finally { line.disconnect() }
    }.getOrDefault(false)
}
