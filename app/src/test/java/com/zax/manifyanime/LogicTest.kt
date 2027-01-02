package com.zax.manifyanime

import com.zax.manifyanime.data.*
import com.zax.manifyanime.play.mimeOf
import com.zax.manifyanime.ui.COLUMNS
import com.zax.manifyanime.ui.Swatch
import com.zax.manifyanime.ui.Trays
import com.zax.manifyanime.ui.fit
import com.zax.manifyanime.ui.wish
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class LogicTest {
    @Test fun everyTrayFillsItsBoxExactly() = Trays.all.forEach { (name, cells) ->
        val height = cells.maxOf { it.y + it.h }
        val used = Array(height) { IntArray(COLUMNS) }
        cells.forEach { t -> for (y in t.y until t.y + t.h) for (x in t.x until t.x + t.w) used[y][x]++ }
        used.forEachIndexed { y, row -> row.forEachIndexed { x, n -> assertEquals("$name at column $x, row $y", 1, n) } }
    }

    private fun line(id: Long, by: Int, text: String) = com.zax.manifyanime.data.Remark(id, by, "x", text = text)
    @Test fun aLineKeepsItsPlaceWhenTheServerAnswers() {
        val l = com.zax.manifyanime.ui.Lines()
        l.take(listOf(line(1, 2, "a"), line(2, 3, "b"))); assertFalse("what was there makes no entrance", l.fresh(l.list[0]))
        val temp = l.send(line(0, 5, "halo")); val own = l.list.first(); assertEquals("halo", own.text); assertTrue(l.fresh(own)); l.shown(own)
        // Its echo comes in before the answer does
        l.add(line(3, 5, "halo"), 5); assertEquals(listOf("halo", "b", "a"), l.list.map { it.text }); assertEquals(l.key(own), l.key(l.list.first())); assertFalse(l.fresh(l.list.first()))
        l.sent(temp, line(3, 5, "halo")); assertEquals(3, l.list.size)
        l.add(line(4, 2, "c"), 5); assertTrue(l.fresh(l.list.first()))
        l.take(listOf(line(1, 2, "a"), line(3, 5, "halo"), line(4, 2, "c"))); assertEquals("taken down elsewhere", listOf(4L, 3L, 1L), l.list.map { it.id })
        l.sent(l.send(line(0, 5, "gagal")), null); assertEquals(3, l.list.size)
    }
    @Test fun peopleAndWhatTheyAreDoing() {
        fun t(name: String) = com.zax.manifyanime.data.Typist(1, name, "", false, 0)
        assertEquals("Nara sedang mengetik", com.zax.manifyanime.data.writing(listOf(t("Nara"))))
        assertEquals("Nara dan Arga sedang mengetik", com.zax.manifyanime.data.writing(listOf(t("Nara"), t("Arga"))))
        assertEquals("Nara dan 2 lainnya sedang mengetik", com.zax.manifyanime.data.writing(listOf(t("Nara"), t("Arga"), t("Sekar"))))
        assertEquals("dm:2_9", com.zax.manifyanime.data.roomOf(9, 2))
        assertEquals(.24f, com.zax.manifyanime.data.Bond(3, "Akrab", 210, 150, 400).share, .001f); assertEquals(1f, com.zax.manifyanime.data.Bond(5, "Sejiwa", 2000, 1000, 0).share, 0f)
        val said = com.zax.manifyanime.data.said("Yuk nonton!\n[WATCH_PARTY:KP-7XK2QD|824|One Piece|5|https://a.test/b.webp]") as com.zax.manifyanime.data.Said.Invite
        assertEquals(listOf("KP-7XK2QD", "One Piece", 5, "https://a.test/b.webp"), listOf(said.code, said.title, said.number, said.poster))
    }

    private fun arrival(id: Int, n: Int, asked: Int = id) = Arrival(asked, Watch(id, "x", "", "", id * 100 + n, n))
    @Test fun onlyWhatIsNewIsNews() {
        val now = listOf(arrival(1, 5), arrival(2, 9), arrival(3, 4), arrival(4, 2))
        val known = mapOf(1 to 4, 2 to 9, 3 to 6, 4 to 1)
        assertEquals("risen, but not the unchanged, the fallen or the begun one", listOf(1), arrivals(known, now, setOf(402)).map { it.watch.anime })
        assertEquals("nothing is known yet, so nothing is new", 0, arrivals(emptyMap(), now, emptySet()).size)
        assertEquals("one anime under two numbers is told once", 1, arrivals(mapOf(1 to 4, 7 to 4), listOf(arrival(1, 5), arrival(1, 5, asked = 7)), emptySet()).size)
        assertEquals(mapOf(1 to 5, 2 to 9, 3 to 6, 4 to 2, 8 to 1), marked(known + (8 to 1), now))
    }
    @Test fun aNewVersionComesFromTheOwnServerOnly() {
        fun offer(url: String, code: Int = 8) = Release.of(json("data" to json("version_code" to code, "version_name" to "0.7.0", "notes" to "a", "download_url" to url, "size_bytes" to 5)))
        assertEquals("0.7.0", offer(BASE + "storage/manify/Manify-Anime-0.7.0.apk")!!.name)
        assertNull(offer("https://example.com/Manify-Anime-0.7.0.apk")); assertNull(offer(BASE + "storage/posters/x.apk")); assertNull(offer("http" + BASE.drop(5) + "storage/manify/a.apk")); assertNull(offer(BASE + "storage/manify/a.apk", 0))
        assertNull(Release.of(JSONObject("""{"success":true,"data":null}""")))
    }
    @Test fun aHostThatIsGoneIsNotAskedAgain() {
        listOf(502, 504, 520, 523, 530).forEach { assertTrue("$it", com.zax.manifyanime.play.gone(it)) }
        listOf(200, 206, 403, 404, 429, 500, 503).forEach { assertFalse("$it", com.zax.manifyanime.play.gone(it)) }
    }
    @Test fun whatIsOnlyAnnouncedHasNoPage() {
        val root = JSONObject("""{"data":{},"upcoming":{"Senin":[{"anilist_id":7,"title":"Xian Ni","poster_url":"https://s4.anilist.co/a.jpg","next_episode":1,"release_time":"20:30"},{"title":"Tanpa nomor"}]}}""")
        val a = announced(root, "Senin").single(); assertEquals(listOf(-7, "Xian Ni", 1, "20:30"), listOf(a.id, a.title, a.nextEpisode, a.releaseTime))
        assertEquals(0, announced(root, "Selasa").size); assertEquals("an older server says nothing of it", 0, announced(JSONObject("{}"), "Senin").size)
    }
    @Test fun namesInALine() {
        assertEquals(listOf("sekar", "nara_9"), calls("Hai @sekar, sudah lihat punya @nara_9? a@b.com @ab").map { it.second })
        val line = "Setuju @raka."; val (at, name) = calls(line).single(); assertEquals("raka", name); assertEquals("@raka", line.substring(at))
        assertEquals("se", calling("hai @se", 7)); assertEquals("", calling("@", 1)); assertNull(calling("a@se", 4)); assertNull(calling("@se kar", 7)); assertEquals("se", calling("@se kar", 3))
        assertTrue(callable("raka.01")); assertFalse(callable("Raka Putra")); assertFalse(callable("ab"))
    }
    @Test fun complaintsGoWhereTheyBelong() {
        val c = Complaint.comment(json("id" to 3, "comment_author" to "a", "comment_text" to "b", "is_comment_deleted" to 0)); assertEquals("devcp/reports/comment/3/action" to "delete_comment", c.route to c.remove); assertTrue(c.there)
        val m = Complaint.chat(json("id" to 4, "kind" to "direct", "author_id" to 9, "still_there" to false)); assertEquals("devcp/chat-reports/4" to "delete", m.route to m.remove); assertFalse(m.there)
    }

    @Test fun scoresInEveryServerFormat() {
        assertEquals(8.67, score("8.67")!!, 0.0)
        assertEquals(8.23, score("8.23 / 10.00")!!, 0.0)
        assertNull(score("")); assertNull(score("0")); assertNull(score("N/A"))
    }

    @Test fun timesInEveryServerFormat() {
        // The same moment as the server reports it in two places.
        assertEquals(1798649011000, time("2026-12-30 16:43:31"))
        assertEquals(1798649011000, time(1798649011))
        assertEquals(1798649011000, time(1798649011000))
        assertEquals(1798649011000, time("2026-12-30T16:43:31Z"))
        assertEquals(0, time(null)); assertEquals(0, time("")); assertEquals(0, time("kemarin"))
    }

    @Test fun relativeTimes() {
        val now = 1_800_000_000_000
        assertEquals("", away(0, now)); assertEquals("1 menit lagi", away(now + 20_000, now)); assertEquals("59 menit lagi", away(now + 59 * 60_000, now))
        assertEquals("3 jam lagi", away(now + 200 * 60_000, now)); assertEquals("2 hari lagi", away(now + 50 * 3_600_000, now))
        assertEquals("sudah tayang", away(now - 5 * 60_000, now)); assertEquals("", away(now - 13 * 3_600_000, now)); assertEquals("", away(now + 8L * 86_400_000, now))
        assertEquals("baru saja", ago(now - 1000, now)); assertEquals("2 jam lalu", ago(now - 125 * 60_000, now)); assertEquals("", ago(0, now))
    }

    @Test fun waitingTimes() {
        assertEquals("45 detik", span(45)); assertEquals("1 menit", span(60)); assertEquals("2 menit", span(61))
        assertEquals("1 jam", span(3600)); assertEquals("5 jam 30 menit", span(19_800))
    }

    @Test fun clocks() {
        assertEquals("0:00", clock(-4)); assertEquals("6:25", clock(385)); assertEquals("1:01:01", clock(3661))
    }

    private fun item(anime: Int, episode: Int, seconds: Int, length: Int, at: Long) = Watch(anime, "A$anime", "", "", episode, episode, seconds, length, at)

    @Test fun creditsCountAsFinished() {
        assertTrue(finished(1330, 1440)); assertFalse(finished(1200, 1440)); assertFalse(finished(500, 0))
        assertTrue(unfinished(5, 0)); assertFalse(unfinished(0, 1440)); assertFalse(unfinished(1400, 1440))
    }

    @Test fun newestHistoryWinsWhicheverSideWroteIt() {
        val merged = merge(listOf(item(1, 10, 300, 1440, 50), item(1, 11, 20, 1440, 70)), listOf(item(1, 10, 900, 1440, 60), item(2, 20, 5, 1440, 10)))
        assertEquals(listOf(11, 10, 20), merged.map { it.episode }); assertEquals(900, merged[1].seconds)
    }

    @Test fun homeOffersTheRightEpisode() {
        val history = listOf(item(1, 10, 1430, 1440, 90), item(1, 9, 200, 1440, 80), item(2, 20, 600, 1440, 70), item(3, 30, 1440, 1440, 60))
        val next = mapOf(1 to item(1, 11, 0, 0, 0))
        // Anime 1 finished its latest episode, so the next one is offered. Anime 3 has nothing left.
        assertEquals(listOf(11, 20), continuing(history, next).map { it.episode })
    }

    @Test fun storageFormatSurvivesARoundTrip() {
        val w = item(7, 70, 12, 1440, 1798649011000).copy(title = "Judul \"aneh\"", poster = "https://x.test/a.webp", slug = "judul")
        assertEquals(w, Watch.of(JSONObject(w.toJson().toString())))
        val party = w.copy(party = "KP-ABC234", host = true, playing = false)
        assertEquals(party, Watch.of(JSONObject(party.toJson().toString())))
        assertEquals(95, Watch.of(JSONObject("""{"position_ms":95400,"progress_seconds":3}""")).seconds)
    }

    @Test fun imageAddresses() {
        assertEquals("https://a.test/x.jpg", imageUrl("https://a.test/x.jpg"))
        assertEquals(BASE + "storage/posters/x.webp", imageUrl("/storage/posters/x.webp"))
        assertEquals("$HOST/img/x.webp", imageUrl("/img/x.webp"))
        assertEquals("", imageUrl("http://a.test/x.jpg")); assertEquals("", imageUrl("//a.test/x.jpg")); assertEquals("", imageUrl(""))
    }

    @Test fun commentsAndChatLinesReadAlike() {
        val m = Remark.of(JSONObject("""{"id":7,"user_id":3,"user_name":"dimas","display_name":"Dimas A","content":"Halo","created_at":"2026-12-30 16:43:31","role":"admin","is_premium":1,
            "parent_id":4,"parent_username":"sekar","likes":3,"liked_by_me":true,"reactions":{"👍":2,"\u2764":1,"😭":0},"my_reactions":["\u2764"]}"""))
        assertEquals(listOf("Dimas A", "Halo", 1798649011000, 4L, "sekar"), listOf(m.name, m.text, m.at, m.parent, m.parentName))
        assertTrue(m.plus && m.staff && m.rich); assertEquals(mapOf("👍" to 2, "❤️" to 1), m.tally); assertEquals(setOf("❤️"), m.mine); assertEquals(3, m.count); assertEquals(listOf("👍", "❤️"), m.favourites)
        // A server that only knows likes, and a chat line that answers another
        val old = Remark.of(JSONObject("""{"id":1,"username":"raka","text":"x","likes":5,"liked_by_me":true}""")); assertFalse(old.rich); assertEquals(mapOf(LIKE to 5), old.tally); assertEquals(setOf(LIKE), old.mine)
        val line = Remark.of(JSONObject("""{"id":9,"text":"y","reply_to_id":8,"reply_to_username":"nara","reply_to_text":"apa","reactions":[],"parent_id":null}""")); assertEquals(8L, line.parent); assertEquals("apa", line.quote); assertTrue(line.rich); assertEquals("Anggota", line.name)
    }

    @Test fun everyoneHasOneFeelingAboutAComment() {
        val m = Remark(1, 2, "A", tally = mapOf("👍" to 2), rich = true)
        val loved = m.feel("❤️"); assertEquals(mapOf("👍" to 2, "❤️" to 1), loved.tally); assertEquals(setOf("❤️"), loved.mine)
        val amused = loved.feel("😂"); assertEquals(mapOf("👍" to 2, "😂" to 1), amused.tally); assertEquals(setOf("😂"), amused.mine)
        assertEquals(m.tally, amused.feel("😂").tally); assertTrue(amused.feel("😂").mine.isEmpty())
        // The chat keeps each feeling apart
        val both = m.toggle("🔥").toggle("👍"); assertEquals(mapOf("👍" to 3, "🔥" to 1), both.tally); assertEquals(setOf("🔥", "👍"), both.mine); assertEquals(m.tally, both.toggle("🔥").toggle("👍").tally)
        assertEquals(mapOf("😱" to 4), m.counted(JSONObject("""{"reactions":{"😱":4},"my_reactions":["😱"]}""")).tally); assertEquals(m, m.counted(JSONObject("{}")))
    }

    @Test fun answersGatherUnderTheirComment() {
        fun say(id: Long, parent: Long = 0) = Remark(id, 1, "A", at = id * 1000, parent = parent)
        // Newest first, as the server sends them: 5 answers 3, which answers 1; the parent of 8 is gone
        val all = listOf(say(8, 77), say(6, 1), say(5, 3), say(4), say(3, 1), say(1))
        assertEquals(listOf(8L to emptyList(), 4L to emptyList(), 1L to listOf(3L, 5L, 6L)), threads(all).map { (top, answers) -> top.id to answers.map { it.id } })
        assertEquals(2, threads(listOf(say(1, 2), say(2, 1))).sumOf { 1 + it.second.size }) // a loop loses nobody
        assertTrue(threads(emptyList()).isEmpty())
    }

    @Test fun chatCodesBecomeSomethingToLookAt() {
        val hash = "ab".repeat(32)
        assertEquals(Said.Sticker(BASE + "storage/stickers/$hash.webp"), said("[STICKER_U:$hash]")); assertEquals("Stiker", brief("[STICKER_U:$hash]"))
        assertEquals(Said.Cheer("🔥", "GAS MARATON"), said("[STICKER:gas|🔥|GAS MARATON]")); assertEquals("🔥 GAS MARATON", brief("[STICKER:gas|🔥|GAS MARATON]"))
        assertEquals("Membagikan giveaway Plus", brief("[GIVEAWAY_KP:7]")); assertEquals(Said.Words("Ayo kumpul"), said("[CLAN_BC:2] Ayo kumpul"))
        assertEquals(Said.Words("[STICKER_U:bukan]"), said("[STICKER_U:bukan]")); assertEquals("a b", brief("a\n ||b||"))
    }

    @Test fun onlyOwnersAndStaffMayRemove() {
        val m = Remark(1, 5, "A")
        assertTrue(Me(5).mayRemove(m)); assertTrue(Me(9, "Admin").mayRemove(m)); assertFalse(Me(9, "user").mayRemove(m)); assertFalse(Me().mayRemove(m.copy(by = -1)))
    }

    @Test fun picturesOfMembersMoveOnlyOnRequest() {
        val google = "https://lh3.googleusercontent.com/a/ABC-d_1=s384-c"
        assertEquals("https://lh3.googleusercontent.com/a/ABC-d_1=s160-c-rwa", avatarUrl(google, "rwa")); assertEquals("https://lh3.googleusercontent.com/a/ABC-d_1=s256-c-k", avatarUrl(google, "k", 256))
        assertEquals(BASE + "storage/a.webp", avatarUrl("/storage/a.webp", "rwa")); assertEquals("https://a.test/x=s384-c", avatarUrl("https://a.test/x=s384-c", "k")); assertEquals("", avatarUrl("", "k"))
    }

    private fun source(quality: String, host: String = "a.test", format: String = "mp4") = Stream("https://$host/$quality", quality, format, emptyMap())

    @Test fun oneEntryPerQualityAndTheNearestSource() {
        val all = listOf(source("1080p"), source("720p"), source("720p", "b.test"), source("480p"), source("480p", "b.test"), source("360p"))
        assertEquals(listOf("1080p", "720p", "480p", "360p"), qualities(all)); assertEquals(listOf("720p", "Otomatis"), qualities(listOf(source("Otomatis"), source("720p"))))
        assertEquals(1, pick(all, 720)); assertEquals("the same quality elsewhere first", 2, pick(all, 720, dead = setOf(1)))
        assertEquals("then the nearest lower one", 3, pick(all, 720, dead = setOf(1, 2))); assertEquals("then a higher one", 0, pick(all, 720, dead = setOf(1, 2, 3, 4, 5)))
        assertEquals("a host in trouble waits", 2, pick(all, 720, trouble = setOf("a.test"))); assertNull(pick(all, 720, dead = all.indices.toSet())); assertNull(pick(emptyList(), 720))
    }

    @Test fun savedEpisodesHaveOrderlyNames() {
        assertEquals("ManifyAnime/Sousou no Frieren/Episode 12 ¤ Manify Anime.mp4", keepPath("Sousou no Frieren", 12))
        assertEquals("Monogatari Series Off & Monster Season", fileName("Monogatari Series: Off & Monster Season")); assertEquals("Re Zero kara", fileName("Re:Zero kara..")); assertEquals("100 no Koto", fileName(" 100% no\tKoto? "))
        assertEquals("葬送のフリーレン", fileName("葬送のフリーレン")); assertEquals("Tanpa judul", fileName("???")); assertTrue(fileName("x".repeat(300)).length <= 80); assertFalse(fileName("a/../b\\c").contains(Regex("[/\\\\]")))
        assertTrue(source("720p").whole); assertFalse(source("720p", format = "HLS").whole); assertFalse(Stream("https://a.test/v.m3u8?x=1", "720p", "", emptyMap()).whole)
        val kept = Kept(Watch(5, "T", "", "s", 12, 3, 90, 1400, 1_798_649_011_000), "720p", 44, 1_798_649_012_000); assertEquals(kept.copy(watch = kept.watch.copy(seconds = 0)), Kept.of(JSONObject(kept.toJson().toString())))
    }

    @Test fun screensFitTheirPhone() {
        assertEquals("six inches at 720p", .893f, fit(720, 300), .001f); assertEquals(.957f, fit(1080, 420), .001f); assertEquals("never tiny", .84f, fit(720, 320), .001f)
        assertEquals("tablets stay as drawn", 1f, fit(1600, 320), 0f); assertEquals(.93f, fit(0, 0), 0f); assertTrue(wish("small") < wish("") && wish("") < wish("large"))
    }

    /** A host turns away a phone that goes by a browser's name, so the name travels apart from the rest. */
    @Test fun theSuggestedNameStaysApart() {
        val s = Stream.list(JSONObject("""{"stream_headers":{"User-Agent":"Chrome","Referer":"https://r.test/"},"streams":[
            {"direct_url":"https://a.test/1.mp4"},{"direct_url":"https://b.test/2.mp4","stream_headers":{"Referer":"https://b.test/"}}]}"""))
        assertEquals("Chrome", s[0].agent); assertEquals(mapOf("Referer" to "https://r.test/"), s[0].manners)
        assertNull(s[1].agent); assertEquals(mapOf("Referer" to "https://b.test/"), s[1].manners)
    }

    @Test fun onlySafeStreamsAndHeadersPass() {
        val list = Stream.list(JSONObject("""{"stream_headers":{"Referer":"https://r.test/","Cookie":"secret","X-Bad":"1"},"streams":[
            {"direct_url":"https://a.test/1.m3u8","resolution":"720p","format":"hls"},{"direct_url":"https://a.test/1.m3u8","resolution":"720p"},
            {"direct_url":"http://a.test/2.mp4","quality":"480p"},{"direct_url":"https://a.test/3.mp4","quality":"360p","stream_headers":{"User-Agent":"x\r\nEvil: 1","Origin":"https://o.test"}}]}"""))
        assertEquals(listOf("720p", "360p"), list.map { it.quality })
        assertEquals(mapOf("Referer" to "https://r.test/"), list[0].headers)
        assertEquals(mapOf("Origin" to "https://o.test"), list[1].headers)
    }

    @Test fun bannersBelongToPlusMembers() {
        fun of(text: String) = Backdrop.of(JSONObject(text))
        val url = "https://a.test/b.webp"
        assertEquals(Backdrop(url, 0f, -.5f), of("""{"is_premium":true,"comment_bg":"$url","comment_bg_pos":"50% 25%"}"""))
        assertEquals(Backdrop(url, 0f, 0f), of("""{"is_premium":1,"comment_bg":"$url","comment_bg_pos":null}"""))
        assertEquals(Backdrop(url, 1f, -1f), of("""{"comment_bg":"$url","comment_bg_pos":"140% -20%"}"""))
        assertNull(of("""{"is_premium":false,"comment_bg":"$url"}""")); assertNull(of("""{"is_premium":0,"comment_bg":"$url"}"""))
        assertNull(of("""{"is_premium":true,"comment_bg":null}""")); assertNull(of("""{"is_premium":true,"comment_bg":"javascript:alert(1)"}"""))
    }

    @Test fun containerTypes() {
        assertEquals("application/x-mpegURL", mimeOf("https://a.test/v.M3U8?t=1", "")); assertEquals("application/x-mpegURL", mimeOf("https://a.test/v", "HLS"))
        assertEquals("application/dash+xml", mimeOf("https://a.test/v.mpd", "")); assertNull(mimeOf("https://a.test/v.mp4?x=.m3u8", "mp4"))
    }

    @Test fun neighboursFollowEpisodeOrder() {
        val d = Detail.of(JSONObject("""{"data":{"id":5,"title":"T","poster_url":"","episodes":[{"episode_id":3,"episode_number":3},{"episode_id":1,"episode_number":1},{"episode_id":2,"episode_number":2},{"episode_id":2,"episode_number":2}]}}"""))!!
        assertEquals(listOf(1, 2, 3), d.episodes.map { it.number }); assertEquals(3, d.anime.episodes)
        assertEquals(3, d.beside(2, 1)?.episode); assertEquals(1, d.beside(2, -1)?.episode); assertNull(d.beside(3, 1)); assertNull(d.beside(99, 1))
    }

    private fun white(on: Int) = Swatch.contrast((on shr 16 and 255).toDouble(), (on shr 8 and 255).toDouble(), (on and 255).toDouble())

    @Test fun slabsAlwaysCarryWhiteText() {
        val random = Random(7)
        repeat(400) {
            val base = random.nextInt(0x1000000); val pixels = IntArray(560) { base xor (random.nextInt(0x40) * 0x010101) or (0xFF shl 24) }
            val slab = Swatch.slab(pixels)
            assertTrue("slab ${Integer.toHexString(slab)}", white(slab) >= Swatch.CONTRAST - .15)
            // The tint sits on that slab, so it needs contrast of its own.
            val tint = Swatch.tint(slab)
            assertTrue("tint ${Integer.toHexString(tint)} on ${Integer.toHexString(slab)}", white(slab) / white(tint) >= 4.45)
        }
        Swatch.covers.forEach { assertTrue(Integer.toHexString(it), white(it) >= 5.2) }
        assertEquals(Swatch.fallback("One Piece"), Swatch.fallback("One Piece"))
    }

    @Test fun greyCoversBorrowTheBrandSlate() {
        val slab = Swatch.slab(IntArray(560) { val v = it % 256; 0xFF shl 24 or (v * 0x010101) })
        assertTrue("blue leads", slab and 255 > slab shr 16 and 255)
    }
}
