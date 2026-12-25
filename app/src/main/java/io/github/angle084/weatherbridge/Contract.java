package io.github.angle084.weatherbridge;

import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Shared by the settings process and the module. No Android UI or Xposed dependencies. */
public final class Contract {
    public static final String CORE = "com.miui.core";
    public static final String WEATHER = "com.miui.weather2";
    public static final String GROUP = "weatherbridge_v1";
    public static final String AQI = "aqi_map";
    public static final String RAIN = "rain_map";
    public static final long WEATHER_VERSION = 180001040L;

    public static boolean matchesWeather(String apk) {
        if (apk == null) return false;
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry lib = zip.getEntry("lib/arm64-v8a/libapp.so");
            return lib != null && lib.getCrc() == 0x22b5fc83L && lib.getSize() == 10486704L;
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }
    public static final long CORE_VERSION = 1202618L;
    public static final int API = 102;
    public static final long FIRST_RELOADABLE = 3L;

    private Contract() {}

    // A compatibility fingerprint, not a trust or authenticity check. Avoid reading 7 MB on startup.
    public static boolean matchesDex(String apk) {
        if (apk == null) return false;
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry dex = zip.getEntry("classes.dex");
            return dex != null && zip.getEntry("classes2.dex") == null
                    && matchesBuild(dex.getCrc(), dex.getSize());
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    public static boolean matchesBuild(long crc, long length) {
        return crc == 0xac54a5e6L && length == 7391716L;
    }

    public static boolean accepts(String pkg, String process, boolean first, int api) {
        return first && api >= API && CORE.equals(pkg) && CORE.equals(process);
    }
}
