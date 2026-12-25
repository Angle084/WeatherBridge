package io.github.angle084.weatherbridge.hook;

import org.junit.Test;
import java.io.File;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.nio.file.Files;
import io.github.angle084.weatherbridge.Contract;
import static org.junit.Assert.*;

public class ContractTest {
    @Test public void acceptsOnlyFirstPackageOfCoreMainProcess() {
        String core = "com.miui.core";
        assertTrue(Contract.accepts(core, core, true, 102));
        assertTrue(Contract.accepts(core, core, true, 103));
        assertFalse(Contract.accepts(core, core, true, 101));
        assertFalse(Contract.accepts(core, core, false, 102));
        assertFalse(Contract.accepts(core, "com.miui.core:other", true, 102));
        assertFalse(Contract.accepts("com.miui.weather2", core, true, 102));
        assertFalse(Contract.accepts("android", "system_server", true, 102));
        assertFalse(Contract.accepts(core, null, true, 102));
    }

    @Test public void rejectUnexpectedWeatherLibraries() throws Exception {
        assertFalse(Contract.matchesWeather(null));
        File tmp = File.createTempFile("weatherbridge-rain-", ".apk");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp.toPath()))) {
                zip.putNextEntry(new ZipEntry("lib/arm64-v8a/libapp.so"));
                zip.write(new byte[]{1, 2, 3});
                zip.closeEntry();
            }
            assertFalse(Contract.matchesWeather(tmp.getPath()));
        } finally { Files.deleteIfExists(tmp.toPath()); }
    }

    @Test public void exactCodeBuildRequired() {
        assertTrue(Contract.matchesBuild(0xac54a5e6L, 7391716));
        assertFalse(Contract.matchesBuild(0xac54a5e5L, 7391716));
        assertFalse(Contract.matchesBuild(0xac54a5e6L, 7391715));
    }

    @Test public void missingCorruptAndUnrecognizedApksAreIgnored() throws Exception {
        assertFalse(Contract.matchesDex(null));
        File tmp = File.createTempFile("weatherbridge-unit-", ".apk");
        try {
            assertFalse(Contract.matchesDex(tmp.getPath()));
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp.toPath()))) {
                zip.putNextEntry(new ZipEntry("classes.dex"));
                zip.write(new byte[]{1, 2, 3});
                zip.closeEntry();
            }
            assertFalse(Contract.matchesDex(tmp.getPath()));
        } finally { Files.deleteIfExists(tmp.toPath()); }
    }
}
