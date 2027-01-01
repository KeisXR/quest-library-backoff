package dev.keixr.librarybackoff;

import android.app.Application;
import android.content.Context;
import android.os.Binder;
import android.util.Log;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import static de.robv.android.xposed.XposedHelpers.*;

/** OCMS 1049.0.0.226.1665 only. Keep the library's existing installation and access checks. */
final class OcmsHook {
    static final String TARGET = "com.oculus.ocms";
    private static final String TAG = "QuestLibBackoff";
    private static final String AM = TARGET + ".am.";
    private final ClassLoader loader;
    private volatile int libraryUid = -1;
    private final AtomicInteger queries = new AtomicInteger();

    OcmsHook(ClassLoader loader) { this.loader = loader; }

    private Class<?> type(String suffix) throws ClassNotFoundException {
        return Class.forName(AM + suffix, false, loader);
    }

    void install() throws ReflectiveOperationException {
        Class<?> repo = type("init.LocalAppDataRepository");
        Class<?> setting = type("data.entitlement.AppSettingData");
        Class<?> proxy = type("init.proxy.AppManagerProxy");
        Method manager = repo.getDeclaredMethod("A01", repo);
        Method publish = proxy.getDeclaredMethod("A08", String.class, setting);
        manager.setAccessible(true);
        publish.setAccessible(true);
        Method scan = type("init.LocalAppDataRepository$initialize$4")
            .getDeclaredMethod("invokeSuspend", Object.class);
        XposedBridge.hookMethod(repo.getDeclaredConstructor(Application.class), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                if (p.hasThrowable()) return;
                Set<?> original = (Set<?>) getObjectField(p.thisObject, "visibleLauncherWhiteList");
                Set<Object> allowed = new HashSet<>(original);
                allowed.addAll(LocalApps.SYSTEM);
                setObjectField(p.thisObject, "visibleLauncherWhiteList", allowed);
                Application app = (Application) p.args[0];
                libraryUid = app.getPackageManager().getPackageUid("com.oculus.panelapp.library", 0);
                Log.i(TAG, "Local launcher list ready, Library uid=" + libraryUid);
            }
        });
        // Run once after the initial package scan. Later installs/removals use OCMS's own observer.
        XposedBridge.hookMethod(scan, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                try {
                    Object owner = getObjectField(p.thisObject, "this$0");
                    AtomicReference<?> ref = (AtomicReference<?>) getObjectField(owner, "cacheRef");
                    Map<?, ?> snapshot = new LinkedHashMap<>((Map<?, ?>) ref.get());
                    Object client = manager.invoke(null, owner);
                    int count = 0;
                    for (Map.Entry<?, ?> entry : snapshot.entrySet()) {
                        String name = (String) entry.getKey();
                        Object data = entry.getValue();
                        if (!setting.isInstance(data) || !LocalApps.publish(name,
                                getBooleanField(data, "isSideLoaded"), getBooleanField(data, "isInstalledByMdm"),
                                ((Enum<?>) getObjectField(data, "status")).name())) continue;
                        try {
                            publish.invoke(client, name, data);
                            count++;
                        } catch (ReflectiveOperationException e) {
                            Log.w(TAG, "Could not publish local package", e);
                        }
                    }
                    Log.i(TAG, "Local scan=" + snapshot.size() + " published=" + count
                            + " RinCast=" + snapshot.containsKey("app.rincast.vr")
                            + " Browser=" + snapshot.containsKey("com.oculus.browser"));
                } catch (Exception | LinkageError e) {
                    Log.e(TAG, "Local package publication failed", e);
                }
            }
        });
        hookEmptyFetch();
        hookCategories();
        Log.i(TAG, "OCMS hooks installed");
    }

    private void hookEmptyFetch() throws ReflectiveOperationException {
        Class<?> result = type("common.ChannelFetchResult");
        Class<?> status = type("common.ChannelFetchStatus");
        Constructor<?> copy = result.getDeclaredConstructor(type("common.ChannelID"), status,
            long.class, Set.class, Set.class, Set.class, Throwable.class, List.class,
            type("common.EntitlementFetchReason"), String.class);
        copy.setAccessible(true);
        // Only the completion callback receives a copy. Preserve all failures and the original result.
        Constructor<?> callback = type("init.AppManagerInternal$onLibraryContentFetched$1")
            .getDeclaredConstructor(result, type("init.AppManagerInternal"));
        XposedBridge.hookMethod(callback, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                Object r = p.args[0];
                if (r == null || getObjectField(r, "status") != getStaticObjectField(status, "EMPTY")
                        || getObjectField(r, "throwable") != null
                        || !"Store".equals(((Enum<?>) getObjectField(r, "channelId")).name())) return;
                p.args[0] = copy.newInstance(getObjectField(r, "channelId"), getStaticObjectField(status, "SUCCESS"),
                    getLongField(r, "fetchDuration"), getObjectField(r, "added"), getObjectField(r, "removed"),
                    getObjectField(r, "updated"), null, getObjectField(r, "postFetchTasks"),
                    getObjectField(r, "fetchReason"), getObjectField(r, "sessionId"));
                Log.i(TAG, "Resolved empty Store listing");
            }
        });
    }

    private void hookCategories() throws ReflectiveOperationException {
        Class<?> arg = Class.forName("com.meta.libraries.appmanager.aidl.PackageInfoArg", false, loader);
        Class<?> item = type("data.entitlement.PackageInfoInternal");
        Method filter = type("init.AppManagerInternal$getFilteredPackageInfoInternal$filteredList$1")
            .getDeclaredMethod("invoke", Object.class);
        Method convert = type("data.external.PackageInfoConverter").getDeclaredMethod("A00", item, arg, Context.class);
        // Adjust only the Navigator response. Do not change any cached channel or entitlement.
        XposedBridge.hookMethod(filter, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable() || !systemTile(p.args[0])) return;
                Object request = getObjectField(p.thisObject, "$arg");
                p.setResult(LocalApps.inAll(request == null ? 0 : getLongField(request, "A00")));
            }
        });
        XposedBridge.hookMethod(convert, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.getResult() != null && systemTile(p.args[0]) && getIntField(p.getResult(), "A01") == 0)
                    setIntField(p.getResult(), "A01", 1);
            }
        });
        Method list = type("init.AppManagerInternal").getDeclaredMethod("A0f", int.class, int.class, arg);
        XposedBridge.hookMethod(list, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable() || Binder.getCallingUid() != libraryUid || queries.getAndIncrement() >= 12) return;
                List<?> rows = (List<?>) p.getResult();
                boolean rin = false, browser = false;
                for (Object row : rows) {
                    Object name = getObjectField(row, "packageName");
                    rin |= "app.rincast.vr".equals(name);
                    browser |= "com.oculus.browser".equals(name);
                }
                Log.i(TAG, "Navigator origin=" + (p.args[2] == null ? 0 : getLongField(p.args[2], "A00"))
                    + " rows=" + rows.size() + " RinCast=" + rin + " Browser=" + browser);
            }
        });
    }

    private boolean systemTile(Object row) {
        return Binder.getCallingUid() == libraryUid && row != null
            && LocalApps.SYSTEM.contains(getObjectField(row, "packageName"))
            && getObjectField(row, "entitlement") == null
            && "NONE".equals(((Enum<?>) callMethod(row, "A09")).name());
    }
}
