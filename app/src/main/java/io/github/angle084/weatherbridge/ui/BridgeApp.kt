package io.github.angle084.weatherbridge.ui

import android.app.Application
import android.content.pm.PackageManager
import android.os.Process
import io.github.angle084.weatherbridge.Contract
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.HotReloadResult
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PackageStatus(val label: String, val compatible: Boolean = false)
enum class Connection { WAITING, OLD_API, NO_SCOPE, PARTIAL, UNSUPPORTED, READY, ERROR }
enum class Target { UNKNOWN, NOT_SEEN, LOADED, STALE, LEGACY, RELOADING, FAILED }

data class ScreenState(
    val connection: Connection = Connection.WAITING,
    val framework: String? = null,
    val core: PackageStatus? = null,
    val weather: PackageStatus? = null,
    val target: Target = Target.UNKNOWN,
    val enabled: Boolean = false,
    val rainEnabled: Boolean = false,
    val weatherScope: Boolean = false,
    val saving: Boolean = false,
    val writeFailed: Boolean = false,
) {
    val coreReady get() = connection == Connection.READY || connection == Connection.PARTIAL
    val rainReady get() = coreReady && weatherScope && weather?.compatible == true
}

// Worker-confined, at most one successful fingerprint per package. PackageManager is still
// queried on refresh so an update or reinstall cannot reuse an obsolete compatibility result.
internal class BuildCache {
    private data class Stamp(val version: Long, val updated: Long, val path: String)
    private val verified = mutableMapOf<String, Stamp>()

    fun matches(pkg: String, version: Long, updated: Long, path: String?, inspect: (String) -> Boolean): Boolean {
        if (path == null) { verified.remove(pkg); return false }
        val stamp = Stamp(version, updated, path)
        if (verified[pkg] == stamp) return true
        verified.remove(pkg)
        if (!inspect(path)) return false
        verified[pkg] = stamp
        return true
    }
}

class BridgeApp : Application(), XposedServiceHelper.OnServiceListener {
    // Work is serialized, but the app no longer holds an idle dedicated thread.
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val builds = BuildCache()
    private var service: XposedService? = null
    private val _screen = MutableStateFlow(ScreenState())
    val screen = _screen.asStateFlow()
    internal val actions by lazy { ScopeActions(this, ::refresh, ::requestReload) }
    // A failed remote commit may already have changed the proxy's local cache.
    private val failedKeys = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        worker.launch {
            if (this@BridgeApp.service !== service) failedKeys.clear()
            this@BridgeApp.service = service
            load()
        }
    }

    override fun onServiceDied(service: XposedService) {
        worker.launch {
            if (this@BridgeApp.service === service) {
                this@BridgeApp.service = null
                load()
            }
        }
    }

    fun refresh() { worker.launch { load() } }

    private fun installed(pkg: String): PackageStatus? = try {
        val info = packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        val apk = info.applicationInfo?.sourceDir
        val supported = builds.matches(pkg, info.longVersionCode, info.lastUpdateTime, apk) { path ->
            when (pkg) {
                Contract.CORE -> info.longVersionCode == Contract.CORE_VERSION && Contract.matchesDex(path)
                Contract.WEATHER -> info.longVersionCode == Contract.WEATHER_VERSION && Contract.matchesWeather(path)
                else -> false
            }
        }
        PackageStatus("${info.versionName ?: "—"} (${info.longVersionCode})", supported)
    } catch (_: PackageManager.NameNotFoundException) { null }
      catch (_: SecurityException) { null }

    private fun currentCore(proxy: XposedService): HookedTarget? = proxy.runningTargets.singleOrNull {
        it.processName == Contract.CORE && android.os.UserHandle.getUserHandleForUid(it.uid) == Process.myUserHandle()
    }

    private fun load() {
        val base = ScreenState(core = installed(Contract.CORE), weather = installed(Contract.WEATHER))
        val proxy = service ?: run { _screen.value = base; return }
        _screen.value = try {
            val api = proxy.apiVersion
            val connected = base.copy(framework = "${proxy.frameworkName} ${proxy.frameworkVersion} · API $api")
            if (api < Contract.API) connected.copy(connection = Connection.OLD_API)
            else {
                val scopes = proxy.scope
                val scoped = Contract.CORE in scopes
                val hasWeather = Contract.WEATHER in scopes
                val target = if (!scoped) Target.UNKNOWN else try {
                    val current = currentCore(proxy)
                    when (current?.state) {
                        null -> Target.NOT_SEEN
                        HookedTarget.State.UP_TO_DATE -> Target.LOADED
                        HookedTarget.State.RELOADING -> Target.RELOADING
                        HookedTarget.State.FAILED -> Target.FAILED
                        HookedTarget.State.STALE -> if (current.loadedVersionCode < Contract.FIRST_RELOADABLE) Target.LEGACY else Target.STALE
                    }
                } catch (_: RuntimeException) { Target.UNKNOWN }
                val state = when {
                    base.core?.compatible != true -> Connection.UNSUPPORTED
                    !scoped -> Connection.NO_SCOPE
                    !hasWeather -> Connection.PARTIAL
                    else -> Connection.READY
                }
                val previous = _screen.value
                val prefs = proxy.getRemotePreferences(Contract.GROUP)
                fun read(key: String, fallback: Boolean) = if (key in failedKeys) fallback else prefs.getBoolean(key, false)
                connected.copy(connection = state, target = target, weatherScope = hasWeather,
                    enabled = read(Contract.AQI, previous.enabled), rainEnabled = read(Contract.RAIN, previous.rainEnabled),
                    writeFailed = failedKeys.isNotEmpty())
            }
        } catch (_: RuntimeException) { base.copy(connection = Connection.ERROR) }
    }

    fun setEnabled(value: Boolean) = change(Contract.AQI, value)
    fun setRain(value: Boolean) = change(Contract.RAIN, value)

    private fun change(key: String, value: Boolean) {
        worker.launch {
            val old = _screen.value
            val proxy = service ?: return@launch
            val rain = key == Contract.RAIN
            if (!old.coreReady || old.saving || (rain && value && !old.rainReady)) return@launch
            if (value == (if (rain) old.rainEnabled else old.enabled) && key !in failedKeys) return@launch
            _screen.value = old.copy(saving = true)
            // Worker thread only: commit is required for the remote acknowledgement.
            val success = try {
                proxy.getRemotePreferences(Contract.GROUP).edit().putBoolean(key, value).commit()
            } catch (_: RuntimeException) { false }
            if (success) failedKeys.remove(key) else failedKeys.add(key)
            _screen.value = old.copy(
                enabled = if (success && !rain) value else old.enabled,
                rainEnabled = if (success && rain) value else old.rainEnabled,
                writeFailed = failedKeys.isNotEmpty(),
            )
        }
    }

    private fun requestReload(done: (ActionResult) -> Unit) {
        worker.launch {
            try {
                val proxy = service
                val target = if (proxy != null && proxy.apiVersion >= Contract.API && Contract.CORE in proxy.scope)
                    currentCore(proxy) else null
                if (proxy == null || target == null || target.loadedVersionCode < Contract.FIRST_RELOADABLE ||
                    target.state != HookedTarget.State.STALE || !_screen.value.coreReady) {
                    done(ActionResult.RELOAD_UNAVAILABLE)
                    return@launch
                }
                proxy.hotReloadModule(target, null) { _, result ->
                    done(when (result.status()) {
                        HotReloadResult.Status.SUCCEEDED -> ActionResult.RELOADED
                        HotReloadResult.Status.IN_PROGRESS -> ActionResult.RELOAD_BUSY
                        HotReloadResult.Status.UNSUPPORTED -> ActionResult.RELOAD_UNAVAILABLE
                        else -> ActionResult.RELOAD_FAILED
                    })
                    // ScopeActions refreshes once on completion (also on timeout).
                }
            } catch (_: RuntimeException) { done(ActionResult.RELOAD_FAILED) }
        }
    }
}
