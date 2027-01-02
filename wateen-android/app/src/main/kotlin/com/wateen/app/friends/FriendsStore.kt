package com.wateen.app.friends

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.wateen.app.band.SealedList
import com.wateen.shared.band.Note
import com.wateen.shared.friends.*
import com.wateen.shared.time.Moment
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.SecretKey
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** Where the locked boxes wait for a friend's phone (friends-server/README.md). Empty until the server is made: the page then says Friends isn't ready. */
object FriendsServer { const val address = "https://wateen-friends.kassemiero-a2d.workers.dev" }

/** A finished day's average stress, kept so it is worked out once. */
@Serializable data class StressMean(val day: String, val value: Double)

/** What the pack is made of: the whole of this person's last [days] days, and the day it is now for them. */
class FriendNumbersNow(val pack: FriendPack, val today: String)

/**
 * Friends on this phone: who you are, your friends and what they sent (FriendsStore.swift). In its own folder with its own key, sealed, and in no
 * backup: whoever had the file could be you. Nothing is made or sent until you ask for a code or enter one.
 */
class FriendsStore(
    folder: File, key: () -> SecretKey, private val log: (String) -> Unit, private val demo: Boolean = false, private val address: String = FriendsServer.address,
    /** Null while there are no numbers yet. */
    private val numbers: suspend (days: Int) -> FriendNumbersNow? = { null },
    /** Alerts that came in, each once. */
    private val told: (List<Pair<Friend, FriendAlert>>) -> Unit = {},
    /** Whether there is anyone to look for news from while the app is closed. */
    private val watch: (Boolean) -> Unit = {},
    private val now: () -> Double = { System.currentTimeMillis().toDouble() },
    private val send: suspend (method: String, url: String, secret: String, body: String?) -> Pair<Int, String> = ::http,
) {
    private val mine = SealedList(File(folder, "me.sealed"), FriendIdentity.serializer(), key, log)
    private val saved = SealedList(File(folder, "friends.sealed"), FriendsState.serializer(), key, log)
    val means = SealedList(File(folder, "stress.sealed"), StressMean.serializer(), key, log)
    private val lane = Dispatchers.Default.limitedParallelism(1)
    private val work = CoroutineScope(SupervisorJob() + lane)
    private var desk: FriendsDesk? = null

    /** Ready to use: the server exists, and the numbers shown are real. */
    val ready get() = address.isNotEmpty() && !demo
    val isDemo get() = demo
    var state by mutableStateOf(FriendsState()); private set
    var requests by mutableStateOf(emptyList<FriendRequest>()); private set
    /** What was read from the phone is here. */
    var loaded by mutableStateOf(false); private set
    /** Whoever a code belongs to, until they are asked. */
    var found by mutableStateOf<FriendFound?>(null)
    var checked by mutableStateOf<Moment?>(null); private set
    fun friend(id: String) = state.friends.firstOrNull { it.id == id }
    fun request(id: String) = requests.firstOrNull { it.id == id }

    /** For pictures. */
    internal fun pretend(s: FriendsState, r: List<FriendRequest>) { state = s; requests = r; loaded = true }
    private fun show(d: FriendsDesk) { state = d.state; requests = d.requests; watch(d.state.friends.isNotEmpty() || d.state.invites.any { it.expires > now() }) }
    private fun desk(make: Boolean): FriendsDesk? {
        desk?.let { return it }
        var me = mine.read().firstOrNull()
        if (me == null) {
            if (!make) return null
            // False when the file is there but can't be opened now: never make a second you over it.
            if (!mine.change { all -> if (all.isEmpty()) listOf(FriendIdentity.new()) else null }) throw FriendsException(FriendsTrouble.NOT_SAVED)
            me = mine.read().firstOrNull() ?: throw FriendsException(FriendsTrouble.NOT_SAVED)
        }
        // Friends that can't be read now must not look like no friends.
        if (!saved.change { null }) throw FriendsException(FriendsTrouble.NOT_SAVED)
        return FriendsDesk(me, saved.read().firstOrNull() ?: FriendsState(), now, { s -> saved.change { listOf(s) } }) { method, path, secret, body -> send(method, address + path, secret, body) }.also { desk = it; show(it) }
    }
    /** Reads what is saved, for the first page. */
    suspend fun load() { if (!loaded) withContext(lane) { if (ready) runCatching { desk(false) }; loaded = true } }

    /** One thing done with the server; what was changed shows even if the rest of it failed. */
    suspend fun <T> doing(block: suspend FriendsDesk.() -> T): T = withContext(lane) {
        if (!ready) throw FriendsException(FriendsTrouble.SERVER)
        val d = desk(true)!!
        try { d.block() } finally { show(d) }
    }

    private val sharing = Mutex()
    /** Reads what came in, then sends each friend what is new for them. */
    suspend fun sync() = sharing.withLock { withContext(lane) {
        if (!ready) return@withContext
        val d = desk(false) ?: return@withContext
        if (d.state.friends.isEmpty() && d.state.invites.isEmpty()) return@withContext
        try { d.refresh(); show(d); checked = Moment(now() / 1000); d.newAlerts().ifEmpty { null }?.let(told); give(d) } finally { show(d) }
    } }
    private suspend fun give(d: FriendsDesk) {
        val days = d.state.friends.filter { !it.waiting }.maxOfOrNull { it.choice.span.days } ?: return
        val n = numbers(days) ?: return
        d.share(n.pack, n.today)
    }

    private val running = AtomicBoolean(false); @Volatile private var last = 0.0
    /** When the app is opened or left and when new numbers arrive, at most every 15 minutes. What goes wrong shows on the page's own look. */
    fun syncIfDue(every: Double = 15 * 60_000.0) {
        if (!ready || now() - last in 0.0..<every || !running.compareAndSet(false, true)) return
        work.launch { try { quietly() } finally { running.set(false) } }
    }
    private suspend fun quietly() { try { sync(); last = now() } catch (e: CancellationException) { throw e } catch (e: FriendsException) { log("friends: ${e.why}") } catch (e: Exception) { log("friends: ${e.javaClass.simpleName}") } }
    /** The phone's own look while the app is closed. */
    fun look(done: () -> Unit) { work.launch { try { quietly() } finally { done() } } }

    private var slept: Boolean? = null
    /** New numbers are here. Falling asleep and waking up go out within two minutes, the rest at the usual pace. */
    fun news(asleep: Boolean?) { val turned = asleep != null && asleep != slept; if (asleep != null) slept = asleep; syncIfDue(if (turned) 2 * 60_000.0 else 15 * 60_000.0) }

    private var soon: Job? = null
    /** Saves what a friend may see at once, and sends it once the taps settle. */
    suspend fun choose(id: String, c: ShareChoice) {
        doing { choose(id, c) }
        soon?.cancel()
        soon = work.launch { delay(1500); last = 0.0; syncIfDue() }
    }
    /** Everything of yours off the server, then off this phone. */
    suspend fun leave() { doing { leave() }; withContext(lane) { mine.change { emptyList() }; means.change { emptyList() }; desk = null; found = null; watch(false) } }

    companion object {
        fun words(e: FriendsException): Note = when (e.why) {
            FriendsTrouble.OFFLINE -> Note("Couldn't reach the Friends server. Check your internet and try again.")
            FriendsTrouble.NOT_CODE -> Note("That isn't a Wateen friend code.")
            FriendsTrouble.NO_INVITE -> Note("This code has expired or was already used. Ask for a new one.")
            FriendsTrouble.YOURSELF -> Note("That's your own code.")
            FriendsTrouble.ALREADY -> Note("You're already connected.")
            FriendsTrouble.FULL -> Note("One of you already has the most friends Wateen allows.")
            FriendsTrouble.SLOW_DOWN -> Note("Too many tries. Wait a few minutes and try again.")
            FriendsTrouble.SERVER -> Note("The Friends server answered with an error. Try again later.")
            FriendsTrouble.NOT_SAVED -> Note("It couldn't be saved. Free some space and try again.")
        }

        private suspend fun http(method: String, url: String, secret: String, body: String?): Pair<Int, String> = withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                // A redirect would carry the key to another place.
                c.requestMethod = method; c.connectTimeout = 20_000; c.readTimeout = 30_000; c.instanceFollowRedirects = false; c.useCaches = false; c.setRequestProperty("Authorization", "Bearer $secret")
                if (body != null) { val b = body.encodeToByteArray(); c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
                val code = c.responseCode
                code to ((if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() } ?: "")
            } finally { c.disconnect() }
        }
    }
}
val LocalFriends = staticCompositionLocalOf { FriendsStore(File("none"), { error("no friends") }, {}) }
