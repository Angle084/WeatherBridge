package io.github.angle084.weatherbridge.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.angle084.weatherbridge.R
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class MainActivity : ComponentActivity() {
    private val bridge get() = application as BridgeApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by bridge.screen.collectAsStateWithLifecycle()
            MiuixTheme(controller = remember { ThemeController() }) {
                Dashboard(state, bridge)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        bridge.refresh()
    }
}

// Scaffold updates its padding while the title collapses. Read it during list measurement,
// not during composition, to avoid rebuilding the page on each drag frame.
internal class PagePadding(private val bars: PaddingValues) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = bars.calculateLeftPadding(layoutDirection) + 18.dp
    override fun calculateRightPadding(layoutDirection: LayoutDirection) = bars.calculateRightPadding(layoutDirection) + 18.dp
    override fun calculateTopPadding() = bars.calculateTopPadding() + 10.dp
    override fun calculateBottomPadding() = bars.calculateBottomPadding() + 24.dp
}

// Match Miuix 0.9.5-rc06's compact-title threshold. On a short page the toolbar can
// collapse completely without LazyColumn ever acquiring a backward scroll range.
internal fun showRestartGlass(listScrolled: Boolean, collapsedFraction: Float): Boolean =
    listScrolled || collapsedFraction * 3f >= 1f

@Composable
private fun Dashboard(state: ScreenState, bridge: BridgeApp) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var showActions by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = page != 0 && !showActions) { page = 0 }
    val home = stringResource(R.string.home)
    val settings = stringResource(R.string.settings)
    val homeIcon = MiuixIcons.Symbol.HomeScreen.toImageVector()
    val settingsIcon = MiuixIcons.Symbol.Settings.toImageVector()
    val items = remember(home, settings, homeIcon, settingsIcon) {
        listOf(GlassNavigationItem(homeIcon, home, home), GlassNavigationItem(settingsIcon, settings, settings))
    }
    val homeList = rememberLazyListState()
    val settingsList = rememberLazyListState()
    val homeBar = MiuixScrollBehavior()
    val settingsBar = MiuixScrollBehavior()
    val list = if (page == 0) homeList else settingsList
    val scroll = if (page == 0) homeBar else settingsBar
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop(backgroundColor = surface)
    val settingsEdgeEffect = rememberOverscrollEffect()
    Scaffold(
        topBar = {
            val homeFloating by remember(homeList, homeBar.state) {
                derivedStateOf { showRestartGlass(homeList.canScrollBackward, homeBar.state.collapsedFraction) }
            }
            GlassTopAppBar(
                title = if (page == 0) home else settings,
                isContentScrolled = if (page == 0) homeFloating else settingsList.canScrollBackward,
                expandable = true, progressiveBlur = true,
                scrollBehavior = scroll, backdrop = backdrop,
                actions = {
                    if (page == 0) GlassIconButton(onClick = {
                        showActions = true
                        bridge.refresh()
                        bridge.actions.checkRoot()
                    }) {
                        Icon(MiuixIcons.Symbol.Refresh.toImageVector(), stringResource(R.string.restart_title),
                            tint = MiuixTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                GlassNavigationBar(items = items, selectedIndex = page, onSelect = { page = it },
                    backdrop = backdrop, modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 232.dp))
            }
        },
    ) { insets ->
        RestartSheet(showActions, backdrop, state, bridge.actions, bridge::refresh) { showActions = false }
        // Only the page is sampled: neither floating layer captures itself.
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(surface), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = list,
                // The toolbar takes the first upward delta; the outer spring handles the
                // remainder even on a one-screen page. Do not stack two edge effects.
                modifier = Modifier.widthIn(max = 648.dp).fillMaxSize()
                    .then(if (page == 0) Modifier.overScrollVertical() else Modifier)
                    .nestedScroll(scroll.nestedScrollConnection),
                overscrollEffect = if (page == 0) null else settingsEdgeEffect,
                contentPadding = remember(insets) { PagePadding(insets) },
            ) {
                if (page == 0) {
                    item("status") { Status(state.connection) }
                    item("controls") { MapControls(state, bridge::setEnabled, bridge::setRain) }
                    item("compatibility") { Compatibility(state) }
                } else {
                    item("identity") { Brand() }
                    item("author") { Author() }
                    item("device") { DeviceInfo() }
                    item("about") { ProjectInfo() }
                    item("references") { References() }
                }
            }
        }
    }
}

@Composable
private fun MapControls(state: ScreenState, toggle: (Boolean) -> Unit, rain: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val ready = state.coreReady && !state.saving
    Column {
        Heading(R.string.heading)
        Card(Modifier.fillMaxWidth()) {
            SwitchPreference(
                checked = state.enabled, onCheckedChange = toggle,
                title = stringResource(R.string.aqi_title), summary = stringResource(R.string.aqi_summary),
                enabled = ready,
            )
            DividerLine()
            SwitchPreference(
                checked = state.rainEnabled, onCheckedChange = rain,
                title = stringResource(R.string.rain_title),
                summary = stringResource(when {
                    state.weather?.compatible != true -> R.string.rain_unknown
                    state.coreReady && !state.weatherScope -> R.string.partial_hint
                    else -> R.string.rain_summary
                }),
                enabled = ready && (state.rainReady || state.rainEnabled),
            )
        }
        if (state.writeFailed) {
            Text(stringResource(R.string.write_failed), color = colors.error,
                modifier = Modifier.padding(12.dp), fontSize = 14.sp)
        }
    }
}

@Composable
private fun Compatibility(state: ScreenState) {
    val notFound = stringResource(R.string.unavailable)
    Column {
        Heading(R.string.environment)
        Card(Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp, 12.dp)) {
            Fact(R.string.framework, state.framework ?: notFound)
            Fact(R.string.core, state.core?.label ?: notFound)
            Fact(R.string.weather, state.weather?.label ?: notFound)
            Fact(R.string.target, stringResource(when (state.target) {
                Target.UNKNOWN -> R.string.unknown
                Target.NOT_SEEN -> R.string.not_seen
                Target.LOADED -> R.string.loaded
                Target.STALE -> R.string.pending_update
                Target.RELOADING -> R.string.reload_short
                Target.LEGACY, Target.FAILED -> R.string.stale
            }))
            Fact(R.string.weather_scope, stringResource(when {
                state.framework == null -> R.string.unknown
                state.weatherScope -> R.string.granted
                else -> R.string.not_granted
            }))
        }
    }
}

@Composable
internal fun Heading(label: Int) {
    Text(stringResource(label), color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 24.dp, bottom = 8.dp))
}

@Composable
private fun Fact(label: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(label), modifier = Modifier.weight(0.43f), fontSize = 15.sp,
            lineHeight = 21.sp, color = MiuixTheme.colorScheme.onSurface)
        Text(value, modifier = Modifier.weight(0.57f), fontSize = 14.sp, lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun Status(connection: Connection) {
    val (title, hint) = when (connection) {
        Connection.WAITING -> R.string.waiting to R.string.hint_waiting
        Connection.OLD_API -> R.string.old_api to R.string.hint_old
        Connection.NO_SCOPE -> R.string.no_scope to R.string.hint_scope
        Connection.PARTIAL -> R.string.partial_scope to R.string.partial_hint
        Connection.UNSUPPORTED -> R.string.unsupported to R.string.hint_unsupported
        Connection.READY -> R.string.ready to R.string.hint_ready
        Connection.ERROR -> R.string.error to R.string.hint_error
    }
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val accent = when (connection) {
        Connection.READY -> if (dark) Color(0xFF61E2BC) else Color(0xFF087958)
        Connection.ERROR, Connection.UNSUPPORTED -> colors.error
        else -> colors.primary
    }
    val surface = colors.surface
    val backdrop = rememberLayerBackdrop(backgroundColor = surface)
    val shape = GlassShape(28.dp)
    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.matchParentSize().clip(shape).layerBackdrop(backdrop).background(surface)) {
            val center = Offset(size.width * 0.88f, size.height * 0.28f)
            val radius = size.width * 0.56f
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                center, radius), radius, center)
            repeat(3) { i ->
                val y = size.height * (0.18f + 0.21f * i)
                drawLine(accent.copy(alpha = 0.28f), Offset(size.width * (0.57f + i * 0.09f), y),
                    Offset(size.width * 0.99f, y - 18.dp.toPx()), 10.dp.toPx(), StrokeCap.Round)
            }
        }
        Column(Modifier.fillMaxWidth().glassPanel(
            backdrop = backdrop, shape = shape, style = GlassDefaults.style(dark),
            material = GlassMaterials.puredThinGlass(dark), stroke = GlassEdgeStrokes.forTheme(dark),
        ).padding(21.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(11.dp)) { drawCircle(accent) }
                Spacer(Modifier.width(10.dp))
                Text(stringResource(title), fontSize = 20.sp, lineHeight = 27.sp,
                    fontWeight = FontWeight.Medium, color = colors.onSurface)
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(hint), fontSize = 14.sp, lineHeight = 21.sp, color = colors.onSurface)
        }
    }
}
