// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.util.Log
import com.luxwatch.gadget.avatar.AvatarCatalog
import com.luxwatch.gadget.avatar.AvatarMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * One Muse connection for the whole process, shared by the talk screen and the
 * watch face. While Lux is the watch face the process stays alive, so the
 * connection is warmed up when the screen turns on (before you tap).
 *
 * With "Messages from Muse" on it stays connected and reconnects on its own,
 * so Muse can reach the watch (watch.notify); off (the default), it
 * disconnects after a couple of minutes with the screen off, to save battery.
 */
object LuxRuntime {
    private const val TAG = "LuxRuntime"
    private const val IDLE_DISCONNECT_MS = 2 * 60_000L
    private const val PREF_STAY = "stay_connected"
    private val BUSY = setOf(AvatarMode.LISTENING, AvatarMode.THINKING, AvatarMode.SPEAKING)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var storage: GadgetStorage? = null
    private var connection: GadgetConnection? = null
    private var idle: Job? = null
    private var keeper: Job? = null
    private val reconnectWait = ReconnectWait()
    private var visible = false
    private var monitoringNetwork = false

    fun reloadConfiguration(context: Context) {
        stopConnectionJobs()
        connection?.disconnect()
        (context.applicationContext as LuxApplication).reloadConfiguration()
        connection?.reloadNetworkClient()
    }

    private fun stopConnectionJobs() {
        keeper?.cancel()
        keeper = null
    }

    fun reconnect(context: Context) {
        stopConnectionJobs()
        connection(context).disconnect()
        warmUp(context)
    }

    /** elapsedRealtime of the last message from Muse (0 = none), for the avatar's reaction. */
    @Volatile var messageAt = 0L
        private set

    /**
     * Set by the talk screen while it's showing: shows (and maybe speaks) a
     * message from Muse and returns true, or false if it can't right now.
     */
    var onMessage: ((title: String, text: String, speak: Boolean) -> Boolean)? = null

    /** elapsedRealtime when an avatar import last started (by command or from a reply). */
    @Volatile var avatarImportAt = 0L

    /** Set by the talk screen: the avatar list changed (Muse sent its clips). */
    var onAvatarsChanged: (() -> Unit)? = null

    /** Muse's clips are ready: make them the avatar everywhere. */
    fun avatarImported(context: Context, name: String) {
        AvatarCatalog.refresh()
        prefs(context).edit().putString("avatar", name).apply()
        onAvatarsChanged?.invoke()
    }

    private var history: ConversationLog? = null

    /** Recent exchanges and Muse messages, for the history page. */
    @Synchronized
    fun history(context: Context): ConversationLog =
        history ?: ConversationLog(java.io.File(context.applicationContext.filesDir, "history.jsonl"))
            .also { history = it }

    @Synchronized
    fun storage(context: Context): GadgetStorage =
        storage ?: GadgetStorage(context.applicationContext).also { storage = it }

    @Synchronized
    fun connection(context: Context): GadgetConnection = connection ?: GadgetConnection(
        storage(context),
        commands = LuxCommands.specs,
        onInvoke = commands(context),
    ).also { connection = it }

    private var commands: LuxCommands? = null

    /** What runs Muse's commands; also imports an avatar from links in a reply. */
    @Synchronized
    fun commands(context: Context): LuxCommands =
        commands ?: LuxCommands(context.applicationContext).also { commands = it }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("lux_prefs", Context.MODE_PRIVATE)

    /** Off by default: staying connected all day costs battery. */
    fun stayConnected(context: Context): Boolean = prefs(context).getBoolean(PREF_STAY, false)

    fun setStayConnected(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(PREF_STAY, on).apply()
        if (on) {
            keepConnected(context)
        } else {
            keeper?.cancel()
            keeper = null
            if (visible) keepConnected(context) else coolDown(context)
        }
    }

    /** elapsedRealtime when Lux was last open (0 = not since the process started). */
    @Volatile private var lastUsedAt = 0L
    private const val RECENT_USE_MS = 30 * 60_000L

    /** Lux is open (or just closed): wrist raises for the next while warm the connection up. */
    fun markUsed() {
        lastUsedAt = SystemClock.elapsedRealtime()
    }

    /**
     * The wrist came up: connect ahead of a tap only if Lux was used in the last
     * 30 minutes (or Messages from Muse keeps it connected anyway). Otherwise
     * the tap connects, while you speak.
     */
    fun warmUpIfRecent(context: Context) {
        val recent = lastUsedAt != 0L && SystemClock.elapsedRealtime() - lastUsedAt < RECENT_USE_MS
        if (recent || stayConnected(context)) warmUp(context)
    }

    /** The screen is on or Lux is open: get the connection ready now. */
    fun warmUp(context: Context) {
        val becameVisible = !visible
        visible = true
        if (becameVisible) reconnectWait.wake()
        monitorNetwork(context.applicationContext)
        idle?.cancel()
        idle = null
        keepConnected(context)
    }

    /** The screen is off and Lux isn't open: disconnect if it stays that way (unless staying connected). */
    fun coolDown(context: Context) {
        visible = false
        if (stayConnected(context)) return
        keeper?.cancel()
        keeper = null
        val c = connection(context)
        idle?.cancel()
        idle = scope.launch {
            delay(IDLE_DISCONNECT_MS)
            // Never cut off a turn that's still running.
            val busy = LuxStatus.mode() in BUSY
            if (!busy && c.isReady) {
                Log.i(TAG, "idle: closing the Muse connection")
                c.disconnect()
            }
        }
    }

    private fun monitorNetwork(context: Context) {
        if (monitoringNetwork) return
        val manager = context.getSystemService(ConnectivityManager::class.java)
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    val c = connection(context)
                    stopConnectionJobs()
                    c.disconnect()
                    if (visible || stayConnected(context)) keepConnected(context)
                }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    stopConnectionJobs()
                    connection(context).disconnect()
                }
            }
        })
        monitoringNetwork = true
    }

    /** One reconnect worker serves the visible app and optional background messages. */
    private fun keepConnected(context: Context) {
        if (keeper?.isActive == true || (!visible && !stayConnected(context))) return
        val c = connection(context)
        keeper = scope.launch {
            var backoff = if (visible) 2_000L else 5_000L
            while (isActive && (visible || stayConnected(context))) {
                when {
                    !c.isPaired -> delay(if (visible) 5_000 else 60_000)
                    c.isReady -> {
                        backoff = if (visible) 2_000L else 5_000L
                        delay(if (visible) 5_000 else 30_000)
                    }
                    c.ensureConnected() -> backoff = if (visible) 2_000L else 5_000L
                    else -> {
                        val delayMs = min(backoff, if (visible) 30_000L else 300_000L)
                        Log.i(TAG, "reconnect failed; next try in ${delayMs / 1000} s")
                        val wokeInForeground = reconnectWait.await(delayMs)
                        backoff = if (wokeInForeground) 2_000L
                            else min(delayMs * 2, if (visible) 30_000L else 300_000L)
                    }
                }
            }
        }
    }

    /** Set by the watch face: redraw now (it otherwise redraws once a minute while still). */
    var onFaceNudge: (() -> Unit)? = null

    /** Set by the talk screen while it's showing: shows a picture from Muse, true if it did. */
    var onImage: ((android.graphics.Bitmap, String?) -> Boolean)? = null

    /** A picture from Muse (display.draw_file / draw_url). Returns true if the talk screen showed it. */
    fun deliverImage(bitmap: android.graphics.Bitmap, caption: String?): Boolean {
        messageAt = SystemClock.elapsedRealtime()
        onFaceNudge?.invoke()
        return onImage?.invoke(bitmap, caption) == true
    }

    /** A message from Muse (watch.notify). Returns true if the talk screen showed it. */
    fun deliverMessage(title: String, text: String, speak: Boolean): Boolean {
        messageAt = SystemClock.elapsedRealtime()
        onFaceNudge?.invoke()
        return onMessage?.invoke(title, text, speak) == true
    }
}
