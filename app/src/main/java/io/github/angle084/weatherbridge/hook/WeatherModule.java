package io.github.angle084.weatherbridge.hook;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.Log;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.angle084.weatherbridge.Contract;
import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.error.XposedFrameworkError;
import java.util.HashMap;
import java.util.Map;
import io.github.libxposed.api.XposedModule;

/** Allow one locale-only lookup per verified map layout. Never replace the ROM edition test. */
public final class WeatherModule extends XposedModule {
    private static final String TAG = "WeatherBridge";
    private static final String PREFIX = "com.miui.weather2map.";
    private final AqiWindow window = new AqiWindow();
    private final AqiWindow rainWindow = new AqiWindow();
    private final AtomicBoolean loggedRain = new AtomicBoolean();
    private final AtomicBoolean installed = new AtomicBoolean();
    private final AtomicBoolean loggedResult = new AtomicBoolean();
    private final AtomicBoolean loggedFailure = new AtomicBoolean();
    private String process;
    private volatile SharedPreferences preferences;
    private volatile long coreVersion = -1;
    private volatile boolean ready;
    private static final String SCHEMA = "wb-core-1";
    private static final String GATE = "wb.locale";
    private static final String MODERN = "wb.aqi.modern";
    private static final String LEGACY = "wb.aqi.legacy";
    private static final String RAIN = "wb.rain.detail";

    private Hooker callback(String id) {
        return switch (id) {
            case GATE -> chain -> {
                boolean rain = rainWindow.active();
                AqiWindow active = rain ? rainWindow : window;
                if (!active.active() || !(chain.getArg(0) instanceof Context context)) return chain.proceed();
                Context local = mapContext(active, context);
                if (local == null) return chain.proceed();
                Object result = chain.proceed(new Object[]{local});
                if ((rain ? loggedRain : loggedResult).compareAndSet(false, true)) {
                    log(Log.INFO, TAG, (rain ? "Rain" : "AQI") + ": localized check returned " + Boolean.TRUE.equals(result));
                }
                return result;
            };
            case MODERN, LEGACY -> chain -> window.duringLayout(enabled(Contract.AQI), chain::proceed);
            case RAIN -> chain -> rainWindow.duringLayout(enabled(Contract.RAIN), chain::proceed);
            default -> throw new IllegalArgumentException("Unknown map callback");
        };
    }

    // Only the Java side is reloadable. There are no native hooks, module-owned threads or
    // preference listeners in this process. Pass a string, never a module-owned instance.
    @Override public boolean onHotReloading(HotReloadingParam param) {
        if (!ready || !Contract.CORE.equals(process)) return false;
        param.setSavedInstanceState(SCHEMA);
        return true;
    }

    @Override public void onHotReloaded(HotReloadedParam param) {
        if (param.isSystemServer() || !Contract.CORE.equals(param.getProcessName()) ||
                !SCHEMA.equals(param.getSavedInstanceState()) || getApiVersion() < Contract.API) {
            throw new IllegalStateException("Restart required: incompatible module generation");
        }
        Map<String, HookHandle> handles = new HashMap<>();
        for (HookHandle handle : param.getOldHookHandles()) {
            if (handle.getId() == null || handles.put(handle.getId(), handle) != null) {
                throw new IllegalStateException("Restart required: invalid hook set");
            }
        }
        if (handles.size() != 4) throw new IllegalStateException("Restart required: incomplete hook set");
        verify(handles.get(GATE), "tools.z", "y", boolean.class, Context.class);
        verify(handles.get(MODERN), "fragment.FragmentAqiDetail", "n0", void.class);
        verify(handles.get(LEGACY), "ActivityAqiDetail", "F0", void.class);
        verify(handles.get(RAIN), "fragment.FragmentMinuteRain", "onCreate", void.class, Bundle.class);
        process = param.getProcessName();
        preferences = getRemotePreferences(Contract.GROUP);
        installed.set(true);
        for (String id : new String[]{GATE, MODERN, LEGACY, RAIN}) {
            handles.get(id).replaceHook(callback(id));
        }
        ready = true;
        log(Log.INFO, TAG, "System SDK: map adapters reloaded");
    }

    private static void verify(HookHandle handle, String type, String name, Class<?> result, Class<?>... args) {
        if (handle == null || !(handle.getExecutable() instanceof Method method)
                || !method.getDeclaringClass().getName().equals(PREFIX + type) || !method.getName().equals(name)
                || method.getReturnType() != result || !java.util.Arrays.equals(method.getParameterTypes(), args)
                || Modifier.isStatic(method.getModifiers()) != (result == boolean.class)) {
            throw new IllegalStateException("Restart required: map hook signature changed");
        }
    }

    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        if (!param.isSystemServer()) process = param.getProcessName();
    }

    @Override public void onPackageReady(PackageReadyParam param) {
        if (!Contract.accepts(param.getPackageName(), process, param.isFirstPackage(), getApiVersion())
                || !installed.compareAndSet(false, true)) return;
        HookHandle gateHandle = null;
        HookHandle fragmentHandle = null;
        final Method fragment;
        final Method legacy;
        try {
            if (!Contract.matchesDex(param.getApplicationInfo().sourceDir)) {
                log(Log.WARN, TAG, "AQI: unrecognized XmsCore build, leaving it untouched");
                return;
            }
            ClassLoader loader = param.getClassLoader();
            Method gate = Class.forName(PREFIX + "tools.z", false, loader)
                    .getDeclaredMethod("y", Context.class);
            fragment = layoutMethod(loader, "fragment.FragmentAqiDetail", "n0");
            legacy = layoutMethod(loader, "ActivityAqiDetail", "F0");
            if (!Modifier.isStatic(gate.getModifiers()) || gate.getReturnType() != boolean.class) {
                throw new NoSuchMethodException("AQI predicate signature changed");
            }
            preferences = getRemotePreferences(Contract.GROUP);
            gateHandle = hook(gate).setId(GATE).intercept(callback(GATE));
            fragmentHandle = hook(fragment).setId(MODERN).intercept(callback(MODERN));
            hook(legacy).setId(LEGACY).intercept(callback(LEGACY));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | XposedFrameworkError error) {
            remove(fragmentHandle);
            remove(gateHandle);
            warnOnce(error);
            return;
        }
        try {
            boolean modern = deoptimize(fragment);
            boolean old = deoptimize(legacy);
            log(Log.INFO, TAG, "AQI: registered; deopt modern=" + modern + ", legacy=" + old);
        } catch (RuntimeException | LinkageError | XposedFrameworkError error) {
            warnOnce(error);
        }
        // Failure of the optional rain adapter must not remove the tested AQI hooks.
        try {
            Method rain = Class.forName(PREFIX + "fragment.FragmentMinuteRain", false, param.getClassLoader())
                    .getDeclaredMethod("onCreate", Bundle.class);
            if (Modifier.isStatic(rain.getModifiers()) || rain.getReturnType() != void.class) return;
            hook(rain).setId(RAIN).intercept(callback(RAIN));
            ready = true;
            log(Log.INFO, TAG, "Rain: detail registered; deopt=" + deoptimize(rain));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | XposedFrameworkError error) {
            log(Log.WARN, TAG, "Rain: detail unavailable: " + error.getClass().getSimpleName());
        }
    }

    private static Method layoutMethod(ClassLoader loader, String type, String name)
            throws ReflectiveOperationException {
        Method method = Class.forName(PREFIX + type, false, loader).getDeclaredMethod(name);
        if (Modifier.isStatic(method.getModifiers()) || method.getReturnType() != void.class) {
            throw new NoSuchMethodException("Unexpected AQI layout signature");
        }
        return method;
    }

    private boolean enabled(String key) {
        try {
            return preferences != null && preferences.getBoolean(key, false);
        } catch (RuntimeException | XposedFrameworkError error) {
            warnOnce(error);
            return false;
        }
    }

    private Context mapContext(AqiWindow active, Context context) {
        try {
            if (!Contract.CORE.equals(context.getPackageName())) return null;
            if (coreVersion < 0) {
                coreVersion = context.getPackageManager().getPackageInfo(Contract.CORE,
                        PackageManager.PackageInfoFlags.of(0)).getLongVersionCode();
            }
            Locale current = context.getResources().getConfiguration().getLocales().get(0);
            if (!active.take(context.getPackageName(), coreVersion, current)) return null;
            Configuration override = new Configuration();
            override.setLocale(Locale.SIMPLIFIED_CHINESE);
            // Immutable derived context, never applied to the activity, resources or process.
            return context.createConfigurationContext(override);
        } catch (PackageManager.NameNotFoundException | RuntimeException | LinkageError | XposedFrameworkError error) {
            warnOnce(error);
            return null;
        }
    }

    private void remove(HookHandle handle) {
        if (handle == null) return;
        try { handle.unhook(); } catch (RuntimeException | LinkageError | XposedFrameworkError error) { warnOnce(error); }
    }

    private void warnOnce(Throwable error) {
        if (loggedFailure.compareAndSet(false, true)) {
            log(Log.WARN, TAG, "AQI: compatibility warning: " + error.getClass().getSimpleName());
        }
    }
}
