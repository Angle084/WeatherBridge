package io.github.angle084.weatherbridge.ui

import android.app.Application
import android.content.pm.PackageManager
import android.os.UserHandle
import io.github.angle084.weatherbridge.Contract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

internal enum class Scope(val pkg: String) { SDK(Contract.CORE), WEATHER(Contract.WEATHER) }
internal enum class RootStatus { CHECKING, GRANTED, DENIED, UNAVAILABLE, TIMEOUT }
internal enum class ActionResult {
    SDK_STARTED, WEATHER_STARTED, WAITING_FOR_SYSTEM, FAILED, TIMEOUT, RELOADED,
    RELOAD_UNAVAILABLE, RELOAD_FAILED, RELOAD_BUSY, NOT_AUTHORIZED
}
internal data class ActionState(
    val root: RootStatus = RootStatus.CHECKING,
    val busy: Boolean = false,
    val result: ActionResult? = null,
)

// No incoming intent, package string, URL or user-supplied shell text is accepted.
internal object RestartPlan {
    const val PROBE = "/system/bin/id -u"
    const val AUTHORITY = "com.miui.weather2.analytics_provider"
    const val MAIN = "com.miui.weather2/.ActivityWeatherMain"

    fun command(scope: Scope, uid: Int): String {
        require(uid % 100000 in 10000..19999)
        val user = uid / 100000
        val start = when (scope) {
            Scope.SDK -> "/system/bin/content gettype --user $user --uri content://$AUTHORITY"
            Scope.WEATHER -> "/system/bin/am start -W --user $user -n $MAIN -a android.intent.action.MAIN -c android.intent.category.LAUNCHER"
        }
        // stop-app preserves scheduled alarms and jobs. Only trust a different, non-empty PID.
        return """
            [ "${'$'}(/system/bin/id -u)" = 0 ] || exit 51
            [ "${'$'}(/system/bin/am get-current-user)" = $user ] || exit 52
            current_pid() {
                /system/bin/ps -A -o UID,PID,NAME | /system/bin/awk '${'$'}1 == $uid && ${'$'}3 == "${scope.pkg}" {print ${'$'}2; exit}'
            }
            old=${'$'}(current_pid)
            /system/bin/am stop-app --user $user ${scope.pkg} >/dev/null 2>&1 || exit 53
            $start >/dev/null 2>&1
            for attempt in 1 2 3 4 5 6; do
                now=${'$'}(current_pid)
                if [ -n "${'$'}now" ] && [ "${'$'}now" != "${'$'}old" ]; then exit 0; fi
                /system/bin/sleep 0.25
            done
            [ -z "${'$'}now" ] && exit 54
            exit 55
        """.trimIndent()
    }

    fun result(scope: Scope, exit: Int?): ActionResult = when (exit) {
        0 -> if (scope == Scope.SDK) ActionResult.SDK_STARTED else ActionResult.WEATHER_STARTED
        54 -> if (scope == Scope.SDK) ActionResult.WAITING_FOR_SYSTEM else ActionResult.FAILED
        51, 1, 126, 127, 255 -> ActionResult.NOT_AUTHORIZED
        null -> ActionResult.TIMEOUT
        else -> ActionResult.FAILED
    }
}

internal class ScopeActions(
    private val app: Application,
    private val refresh: () -> Unit,
    private val reload: ((ActionResult) -> Unit) -> Unit,
) {
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locked = AtomicBoolean(false)
    private val mutable = MutableStateFlow(ActionState())
    val state = mutable.asStateFlow()

    fun checkRoot() {
        if (!locked.compareAndSet(false, true)) return
        mutable.value = ActionState()
        io.launch {
            val status = try {
                val (exit, text) = runSu(RestartPlan.PROBE)
                when {
                    exit == null -> RootStatus.TIMEOUT
                    exit == 0 && text.trim() == "0" -> RootStatus.GRANTED
                    else -> RootStatus.DENIED
                }
            } catch (_: Exception) { RootStatus.UNAVAILABLE }
            mutable.value = ActionState(root = status)
            locked.set(false)
        }
    }

    fun restart(scope: Scope) {
        if (state.value.root != RootStatus.GRANTED) return
        perform {
            val pm = app.packageManager
            val info = pm.getApplicationInfo(scope.pkg, PackageManager.ApplicationInfoFlags.of(0))
            if (UserHandle.getUserHandleForUid(info.uid) != android.os.Process.myUserHandle() || !info.enabled) {
                return@perform ActionResult.FAILED
            }
            when (scope) {
                Scope.SDK -> {
                    val provider = pm.resolveContentProvider(RestartPlan.AUTHORITY, PackageManager.ComponentInfoFlags.of(0))
                    if (provider == null || !provider.exported || provider.packageName != scope.pkg ||
                        provider.processName != scope.pkg || provider.readPermission != null || provider.writePermission != null) {
                        return@perform ActionResult.FAILED
                    }
                }
                Scope.WEATHER -> {
                    val component = android.content.ComponentName.unflattenFromString(RestartPlan.MAIN) ?: return@perform ActionResult.FAILED
                    val entry = pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0))
                    if (!entry.enabled || !entry.exported || entry.packageName != scope.pkg) return@perform ActionResult.FAILED
                }
            }
            RestartPlan.result(scope, runSu(RestartPlan.command(scope, info.uid)).first)
        }
    }

    fun hotReload() = perform {
        withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { continuation ->
                reload { result -> if (continuation.isActive) continuation.resume(result) }
            }
        } ?: ActionResult.TIMEOUT
    }

    private fun perform(action: suspend () -> ActionResult) {
        if (!locked.compareAndSet(false, true)) return
        mutable.value = state.value.copy(busy = true, result = null)
        io.launch {
            try {
                val result = try { action() } catch (_: Exception) { ActionResult.FAILED }
                val root = if (result == ActionResult.NOT_AUTHORIZED) RootStatus.DENIED else state.value.root
                mutable.value = ActionState(root = root, result = result)
            } finally {
                locked.set(false)
                refresh()
            }
        }
    }

    private fun runSu(command: String): Pair<Int?, String> {
        val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        try {
            process.outputStream.close()
            if (!process.waitFor(20, TimeUnit.SECONDS)) return null to ""
            val output = if (command == RestartPlan.PROBE) process.inputStream.bufferedReader().use { it.readText() } else ""
            return process.exitValue() to output
        } finally {
            if (process.isAlive) process.destroyForcibly()
            process.inputStream.close()
            process.errorStream.close()
        }
    }
}
