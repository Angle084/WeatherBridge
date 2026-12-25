package io.github.angle084.weatherbridge.hook;

import org.junit.Test;
import java.util.concurrent.FutureTask;
import io.github.angle084.weatherbridge.Contract;
import static org.junit.Assert.*;

public class AqiWindowTest {
    private final AqiWindow window = new AqiWindow();
    private boolean take() { return window.take(Contract.CORE, 1202618, false); }

    @Test public void disabledAndOutsideNeverModify() throws Throwable {
        assertFalse(take());
        Object result = window.duringLayout(false, () -> { assertFalse(take()); return "native"; });
        assertEquals("native", result);
        assertFalse(take());
    }

    @Test public void acceptsEveryAvailableNonDefaultLocaleWithoutAWhitelist() throws Throwable {
        for (java.util.Locale locale : java.util.Locale.getAvailableLocales()) {
            window.duringLayout(true, () -> {
                assertEquals(locale.toLanguageTag(), !java.util.Locale.SIMPLIFIED_CHINESE.equals(locale),
                        window.take(Contract.CORE, 1202618, locale));
                return null;
            });
        }
    }

    @Test public void handlesScriptsRegionsAndMissingLocales() throws Throwable {
        for (String tag : new String[]{"zh-Hant-HK", "zh-TW", "en-US", "de-DE", "ar-EG", "ja-JP", "ko-KR", "th-TH", "fr-CA", "bo-CN"}) {
            window.duringLayout(true, () -> {
                assertTrue(tag, window.take(Contract.CORE, 1202618, java.util.Locale.forLanguageTag(tag)));
                return null;
            });
        }
        window.duringLayout(true, () -> { assertFalse(window.take(Contract.CORE, 1202618, null)); return null; });
    }

    @Test public void singleUseOnly() throws Throwable {
        window.duringLayout(true, () -> {
            assertTrue(take());
            assertFalse(take());
            return null;
        });
        assertFalse(take());
    }

    @Test public void neverOverrideSimplifiedChinese() throws Throwable {
        window.duringLayout(true, () -> {
            assertFalse(window.take(Contract.CORE, 1202618, true));
            assertFalse(take());
            return null;
        });
    }

    @Test public void rejectUnknownBuildAndOtherPackage() throws Throwable {
        window.duringLayout(true, () -> { assertFalse(window.take(Contract.CORE, 1202619, false)); return null; });
        window.duringLayout(true, () -> { assertFalse(window.take(Contract.WEATHER, 1202618, false)); return null; });
    }

    @Test public void exceptionEscapesExactlyOnceAndClosesWindow() {
        Throwable failure = new IllegalStateException("host exception");
        int[] calls = {0};
        Throwable caught = assertThrows(Throwable.class, () -> window.duringLayout(true, () -> {
            calls[0]++;
            throw failure;
        }));
        assertSame(failure, caught);
        assertEquals(1, calls[0]);
        assertFalse(take());
    }

    @Test public void nestedLayoutsRestoreOuterState() throws Throwable {
        window.duringLayout(true, () -> {
            window.duringLayout(false, () -> { assertFalse(take()); return null; });
            assertTrue(take());
            window.duringLayout(true, () -> { assertTrue(take()); return null; });
            assertFalse(take());
            return null;
        });
        assertFalse(window.active());
    }

    @Test public void rainAndAirQualityHaveIndependentOptIns() throws Throwable {
        AqiWindow rain = new AqiWindow();
        for (boolean aqiOn : new boolean[]{false, true}) {
            for (boolean rainOn : new boolean[]{false, true}) {
                window.duringLayout(aqiOn, () -> {
                    assertFalse(rain.active());
                    assertEquals(aqiOn, window.take(Contract.CORE, 1202618, java.util.Locale.JAPAN));
                    return null;
                });
                rain.duringLayout(rainOn, () -> {
                    assertFalse(window.active());
                    assertEquals(rainOn, rain.take(Contract.CORE, 1202618, java.util.Locale.JAPAN));
                    return null;
                });
            }
        }
    }

    @Test public void anotherThreadCannotConsumeTheWindow() throws Throwable {
        window.duringLayout(true, () -> {
            FutureTask<Boolean> task = new FutureTask<>(this::take);
            new Thread(task).start();
            assertFalse(task.get());
            assertTrue(take());
            return null;
        });
    }
}
