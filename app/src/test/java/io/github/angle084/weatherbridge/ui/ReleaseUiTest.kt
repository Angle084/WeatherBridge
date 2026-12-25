package io.github.angle084.weatherbridge.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class ReleaseUiTest {
    @Test fun compactTitleKeepsRestartGlassEvenWhenHomeFitsOnScreen() {
        assertFalse(showRestartGlass(false, 0f))
        assertFalse(showRestartGlass(false, 0.32f))
        assertTrue(showRestartGlass(false, 1f / 3f))
        assertTrue(showRestartGlass(false, 1f))
        assertFalse(showRestartGlass(false, 0f))
    }

    @Test fun longListsRetainTheOriginalFloatingTrigger() {
        assertTrue(showRestartGlass(true, 0f))
        assertTrue(showRestartGlass(true, 0.8f))
    }

    @Test fun sameBuildOpensTheArchiveOnlyOnce() {
        val cache = BuildCache()
        var reads = 0
        repeat(6) { assertTrue(cache.matches("weather", 1, 10, "a") { reads++; true }) }
        assertEquals(1, reads)
        assertTrue(cache.matches("core", 1, 10, "a") { reads++; true })
        assertEquals(2, reads)
    }

    @Test fun updatesAndReinstallsAreRechecked() {
        val cache = BuildCache()
        var reads = 0
        fun check(v: Long, t: Long, path: String) = cache.matches("weather", v, t, path) { reads++; true }
        assertTrue(check(1, 10, "a"))
        assertTrue(check(2, 10, "a"))
        assertTrue(check(2, 11, "a"))
        assertTrue(check(2, 11, "b"))
        assertEquals(4, reads)
    }

    @Test fun unavailableOrMismatchingApksAreNotCached() {
        val cache = BuildCache()
        assertFalse(cache.matches("core", 1, 1, null) { error("missing path") })
        assertFalse(cache.matches("core", 1, 1, "a") { false })
        assertTrue(cache.matches("core", 1, 1, "a") { true })
        assertFalse(cache.matches("core", 1, 1, null) { true })
        assertFalse(cache.matches("core", 1, 1, "a") { false })
    }

    @Test fun listPaddingTracksTitleAndBottomBarWithoutRecreation() {
        var top = 120.dp
        var bottom = 74.dp
        val padding = PagePadding(object : PaddingValues {
            override fun calculateTopPadding() = top
            override fun calculateBottomPadding() = bottom
            override fun calculateLeftPadding(layoutDirection: LayoutDirection) = if (layoutDirection == LayoutDirection.Ltr) 4.dp else 0.dp
            override fun calculateRightPadding(layoutDirection: LayoutDirection) = if (layoutDirection == LayoutDirection.Rtl) 4.dp else 0.dp
        })
        assertEquals(130.dp, padding.calculateTopPadding())
        assertEquals(98.dp, padding.calculateBottomPadding())
        top = 60.dp
        bottom = 90.dp
        assertEquals(70.dp, padding.calculateTopPadding())
        assertEquals(114.dp, padding.calculateBottomPadding())
        assertEquals(22.dp, padding.calculateLeftPadding(LayoutDirection.Ltr))
        assertEquals(22.dp, padding.calculateRightPadding(LayoutDirection.Rtl))
    }
}
