package io.github.angle084.weatherbridge.ui

import org.junit.Assert.*
import org.junit.Test

class RestartPlanTest {
    @Test fun probeIsReadOnly() {
        assertEquals("/system/bin/id -u", RestartPlan.PROBE)
    }

    @Test fun eachOperationOnlyStopsOneExactPackage() {
        for (scope in Scope.entries) {
            val script = RestartPlan.command(scope, 10197)
            val stop = script.lines().filter { it.contains("stop-app") }
            assertEquals(1, stop.size)
            assertTrue(stop.single().startsWith("/system/bin/am stop-app --user 0 ${scope.pkg} "))
            assertTrue(script.indexOf("id -u") < script.indexOf("stop-app"))
            assertTrue(script.indexOf("get-current-user") < script.indexOf("stop-app"))
            assertFalse(Regex("force-stop|killall|pkill|reboot|mount|pm clear|--user all").containsMatchIn(script))
        }
    }

    @Test fun sdkOnlyRequestsPublicTypeAndNeverStartsWeather() {
        val script = RestartPlan.command(Scope.SDK, 10197)
        assertTrue(script.contains("content gettype --user 0 --uri content://com.miui.weather2.analytics_provider"))
        assertFalse(script.contains("am start"))
        assertFalse(script.contains("content query"))
    }

    @Test fun weatherIsReopenedForTheSameUser() {
        val script = RestartPlan.command(Scope.WEATHER, 1010297)
        assertTrue(script.contains("stop-app --user 10 com.miui.weather2 "))
        assertTrue(script.contains("am start -W --user 10 -n com.miui.weather2/.ActivityWeatherMain"))
        assertTrue(script.contains("1010297"))
        assertFalse(script.contains("com.miui.core"))
    }

    @Test fun invalidUidNeverBuildsACommand() {
        assertThrows(IllegalArgumentException::class.java) { RestartPlan.command(Scope.SDK, -1) }
        assertThrows(IllegalArgumentException::class.java) { RestartPlan.command(Scope.SDK, 1000) }
        assertThrows(IllegalArgumentException::class.java) { RestartPlan.command(Scope.SDK, 101000) }
    }

    @Test fun noNewPidIsNotSuccess() {
        for (target in Scope.entries) {
            assertEquals(ActionResult.FAILED, RestartPlan.result(target, 55))
            assertEquals(ActionResult.TIMEOUT, RestartPlan.result(target, null))
            assertEquals(ActionResult.NOT_AUTHORIZED, RestartPlan.result(target, 51))
            assertEquals(ActionResult.FAILED, RestartPlan.result(target, 52))
        }
        assertEquals(ActionResult.WAITING_FOR_SYSTEM, RestartPlan.result(Scope.SDK, 54))
        assertEquals(ActionResult.FAILED, RestartPlan.result(Scope.WEATHER, 54))
        assertEquals(ActionResult.WEATHER_STARTED, RestartPlan.result(Scope.WEATHER, 0))
        assertEquals(ActionResult.SDK_STARTED, RestartPlan.result(Scope.SDK, 0))
    }

    @Test fun scopeRequirementsAreIndependent() {
        val compatible = PackageStatus("test", true)
        val partial = ScreenState(connection = Connection.PARTIAL, weather = compatible)
        assertTrue(partial.coreReady)
        assertFalse(partial.rainReady)
        val ready = partial.copy(connection = Connection.READY, weatherScope = true)
        assertTrue(ready.rainReady)
        assertFalse(ready.copy(weather = null).rainReady)
        assertFalse(ready.copy(connection = Connection.NO_SCOPE).rainReady)
    }
}
