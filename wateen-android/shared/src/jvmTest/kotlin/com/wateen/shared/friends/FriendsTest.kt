package com.wateen.shared.friends

import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.io.encoding.Base64
import kotlin.test.*
import kotlinx.serialization.json.*

/** Nothing here really waits, so the answer is there when this returns. */
internal fun <T> now(block: suspend () -> T): T { var r: Result<T>? = null; block.startCoroutine(Continuation(EmptyCoroutineContext) { r = it }); return r!!.getOrThrow() }

/** friends-server/worker.js in short, for tests without a network. Its own tests check the real one. */
internal class SmallServer {
    class Invite(val owner: String, val box: String); class Ask(val owner: String, val from: String, val lookup: String, val box: String); class Box(val from: String, val to: String, val box: String, val at: Long)
    val invites = mutableMapOf<String, Invite>(); val asks = mutableListOf<Ask>(); val links = mutableSetOf<Pair<String, String>>(); val boxes = mutableListOf<Box>()
    var down = false; var clock = 1_000L; var puts = 0; val seen = StringBuilder()
    var during: (() -> Unit)? = null
    fun answer(method: String, path: String, secret: String, body: String?): Pair<Int, String> {
        if (down) throw java.io.IOException("down")
        seen.append(path).append(body ?: "")
        val me = Crypto.sha256(secret.encodeToByteArray()).toHexString(); val d = body?.let { Json.parseToJsonElement(it).jsonObject }
        fun f(k: String) = d!![k]!!.jsonPrimitive.content
        fun no(code: Int, why: String) = code to """{"error":"$why"}"""
        val last = path.substringBefore('?').substringAfterLast('/')
        return when {
            path == "/v1/invite" -> { invites[f("lookup")] = Invite(me, f("box")); 200 to """{"expires":${clock + 86_400_000}}""" }
            method == "GET" && path.startsWith("/v1/invite/") -> invites[last]?.let { 200 to """{"box":"${it.box}"}""" } ?: no(404, "no-invite")
            path == "/v1/request" -> { val i = invites[f("lookup")] ?: return no(404, "no-invite"); if ((me to i.owner) in links) return no(409, "already"); invites.remove(f("lookup")); asks += Ask(i.owner, me, f("lookup"), f("box")); 200 to "{}" }
            path == "/v1/accept" -> { if (asks.none { it.owner == me && it.from == f("from") }) return no(404, "no-request"); links += me to f("from"); links += f("from") to me; asks.removeAll { it.owner == me && it.from == f("from") }; 200 to "{}" }
            path == "/v1/decline" -> { asks.removeAll { it.owner == me && it.from == f("from") }; 200 to "{}" }
            path.startsWith("/v1/inbox") -> {
                val since = path.substringAfter("since=").toLong()
                val out = buildJsonObject {
                    putJsonArray("requests") { asks.filter { it.owner == me }.forEach { addJsonObject { put("from", it.from); put("lookup", it.lookup); put("box", it.box) } } }
                    putJsonArray("sent") { asks.filter { it.from == me }.forEach { add(it.owner) } }
                    putJsonArray("friends") { links.filter { it.first == me }.forEach { add(it.second) } }
                    putJsonArray("boxes") { boxes.filter { it.to == me && it.at > since }.forEach { addJsonObject { put("from", it.from); put("box", it.box); put("updated", it.at) } } }
                    put("more", false)
                }.toString()
                during?.also { during = null }?.invoke(); 200 to out
            }
            path.startsWith("/v1/box/") -> { if ((me to last) !in links) return no(403, "not-friends"); puts++; boxes.removeAll { it.from == me && it.to == last }; boxes += Box(me, last, f("box"), ++clock); 200 to "{}" }
            path.startsWith("/v1/friend/") -> { links.removeAll { it == me to last || it == last to me }; boxes.removeAll { it.from == me && it.to == last || it.from == last && it.to == me }; 200 to "{}" }
            path == "/v1/me" -> { links.removeAll { it.first == me || it.second == me }; boxes.removeAll { it.from == me || it.to == me }; asks.removeAll { it.owner == me || it.from == me }; invites.entries.removeAll { it.value.owner == me }; 200 to "{}" }
            else -> no(404, "no-route")
        }
    }
}

class FriendsTest {
    private val day = FriendDay("2027-01-02", sleepScore = 88, asleep = 438, awake = 28, light = 224, deep = 93, rem = 121, bed = "23:42", wake = "07:28", recovery = 81, strain = 9.4,
        activities = listOf(FriendActivity("running", "Running", "17:10", 42, 8.1)), hrv = 68, restingHR = 54, stress = 1.2, steps = 6120, burned = 1480, journal = listOf(FriendAnswer("Caffeine", true)),
        eaten = 2100, protein = 130, carbs = 210, fat = 70, water = 2250, caffeine = 120, cycleDay = 12, cyclePhase = "follicular", weight = 71.5)
    private val whole = FriendPack(name = "Sara", age = 26.4, labs = listOf(FriendLab("ferritin", 44.0, "ng/mL", "2026-12-01")), days = (1..40).map { day.copy(day = if (it <= 31) "2026-12-%02d".format(it) else "2027-01-%02d".format(it - 31)) },
        now = FriendNow(true, 1_798_850_000_000.0, 1_798_860_000_000.0), alerts = listOf(FriendAlert("skinTemp", "2027-01-02", true, true, 1.2, -0.3, 0.3), FriendAlert("hrv", "2027-01-02", false, false, 41.0, 48.0, 60.0), FriendAlert("recovery", "2027-01-02", false, true, 21.0)))

    private class Phone(val server: SmallServer, val name: String) {
        val me = FriendIdentity.new(); var saved = FriendsState(); var time = 1_800_000_000_000.0; var canSave = true
        var desk = open()
        fun open() = FriendsDesk(me, saved, { time }, { s -> if (canSave) saved = friendsJson.decodeFromString(friendsJson.encodeToString(s)); canSave }) { m, p, s, b -> server.answer(m, p, s, b) }
    }
    private fun pair(server: SmallServer = SmallServer(), gives: ShareChoice = ShareChoice()): Pair<Phone, Phone> {
        val a = Phone(server, "Sara"); val b = Phone(server, "Omar")
        now {
            val i = a.desk.invite(a.name); val f = b.desk.find(i.code.lowercase().chunked(4).joinToString("-")); assertEquals("Sara", f.name)
            b.desk.request(f, b.name, ShareChoice()); a.desk.refresh(); a.desk.accept(a.desk.requests.single().also { assertEquals("Omar", it.name) }, gives); b.desk.refresh()
        }
        assertEquals(listOf("Omar" to false), a.desk.state.friends.map { it.name to it.waiting }); assertEquals(listOf("Sara" to false), b.desk.state.friends.map { it.name to it.waiting })
        return a to b
    }
    private fun trouble(why: FriendsTrouble, block: suspend () -> Unit) { assertEquals(why, assertFailsWith<FriendsException> { now(block) }.why) }

    @Test fun everySwitchDecidesItsOwnNumbersAndNothingElse() {
        // What each switch may let through. A new field must be put in one of them.
        val fields = mapOf(ShareItem.SLEEP to setOf("sleepScore", "asleep", "awake", "light", "deep", "rem", "bed", "wake"), ShareItem.RECOVERY to setOf("recovery"), ShareItem.STRAIN to setOf("strain", "activities"), ShareItem.ASLEEP to emptySet(),
            ShareItem.HEART to setOf("hrv", "restingHR"), ShareItem.STRESS to setOf("stress"), ShareItem.STEPS to setOf("steps", "burned"), ShareItem.AGE to emptySet(), ShareItem.JOURNAL to setOf("journal"),
            ShareItem.FOOD to setOf("eaten", "protein", "carbs", "fat", "water", "caffeine"), ShareItem.CYCLE to setOf("cycleDay", "cyclePhase"), ShareItem.LABS to emptySet(), ShareItem.WEIGHT to setOf("weight"))
        fun keys(p: FriendPack) = friendsJson.encodeToJsonElement(p).jsonObject
        for (i in ShareItem.entries) {
            val p = keys(whole.allowed(ShareChoice(setOf(i), ShareSpan.TODAY), "2027-01-02", 5.0))
            assertEquals(fields.getValue(i), p["days"]!!.jsonArray.singleOrNull()?.jsonObject?.keys.orEmpty() - "day", i.raw)
            assertEquals(i == ShareItem.AGE, "age" in p, i.raw); assertEquals(i == ShareItem.LABS, "labs" in p, i.raw); assertEquals(i == ShareItem.ASLEEP, "now" in p, i.raw); assertFalse("alerts" in p); assertEquals(listOf(i.raw), p["items"]!!.jsonArray.map { it.jsonPrimitive.content })
        }
        assertEquals(keys(whole)["days"]!!.jsonArray[0].jsonObject.keys - "day", fields.values.flatten().toSet())
        assertEquals(listOf("journal", "food", "cycle", "labs", "weight"), (ShareItem.entries - ShareChoice().on).map { it.raw })
    }

    @Test fun howFarBackAndPaused() {
        fun days(s: ShareSpan) = whole.allowed(ShareChoice(span = s), "2027-01-02", 1.0).days.map { it.day }
        assertEquals(listOf("2027-01-02"), days(ShareSpan.TODAY)); assertEquals(7, days(ShareSpan.WEEK).size); assertEquals("2026-12-27", days(ShareSpan.WEEK).first()); assertEquals(30, days(ShareSpan.MONTH).size)
        assertEquals(33, days(ShareSpan.ALL).size)   // nothing from later days
        val p = whole.allowed(ShareChoice(paused = true), "2027-01-02", 1.0)
        assertEquals(FriendPack(sent = 1.0, name = "Sara", paused = true, days = emptyList()), p)
        assertEquals(emptyList(), whole.allowed(ShareChoice(), "nonsense", 1.0).days)
    }

    @Test fun alertsGoOnlyToWhomTheyAreTurnedOnForAndOnlyForWhatIsOn() {
        fun kinds(c: ShareChoice) = whole.allowed(c, "2027-01-02", 1.0).alerts?.map { it.kind }
        assertNull(kinds(ShareChoice())); assertEquals(listOf("skinTemp"), kinds(ShareChoice(alert = true))); assertEquals(listOf("skinTemp", "hrv"), kinds(ShareChoice(alert = true, small = true)))
        assertFalse(whole.allowed(ShareChoice(), "2027-01-02", 1.0).alerting); assertTrue(whole.allowed(ShareChoice(alert = true), "2027-01-02", 1.0).alerting); assertFalse(whole.allowed(ShareChoice(alert = true, paused = true), "2027-01-02", 1.0).alerting)
        val c = ShareChoice(emptySet(), alert = true, small = true).alerting(HealthAlert.SKIN_TEMP, false).alerting(HealthAlert.RECOVERY, true)
        assertEquals(listOf("hrv", "recovery"), kinds(c)); assertNull(kinds(c.copy(paused = true)))

        val (a, b) = pair(gives = ShareChoice(alert = true, alerts = HealthAlert.entries.toSet(), small = true)); b.time = 1_798_880_000_000.0   // 2 Jan 2027
        now { a.desk.share(whole, "2027-01-02"); b.desk.refresh() }; b.desk.hush(a.me.id, setOf(HealthAlert.HRV))
        assertEquals(listOf("Sara" to "skinTemp", "Sara" to "recovery"), b.desk.newAlerts().map { it.first.name to it.second.kind })
        // Once each, also after the app is opened again; what was hushed doesn't come back later.
        assertTrue(b.desk.newAlerts().isEmpty()); b.desk = b.open(); b.desk.hush(a.me.id, emptySet()); assertTrue(b.desk.newAlerts().isEmpty())
        // The next night is news again; a week later it isn't.
        now { a.desk.share(whole.copy(alerts = listOf(FriendAlert("skinTemp", "2027-01-03", true, true, 1.1))), "2027-01-03"); b.desk.refresh() }; b.time += 7 * 86_400_000.0
        assertTrue(b.desk.newAlerts().isEmpty())
    }

    @Test fun asleepIsNeverShownFromAnOldAnswer() {
        assertEquals(true, whole.nowAt(1_798_860_000_000.0 + 40 * 60_000)?.asleep); assertNull(whole.nowAt(1_798_860_000_000.0 + 46 * 60_000)); assertNull(whole.nowAt(1_798_860_000_000.0 - 6 * 60_000))
    }

    @Test fun aPackThatCannotBeTrueIsCleaned() {
        val bad = FriendPack(name = "  Sa\u202Era\n" + "x".repeat(90), age = 900.0, days = listOf(day.copy(recovery = 400, strain = -1.0, bed = "99:99", hrv = 0, activities = listOf(FriendActivity("a", "b", "bad", 4), FriendActivity("run", "Run", "08:00", 9, 50.0))), day.copy(steps = 1), FriendDay("2027-13-40"), FriendDay("2027-01-01")),
            labs = listOf(FriendLab("x", 1e12, "", "2026-12-01"), FriendLab("y", 2.0, "u", "nope"))).checked()
        assertEquals("Sara" + "x".repeat(34), bad.name); assertNull(bad.age); assertEquals(emptyList(), bad.labs); assertEquals(listOf("2027-01-01", "2027-01-02"), bad.days.map { it.day })
        bad.days[1].let { assertEquals(listOf<Any?>(null, null, null, null, 88), listOf(it.recovery, it.strain, it.bed, it.hrv, it.sleepScore)); assertEquals(listOf(FriendActivity("run", "Run", "08:00", 9)), it.activities) }
        assertEquals("سارة", FriendText.clean("سارة ")); assertEquals("👩‍🦰".replace("\u200D", ""), FriendText.clean("👩‍🦰")); assertEquals(20455 + 365 + 1, FriendDay.number("2027-01-03")); assertNull(FriendDay.number("2027-1-3"))
    }

    @Test fun codes() {
        val c = FriendCode.of(" k7rm-4xpd ")!!
        assertEquals("K7RM 4XPD", c.shown); assertEquals(c, FriendCode.of(c.scanned)); assertEquals(FriendCode("01110ABC"), FriendCode.of("oIl1 0abc")); assertEquals(FriendCode("12345678"), FriendCode.of("١٢٣٤ ٥٦٧٨"))
        for (s in listOf("", "K7RM4XP", "K7RM4XPDA", "K7RM4XP!", "https://x.y/K7RM4XPD", "UUUUUUUU")) assertNull(FriendCode.of(s), s)
        assertEquals(50, (1..50).map { FriendCode.new().text }.onEach { assertEquals(it, FriendCode.of(it)?.text) }.toSet().size)
    }

    @Test fun theSameExamplesAsTheIPhone() {
        // FriendsTests.swift holds the same numbers.
        val (lookup, key) = FriendCode("K7RM4XPD").opened()
        val a = FriendIdentity("A".repeat(43), Base64.encode(ByteArray(32) { (it + 1).toByte() }), A_PUBLIC); val b = FriendIdentity("B".repeat(43), Base64.encode(ByteArray(32) { (it + 65).toByte() }), B_PUBLIC)
        assertEquals(LOOKUP, lookup); assertEquals(KEY, key.toHexString()); assertEquals("hello", b.open(BOX, a.id, a.publicKey).decodeToString())
    }

    @Test fun onlyTheRightPhoneOpensABox() {
        val a = FriendIdentity.new(); val b = FriendIdentity.new(); val c = FriendIdentity.new(); val box = a.lock("x".encodeToByteArray(), b.id, b.publicKey)
        assertEquals("x", b.open(box, a.id, a.publicKey).decodeToString())
        assertFailsWith<FriendLockException> { c.open(box, a.id, a.publicKey) }; assertFailsWith<FriendLockException> { b.open(box, c.id, a.publicKey) }; assertFailsWith<FriendLockException> { a.open(box, b.id, b.publicKey) }
        val d = Base64.decode(box); d[14] = (d[14].toInt() xor 1).toByte(); assertFailsWith<FriendLockException> { b.open(Base64.encode(d), a.id, a.publicKey) }
        val off = Base64.decode(a.publicKey); off[40] = (off[40].toInt() xor 1).toByte(); assertFailsWith<FriendLockException> { b.lock(ByteArray(1), a.id, Base64.encode(off)) }
        assertNotEquals(box, a.lock("x".encodeToByteArray(), b.id, b.publicKey))
    }

    @Test fun twoPeopleShareWhatTheyChose() {
        val server = SmallServer(); val (a, b) = pair(server, ShareChoice(setOf(ShareItem.SLEEP, ShareItem.RECOVERY)))
        now { a.desk.share(whole, "2027-01-02"); b.desk.refresh() }
        val got = b.desk.state.friends.single().pack!!
        assertEquals(30, got.days.size); assertEquals(81, got.days.last().recovery); assertNull(got.days.last().strain); assertTrue(got.shares(ShareItem.SLEEP)); assertFalse(got.shares(ShareItem.STRAIN))
        assertFalse(Regex("Sara|Omar|recovery|Caffeine").containsMatchIn(server.seen))
        // Nothing new, nothing sent; a changed choice goes out; a week later it is renewed.
        val n = server.puts
        now { a.desk.share(whole, "2027-01-02") }; assertEquals(n, server.puts)
        a.desk.choose(b.me.id, ShareChoice(setOf(ShareItem.SLEEP), ShareSpan.TODAY)); now { a.desk.share(whole, "2027-01-02"); b.desk.refresh() }
        b.desk.state.friends.single().pack!!.let { assertEquals(1, it.days.size); assertNull(it.days[0].recovery) }; assertEquals(n + 1, server.puts)
        a.time += 8 * 86_400_000.0; now { a.desk.share(whole, "2027-01-02") }; assertEquals(n + 2, server.puts)
        // Opened again from what was saved.
        assertEquals("Sara", b.open().state.friends.single().name)
    }

    @Test fun pausedRemovedDeclinedAndLeft() {
        val server = SmallServer(); val (a, b) = pair(server)
        now { a.desk.share(whole, "2027-01-02"); a.desk.choose(b.me.id, ShareChoice(paused = true)); a.desk.share(whole, "2027-01-02"); b.desk.refresh() }
        b.desk.state.friends.single().pack!!.let { assertTrue(it.paused); assertTrue(it.days.isEmpty()) }
        now { b.desk.remove(a.me.id); a.desk.refresh() }; assertTrue(a.desk.state.friends.isEmpty() && b.desk.state.friends.isEmpty() && server.boxes.isEmpty())
        now { b.desk.request(b.desk.find(a.desk.newInvite("Sara").code), "Omar", ShareChoice()); a.desk.refresh(); a.desk.decline(a.desk.requests.single()); b.desk.refresh() }
        assertTrue(b.desk.state.friends.isEmpty()); assertTrue(a.desk.requests.isEmpty())
        val (c, d) = pair(server); now { c.desk.share(whole, "2027-01-02"); c.desk.leave(); d.desk.refresh() }
        assertTrue(c.saved == FriendsState() && d.desk.state.friends.isEmpty())
    }

    @Test fun anOldOrSwappedPackNeverReplacesANewerOne() {
        val server = SmallServer(); val (a, b) = pair(server)
        now { a.desk.share(whole, "2027-01-02") }; val old = server.boxes.single(); now { b.desk.refresh(); a.time += 1000; a.desk.share(whole.copy(age = 30.0), "2027-01-02"); b.desk.refresh() }
        server.boxes.clear(); server.boxes += SmallServer.Box(old.from, old.to, old.box, 9_999_999); now { b.desk.refresh() }
        assertEquals(30.0, b.desk.state.friends.single().pack!!.age)
    }

    @Test fun anAppDeletedAndPutBackCanAddTheSameFriend() {
        val server = SmallServer(); val (a, b) = pair(server)
        b.saved = FriendsState(); b.desk = b.open()
        now { b.desk.request(b.desk.find(a.desk.newInvite("Sara").code), "Omar", ShareChoice()); a.desk.refresh(); a.desk.accept(a.desk.requests.single(), ShareChoice()); a.desk.share(whole, "2027-01-02"); b.desk.refresh() }
        assertNotNull(b.desk.state.friends.single().pack); assertEquals(1, a.desk.state.friends.size)
    }

    @Test fun whenThingsGoWrong() {
        val server = SmallServer(); val (a, b) = pair(server)
        trouble(FriendsTrouble.NOT_CODE) { a.desk.find("hello") }; trouble(FriendsTrouble.NO_INVITE) { a.desk.find("AAAA AAAA") }; trouble(FriendsTrouble.YOURSELF) { a.desk.find(a.desk.newInvite("Sara").code) }; trouble(FriendsTrouble.ALREADY) { b.desk.find(a.desk.newInvite("Sara").code) }
        server.down = true; trouble(FriendsTrouble.OFFLINE) { a.desk.refresh() }; trouble(FriendsTrouble.OFFLINE) { a.desk.remove(b.me.id) }; assertEquals(1, a.desk.state.friends.size); server.down = false
        a.canSave = false; trouble(FriendsTrouble.NOT_SAVED) { a.desk.choose(b.me.id, ShareChoice(emptySet())) }; assertEquals(ShareChoice(), a.desk.state.friends.single().choice); a.canSave = true
        // A choice made while an answer was on its way isn't undone by it.
        val c = Phone(server, "Lina"); now { c.desk.request(c.desk.find(a.desk.newInvite("Sara").code), "Lina", ShareChoice()); a.desk.refresh() }
        val r = a.desk.requests.single(); server.during = { now { a.desk.accept(r, ShareChoice()) } }
        now { a.desk.refresh() }; assertEquals(2, a.desk.state.friends.size)
    }

    /** Against the real worker: WATEEN_FRIENDS_URL, set by friends-server/test/phones.sh. */
    @Test fun againstTheRealServer() {
        val base = System.getenv("WATEEN_FRIENDS_URL") ?: return
        fun phone(save: (FriendsState) -> Unit = {}) = FriendIdentity.new().let { me -> me to FriendsDesk(me, FriendsState(), { System.currentTimeMillis().toDouble() }, { save(it); true }) { m, p, s, body ->
            val c = (URL(base + p).openConnection() as HttpURLConnection).apply { requestMethod = m; setRequestProperty("Authorization", "Bearer $s"); if (body != null) { doOutput = true; outputStream.use { it.write(body.encodeToByteArray()) } } }
            c.responseCode to (if (c.responseCode < 400) c.inputStream else c.errorStream).readBytes().decodeToString()
        } }
        val (aMe, a) = phone(); val (_, b) = phone()
        now {
            b.request(b.find(a.invite("Sara").code), "Omar", ShareChoice()); a.refresh(); a.accept(a.requests.single(), ShareChoice(ShareItem.entries.toSet(), ShareSpan.ALL)); a.share(whole, "2027-01-02"); b.refresh()
            assertEquals(whole.allowed(ShareChoice(ShareItem.entries.toSet(), ShareSpan.ALL), "2027-01-02", 0.0).days, b.state.friends.single().pack!!.days)
            b.share(whole.copy(name = "Omar"), "2027-01-02"); a.refresh(); assertNotNull(a.state.friends.single().pack)
            b.remove(aMe.id); a.refresh(); assertTrue(a.state.friends.isEmpty()); a.leave()
        }
    }

    private companion object {
        const val A_PUBLIC = "BFFcPW6545a5BNP+yn9U/c0MwemXvzddylFa0KbDtANfRTa+OlDzGPv5pUdZAqIhUCvvDVfgjFOyzApW8X2fk1Q="; const val B_PUBLIC = "BCYe+9NVDPBo7wE+1zZroy9db+VXtLKrzoreWMuhaKVeF4igsppWpqvsQITAyWvT3LymtQfzXb6p6YVwhHnYvck="; const val LOOKUP = "b76f601b546f7bb8a80f0f27aa26ae39"; const val KEY = "bdc80b3d70edcbd27ae8ca79a862ca00e83ade35868f6679faac37ebd50f76d6"; const val BOX = "AAECAwQFBgcICQoLmswMwkv1J/QEyrrjfDboDxru5Ep+"
    }
}
