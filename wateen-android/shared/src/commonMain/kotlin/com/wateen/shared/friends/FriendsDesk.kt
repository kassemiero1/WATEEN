package com.wateen.shared.friends

import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Port of FriendsDesk.swift: inviting, answering, sending and reading. The network, the saving and the clock are handed
// in. Used from one thread (the main one); [off] moves the slow code stretching off it.

internal val friendsJson = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

/** Who someone is, locked with the code they share. */
@Serializable internal data class FriendCard(val v: Int = 1, val id: String, val key: String, val name: String)

/** [hushed]: their alerts you don't want, by kind; [told]: the ones already shown ("kind|day").
 * [name] as they wrote it, until their first pack brings a newer one. [waiting]: they haven't said yes yet. [sentMark]: what was last sent, to send only what changed. */
@Serializable
data class Friend(val id: String, internal val key: String, val name: String, val waiting: Boolean, val choice: ShareChoice, val pack: FriendPack? = null,
    internal val sentMark: String? = null, internal val sentAt: Double? = null,
    val hushed: Set<HealthAlert> = emptySet(), internal val told: List<String> = emptyList())
@Serializable data class FriendInvite(val code: String, val expires: Double, internal val lookup: String, internal val key: String)
/** Someone who used this phone's code. */
data class FriendRequest(val id: String, internal val key: String, val name: String)
/** Someone whose code was entered, before anything is sent to them. */
class FriendFound internal constructor(val name: String, internal val id: String, internal val key: String, internal val lookup: String, internal val codeKey: ByteArray)
/** [since]: the server's time of the newest pack read. */
@Serializable data class FriendsState(val friends: List<Friend> = emptyList(), val invites: List<FriendInvite> = emptyList(), internal val since: Double = 0.0)

enum class FriendsTrouble { OFFLINE, NOT_CODE, NO_INVITE, YOURSELF, ALREADY, FULL, SLOW_DOWN, SERVER, NOT_SAVED }
class FriendsException(val why: FriendsTrouble, val code: Int = 0) : Exception(why.name)

/** [send]: method, path, secret and body to the server's status and answer; throws when it can't be reached. [save]: false when it couldn't be saved. */
class FriendsDesk(
    private val me: FriendIdentity, start: FriendsState, private val now: () -> Double, private val save: (FriendsState) -> Boolean,
    private val off: suspend (() -> Pair<String, ByteArray>) -> Pair<String, ByteArray> = { it() },
    private val send: suspend (method: String, path: String, secret: String, body: String?) -> Pair<Int, String>,
) {
    var state = start; private set
    var requests = emptyList<FriendRequest>(); private set
    /** Goes up with every change a person makes: an answer asked for before it is out of date. */
    private var turn = 0

    private fun change(after: FriendsState) { if (after == state) return; if (!save(after)) throw FriendsException(FriendsTrouble.NOT_SAVED); state = after }

    @Serializable private class Why(val error: String = "")
    private suspend fun ask(method: String, path: String, body: Map<String, String>? = null): String {
        val (code, answer) = try { send(method, path, me.secret, body?.let { friendsJson.encodeToString(it) }) } catch (e: CancellationException) { throw e } catch (e: Exception) { throw FriendsException(FriendsTrouble.OFFLINE) }
        if (code in 200..299) return answer
        throw when (try { friendsJson.decodeFromString<Why>(answer).error } catch (e: SerializationException) { "" }) {
            "no-invite", "no-request" -> FriendsException(FriendsTrouble.NO_INVITE)
            "yourself" -> FriendsException(FriendsTrouble.YOURSELF)
            "already" -> FriendsException(FriendsTrouble.ALREADY)
            "full" -> FriendsException(FriendsTrouble.FULL)
            "slow-down" -> FriendsException(FriendsTrouble.SLOW_DOWN)
            else -> FriendsException(FriendsTrouble.SERVER, code)
        }
    }
    private inline fun <reified T> read(text: String): T = try { friendsJson.decodeFromString<T>(text) } catch (e: SerializationException) { throw FriendsException(FriendsTrouble.SERVER) }

    private fun card(name: String) = friendsJson.encodeToString(FriendCard(id = me.id, key = me.publicKey, name = FriendText.clean(name))).encodeToByteArray()
    private fun card(box: String, key: ByteArray, label: String): FriendCard? = try {
        friendsJson.decodeFromString<FriendCard>(FriendLock.open(box, key, label).decodeToString()).let { it.copy(name = FriendText.clean(it.name)) }
    } catch (e: FriendLockException) { null } catch (e: SerializationException) { null }

    // Inviting

    /** The code that still works, or a new one. */
    suspend fun invite(name: String): FriendInvite = state.invites.lastOrNull { it.expires > now() + 3_600_000 } ?: newInvite(name)

    @Serializable private class Made(val expires: Double)
    suspend fun newInvite(name: String): FriendInvite {
        val code = FriendCode.new(); val (lookup, key) = off(code::opened)
        val made = read<Made>(ask("PUT", "/v1/invite", mapOf("lookup" to lookup, "box" to FriendLock.seal(card(name), key, "invite|$lookup"))))
        val i = FriendInvite(code.text, made.expires, lookup, key.toHexString())
        // Kept a month past its day: someone may have answered it on the last one.
        change(state.copy(invites = state.invites.filter { it.expires > now() - 31 * DAY } + i))
        return i
    }

    @Serializable private class Box(val box: String)
    /** Who a code belongs to. Nothing is sent to them yet. */
    suspend fun find(typed: String): FriendFound {
        val code = FriendCode.of(typed) ?: throw FriendsException(FriendsTrouble.NOT_CODE)
        val (lookup, key) = off(code::opened)
        val c = card(read<Box>(ask("GET", "/v1/invite/$lookup")).box, key, "invite|$lookup") ?: throw FriendsException(FriendsTrouble.NO_INVITE)
        if (c.id == me.id) throw FriendsException(FriendsTrouble.YOURSELF)
        if (state.friends.any { it.id == c.id && !it.waiting }) throw FriendsException(FriendsTrouble.ALREADY)
        return FriendFound(c.name, c.id, c.key, lookup, key)
    }

    /** Asks them, with what they will see once they say yes. */
    suspend fun request(f: FriendFound, name: String, choice: ShareChoice) {
        turn++
        val body = mapOf("lookup" to f.lookup, "box" to FriendLock.seal(card(name), f.codeKey, "request|${f.lookup}"))
        try { ask("POST", "/v1/request", body) } catch (e: FriendsException) {
            if (e.why != FriendsTrouble.ALREADY) throw e
            // Friends on the server but not on this phone (the app was deleted): start again.
            ask("DELETE", "/v1/friend/${f.id}"); ask("POST", "/v1/request", body)
        }
        turn++
        change(state.copy(friends = state.friends.filter { it.id != f.id } + Friend(f.id, f.key, f.name, true, choice)))
    }

    // Answering

    suspend fun accept(r: FriendRequest, choice: ShareChoice) {
        turn++; ask("POST", "/v1/accept", mapOf("from" to r.id)); turn++
        requests = requests.filter { it.id != r.id }
        change(state.copy(friends = state.friends.filter { it.id != r.id } + Friend(r.id, r.key, r.name, false, choice)))
    }
    suspend fun decline(r: FriendRequest) { turn++; ask("POST", "/v1/decline", mapOf("from" to r.id)); turn++; requests = requests.filter { it.id != r.id } }

    // Friends

    /** Saved at once; the next send carries it. */
    fun choose(id: String, c: ShareChoice) { turn++; change(state.copy(friends = state.friends.map { if (it.id == id) it.copy(choice = c) else it })) }
    suspend fun remove(id: String) { turn++; ask("DELETE", "/v1/friend/$id"); turn++; change(state.copy(friends = state.friends.filter { it.id != id })) }
    /** Everything of this person's off the server, then off this phone. */
    suspend fun leave() { turn++; ask("DELETE", "/v1/me"); turn++; requests = emptyList(); change(FriendsState()) }

    // Reading

    @Serializable private class Ask(val from: String, val lookup: String, val box: String)
    @Serializable private class Came(val from: String, val box: String, val updated: Double)
    @Serializable private class Inbox(val requests: List<Ask>, val sent: List<String>, val friends: List<String>, val boxes: List<Came>, val more: Boolean)

    suspend fun refresh() {
        for (round in 0 until 20) {
            val t = turn
            val inbox = read<Inbox>(ask("GET", "/v1/inbox?since=${state.since.toLong()}"))
            // Something was changed here meanwhile: this answer no longer fits.
            if (t != turn) continue
            requests = inbox.requests.mapNotNull { r ->
                val i = state.invites.firstOrNull { it.lookup == r.lookup } ?: return@mapNotNull null
                card(r.box, i.key.hexToByteArray(), "request|${r.lookup}")?.takeIf { it.id == r.from }?.let { FriendRequest(it.id, it.key, it.name) }
            }
            // Not friends any more, or a request they turned down.
            val all = state.friends.filter { it.id in inbox.friends || it.waiting && it.id in inbox.sent }.map { if (it.id in inbox.friends) it.copy(waiting = false) else it }.toMutableList()
            var since = state.since
            for (b in inbox.boxes) {
                since = max(since, b.updated)
                val i = all.indexOfFirst { it.id == b.from }; if (i < 0) continue
                val p = try { friendsJson.decodeFromString<FriendPack>(me.open(b.box, b.from, all[i].key).decodeToString()).checked() } catch (e: FriendLockException) { continue } catch (e: SerializationException) { continue }
                if (p.sent > (all[i].pack?.sent ?: 0.0)) all[i] = all[i].copy(pack = p, name = p.name.ifEmpty { all[i].name })
            }
            change(state.copy(friends = all, since = since))
            if (!inbox.more) return
        }
    }

    // Alerts

    /** Which of a friend's alerts show on this phone. Nothing is sent: they aren't told. */
    fun hush(id: String, kinds: Set<HealthAlert>) = change(state.copy(friends = state.friends.map { if (it.id == id) it.copy(hushed = kinds) else it }))

    /** The alerts that came in and weren't shown yet, each only once. Ones you don't want, and ones older than two days, pass by silently. */
    fun newAlerts(): List<Pair<Friend, FriendAlert>> {
        val out = mutableListOf<Pair<Friend, FriendAlert>>(); val day = (now() / DAY).toInt()
        val after = state.friends.map { f ->
            val new = f.pack?.alerts.orEmpty().filter { "${it.kind}|${it.day}" !in f.told }.distinctBy { it.kind to it.day }
            if (new.isEmpty()) return@map f
            new.forEach { a -> if (HealthAlert.of(a.kind) !in f.hushed && FriendDay.number(a.day)!! >= day - 1) out += f to a }
            f.copy(told = (f.told + new.map { "${it.kind}|${it.day}" }).takeLast(100))
        }
        // Saved first: one that can't be marked as shown would come back every few minutes.
        change(state.copy(friends = after))
        return out
    }

    // Sending

    /** Sends each friend what they may see, if it changed or is a week old (the server forgets what nobody renews). */
    suspend fun share(whole: FriendPack, today: String) {
        var failed: FriendsException? = null
        for (id in state.friends.filter { !it.waiting }.map { it.id }) {
            val f = state.friends.firstOrNull { it.id == id && !it.waiting } ?: continue
            val mark = Crypto.sha256(friendsJson.encodeToString(whole.allowed(f.choice, today, 0.0)).encodeToByteArray()).toHexString()
            if (mark == f.sentMark && f.sentAt != null && f.sentAt <= now() && now() - f.sentAt < 7 * DAY) continue
            val at = max(now(), (f.sentAt ?: 0.0) + 1)
            try {
                ask("PUT", "/v1/box/$id", mapOf("box" to me.lock(friendsJson.encodeToString(whole.allowed(f.choice, today, at)).encodeToByteArray(), id, f.key)))
                // If the choice changed while it was on its way, the mark no longer fits and it goes again.
                change(state.copy(friends = state.friends.map { if (it.id == id) it.copy(sentMark = mark, sentAt = at) else it }))
            } catch (e: FriendsException) { failed = e } catch (e: FriendLockException) { failed = FriendsException(FriendsTrouble.SERVER) }
        }
        failed?.let { throw it }
    }

    private companion object { const val DAY = 86_400_000.0 }
}
