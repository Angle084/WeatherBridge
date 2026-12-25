package io.github.angle084.weatherbridge.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.angle084.weatherbridge.R
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun RestartSheet(
    visible: Boolean, backdrop: Backdrop, screen: ScreenState,
    actions: ScopeActions, refresh: () -> Unit, close: () -> Unit,
) {
    val scroll = rememberScrollState()
    GlassBottomSheet(
        show = visible, backdrop = backdrop, title = stringResource(R.string.restart_title),
        onDismissRequest = close, scrollOffset = { scroll.value.toFloat() },
    ) { padding ->
        val state by actions.state.collectAsStateWithLifecycle()
        val colors = MiuixTheme.colorScheme
        val granted = state.root == RootStatus.GRANTED
        val checking = state.root == RootStatus.CHECKING
        val enabled = !checking && !state.busy && !screen.saving
        // Miuix supplies header/IME padding only. Keep the gesture zone OUTSIDE the scroll
        // viewport. Union takes the larger inset, never sums overlapping bars.
        val safeBottom = WindowInsets.navigationBars.union(WindowInsets.mandatorySystemGestures)
            .union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom)
        Column(Modifier.fillMaxWidth().windowInsetsPadding(safeBottom)
            .heightIn(max = 460.dp).verticalScroll(scroll)
            .padding(padding).padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(when (state.root) {
                    RootStatus.CHECKING -> R.string.root_checking
                    RootStatus.GRANTED -> R.string.root_granted
                    RootStatus.DENIED -> R.string.root_denied
                    RootStatus.UNAVAILABLE -> R.string.root_missing
                    RootStatus.TIMEOUT -> R.string.root_timeout
                }), color = if (checking || granted) colors.onSurface else colors.error,
                    fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                if (!granted && !checking) {
                    TextButton(text = stringResource(R.string.root_retry), enabled = !state.busy,
                        onClick = actions::checkRoot)
                }
            }
            Text(stringResource(R.string.restart_warning), fontSize = 14.sp, lineHeight = 20.sp,
                color = colors.onSurfaceVariantSummary)
            TextButton(text = stringResource(R.string.restart_core), modifier = Modifier.fillMaxWidth(),
                enabled = enabled && granted && screen.coreReady,
                onClick = { actions.restart(Scope.SDK) })
            TextButton(text = stringResource(R.string.restart_weather), modifier = Modifier.fillMaxWidth(),
                enabled = enabled && granted && screen.weatherScope && screen.weather?.compatible == true,
                onClick = { actions.restart(Scope.WEATHER) })
            DividerLine()
            Text(stringResource(when (screen.target) {
                Target.LEGACY -> R.string.first_update
                Target.FAILED -> R.string.reload_failed
                Target.RELOADING -> R.string.reload_busy
                Target.STALE -> R.string.reload_available
                else -> R.string.reload_hint
            }), color = colors.onSurfaceVariantSummary, fontSize = 14.sp, lineHeight = 20.sp)
            if (screen.target == Target.STALE && screen.coreReady) {
                TextButton(text = stringResource(R.string.reload_core), modifier = Modifier.fillMaxWidth(),
                    enabled = enabled, onClick = actions::hotReload)
            }
            val message = if (state.busy) R.string.working else when (state.result) {
                ActionResult.SDK_STARTED -> R.string.sdk_done
                ActionResult.WEATHER_STARTED -> R.string.weather_done
                ActionResult.WAITING_FOR_SYSTEM -> R.string.sdk_waiting
                ActionResult.FAILED -> R.string.action_failed
                ActionResult.TIMEOUT -> R.string.action_timeout
                ActionResult.RELOADED -> R.string.reload_done
                ActionResult.RELOAD_BUSY -> R.string.reload_busy
                ActionResult.RELOAD_UNAVAILABLE -> R.string.reload_unavailable
                ActionResult.RELOAD_FAILED -> R.string.reload_failed
                ActionResult.NOT_AUTHORIZED -> R.string.root_denied
                null -> null
            }
            if (message != null) Text(stringResource(message), fontSize = 15.sp,
                lineHeight = 21.sp, color = colors.onSurface)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = stringResource(R.string.refresh), onClick = refresh,
                    enabled = !state.busy, modifier = Modifier.weight(1f))
                TextButton(text = stringResource(R.string.close), onClick = close, modifier = Modifier.weight(1f))
            }
        }
    }
}
