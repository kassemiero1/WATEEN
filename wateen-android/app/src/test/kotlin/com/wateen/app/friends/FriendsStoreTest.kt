package com.wateen.app.friends

import com.wateen.app.Samples
import com.wateen.app.pages.Activities
import com.wateen.app.pages.ActivityType
import com.wateen.app.pages.ManualActivity
import com.wateen.shared.friends.*
import com.wateen.shared.journal.Answer
import com.wateen.shared.journal.Habit
import com.wateen.shared.journal.JournalEntry
import com.wateen.shared.labs.LabMarker
import com.wateen.shared.labs.LabReport
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Two phones and a server in memory: the app's own part of Friends. The locking itself is tested in the shared core. */
class FriendsStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private var time = 1_000_000.0

    /** friends-server/worker.js, as far as two phones need it. It keeps what it was sent, to look for anything readable. */
    private inner class Server {
        val invites = HashMap<String, Pair<String, String>>(); val asks = ArrayList<Triple<String, String, Pair<String, String>>>(); val pairs = HashSet<Set<String>>(); val boxes = HashMap<Pair<String, String>, Pair<String, Double>>()
        val seen = ArrayList<String>(); var down = false
        fun answer(method: String, url: String, secret: String, body: String?): Pair<Int, String> {
            if (down) throw IOException("down")
            seen += "$method $url ${body.orEmpty()}"
            val me = MessageDigest.getInstance("SHA-256").digest(secret.encodeToByteArray()).joinToString("") { "%02x".format(it) }
            val path = url.removePrefix("https://friends.example/v1/"); val b = body?.let { Json.parseToJsonElement(it).jsonObject.mapValues { v -> v.value.jsonPrimitive.content } }.orEmpty()
            return 200 to when {
                method == "PUT" && path == "invite" -> { invites[b.getValue("lookup")] = me to b.getValue("box"); """{"expires":${time + 86_400_000}}""" }
                method == "GET" && path.startsWith("invite/") -> invites[path.substringAfter('/')]?.let { """{"box":"${it.second}"}""" } ?: return 404 to """{"error":"no-invite"}"""
                path == "request" -> { asks += Triple(me, invites.getValue(b.getValue("lookup")).first, b.getValue("lookup") to b.getValue("box")); "{}" }
                path == "accept" -> { asks.removeAll { it.first == b["from"] && it.second == me }; pairs += setOf(me, b.getValue("from")); "{}" }
                path.startsWith("box/") -> { boxes[me to path.substringAfter('/')] = b.getValue("box") to time; "{}" }
                method == "DELETE" && path == "me" -> { pairs.removeAll { me in it }; boxes.keys.removeAll { me in it.toList() }; "{}" }
                method == "DELETE" -> { pairs.remove(setOf(me, path.substringAfter('/'))); "{}" }
                else -> buildJsonObject {
                    putJsonArray("requests") { for ((from, to, x) in asks) if (to == me) addJsonObject { put("from", from); put("lookup", x.first); put("box", x.second) } }
                    putJsonArray("sent") { for ((from, to, _) in asks) if (from == me) add(to) }
                    putJsonArray("friends") { for (p in pairs) if (me in p) add((p - me).first()) }
                    putJsonArray("boxes") { for ((k, v) in boxes) if (k.second == me) addJsonObject { put("from", k.first); put("box", v.first); put("updated", v.second) } }
                    put("more", false)
                }.toString()
            }
        }
    }
    private val server = Server()
    private val key = SecretKeySpec(ByteArray(32), "AES")
    private fun store(name: String, demo: Boolean = false, address: String = "https://friends.example", key: () -> SecretKey = { this.key }, numbers: suspend (Int) -> FriendNumbersNow? = { null }) =
        FriendsStore(File(folder.root, name).apply { mkdirs() }, key, {}, demo, address, numbers, { time }) { m, u, s, b -> server.answer(m, u, s, b) }
    private val today = FriendNumbersNow(FriendPack(name = "Sara", days = listOf(FriendDay("2026-12-20", 88, recovery = 81, weight = 61.5), FriendDay("2026-12-21", 71))), "2026-12-21")
    private fun trouble(block: suspend () -> Unit) = try { runBlocking { block() }; null } catch (e: FriendsException) { e.why }

    @Test fun twoPhonesConnectAndSeeEachOther() = runBlocking {
        val sara = store("a") { days -> assertEquals(30, days); today }; val omar = store("b")
        val code = sara.doing { invite("Sara") }.code
        omar.found = omar.doing { find(code) }; assertEquals("Sara", omar.found!!.name)
        omar.doing { request(omar.found!!, "Omar", ShareChoice()) }; assertTrue(omar.state.friends.single().waiting)
        sara.sync(); assertEquals("Omar", sara.requests.single().name)
        sara.doing { accept(requests.single(), ShareChoice().turn(ShareItem.RECOVERY, false)) }; assertTrue(sara.requests.isEmpty())
        sara.sync(); omar.sync()
        val seen = omar.state.friends.single(); assertFalse(seen.waiting)
        assertEquals(listOf(88, 71), seen.pack!!.days.map { it.sleepScore }); assertTrue(seen.pack!!.days.all { it.recovery == null && it.weight == null }); assertFalse(seen.pack!!.shares(ShareItem.RECOVERY))
        // What is saved comes back after the app is closed, without the internet.
        server.down = true; val again = store("b"); again.load(); assertEquals(seen, again.state.friends.single())
        assertEquals(FriendsTrouble.OFFLINE, trouble { again.sync() }); assertEquals(seen, again.state.friends.single()); server.down = false
        // Nothing the server was sent can be read.
        assertTrue(server.seen.none { "Sara" in it || "Omar" in it || "2026-12" in it || code in it })
        sara.leave(); omar.sync(); assertTrue(omar.state.friends.isEmpty()); assertTrue(sara.state.friends.isEmpty())
    }

    @Test fun nothingIsMadeOrSentUnasked() = runBlocking {
        val s = store("quiet"); s.load(); s.sync(); assertTrue(s.loaded); assertTrue(server.seen.isEmpty()); assertTrue(File(folder.root, "quiet").listFiles()!!.none { it.name == "me.sealed" })
        for (off in listOf(store("demo", demo = true), store("none", address = ""))) { off.load(); off.sync(); assertFalse(off.ready); assertEquals(FriendsTrouble.SERVER, trouble { off.doing { invite("Sara") } }) }
        assertTrue(server.seen.isEmpty())
    }

    @Test fun filesThatCannotBeOpenedAreNeverReplaced() {
        runBlocking { store("lock").doing { invite("Sara") } }
        val files = File(folder.root, "lock").listFiles()!!.associate { it.name to it.readBytes().toList() }; server.seen.clear()
        val locked = store("lock", key = { throw java.security.KeyStoreException("locked") })
        assertEquals(FriendsTrouble.NOT_SAVED, trouble { locked.doing { invite("Sara") } }); assertTrue(server.seen.isEmpty())
        assertEquals(files, File(folder.root, "lock").listFiles()!!.associate { it.name to it.readBytes().toList() })
    }

    @Test fun aPackHoldsTheNumbersYourOwnPagesShow() = runBlocking {
        val t = Samples.today; val cal = Cal(); val day = cal.startOfDay(t.day.label)
        val a = Activities(folder.newFolder("log"), { key }, {})
        a.manual.change { listOf(ManualActivity("Padel with Omar", day + 72_000.0, 65.0, "padel", strain = 6.44)) }
        val types = listOf(ActivityType("padel", "Padel", "x", "sport", true), ActivityType("run", "Running", "x", "cardio", true))
        fun numbers(hide: Boolean = false) = FriendNumbers(t.at, t, Samples.trends, Samples.nights, a, types, listOf(JournalEntry(day, mapOf("caffeine" to Answer(true)), "private note")), listOf(Habit("caffeine", "Caffeine", "?", com.wateen.shared.journal.Group.FOOD)), emptyList(), null,
            listOf(LabReport(day - 9e6, markers = listOf(LabMarker("Iron", 50.0))), LabReport(day - 1e6, markers = listOf(LabMarker("Iron", 80.0, "µg/dL")))), "Sara", 26.4, 61.5, mapOf(FriendNumbers.key(cal.startOfDay(day, -1)) to 1.234), hide, cal)
        val n = numbers().pack(30); val last = n.pack.days.last()
        assertEquals(30, n.pack.days.size); assertEquals(n.today, last.day); assertEquals(FriendNumbers.key(day), last.day)
        assertEquals(t.recovery?.score, last.recovery); assertEquals(t.night!!.rmssd!!.let { Math.round(it).toInt() }, last.hrv); assertEquals(Math.round(t.night!!.asleepMinutes).toInt(), last.asleep)
        assertEquals(FriendActivity("padel", "Padel with Omar", FriendNumbers.clock(day + 72_000.0), 65, 6.4), last.activities!!.single { it.id == "padel" })
        assertEquals(listOf(FriendAnswer("Caffeine", true)), last.journal); assertEquals(61.5, last.weight!!, 0.0); assertEquals(listOf(80.0), n.pack.labs!!.map { it.value }); assertEquals(1.2, n.pack.days[28].stress!!, 0.0)
        // Notes never leave, even for a friend who sees the journal.
        assertFalse("private note" in Json.encodeToString(FriendPack.serializer(), n.pack))
        assertTrue(numbers(hide = true).pack(7).pack.days.all { it.recovery == null && it.sleepScore == null })
    }

    @Test fun afterMidnightAFriendsDayIsStillYesterday() {
        val cal = Cal(); val day = cal.startOfDay(Samples.now); val p = FriendPack(name = "S", days = listOf(FriendDay(FriendNumbers.key(day - 7200.0))))
        assertEquals(FriendNumbers.key(day - 7200.0), friendToday(p, day + 3600.0, cal)); assertEquals(FriendNumbers.key(day), friendToday(p, day + 5 * 3600.0, cal)); assertEquals(FriendNumbers.key(day), friendToday(null, day + 3600.0, cal))
    }
}
