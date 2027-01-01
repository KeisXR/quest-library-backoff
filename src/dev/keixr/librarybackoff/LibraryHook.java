package dev.keixr.librarybackoff;

import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Constructor;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class LibraryHook implements IXposedHookLoadPackage {
    private static final String TAG = "QuestLibBackoff";
    private static final String TARGET = "com.oculus.panelapp.library";
    private static final String REPO =
        "com.oculus.userdata.activeimmersive.impl.ActiveImmersiveRepositoryImpl";
    private static final int ID_ARG = 7;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (!p.packageName.equals(p.processName)) return;
        if (OcmsHook.TARGET.equals(p.packageName)) {
            try (ZipFile apk = new ZipFile(p.appInfo.sourceDir)) {
                ZipEntry dex = apk.getEntry("classes.dex");
                if (dex == null || dex.getSize() != 9576132L || dex.getCrc() != 0xa04300d0L) {
                    Log.w(TAG, "Unsupported OCMS DEX, skipping");
                    return;
                }
                new OcmsHook(p.classLoader).install();
            } catch (Exception | LinkageError e) {
                Log.e(TAG, "OCMS hook initialization failed", e);
            }
            return;
        }
        if (!TARGET.equals(p.packageName)) return;
        try {
            // R8 names and constructor slots change between builds. Match the tested DEX only.
            try (ZipFile apk = new ZipFile(p.appInfo.sourceDir)) {
                ZipEntry dex = apk.getEntry("classes.dex");
                if (dex == null || dex.getSize() != 9220036L || dex.getCrc() != 0x071917eaL) {
                    Log.w(TAG, "Unsupported Library DEX, skipping");
                    return;
                }
            }
            Class<?> repo = Class.forName(REPO, false, p.classLoader);
            Class<?> fn = repo.getDeclaredField("A04").getType();
            Constructor<?>[] constructors = repo.getDeclaredConstructors();
            if (!fn.getName().equals("X.0H9") || !fn.isInterface()
                    || fn.getMethod("invoke").getReturnType() != Object.class
                    || constructors.length != 1 || constructors[0].getParameterCount() != 10
                    || constructors[0].getParameterTypes()[ID_ARG] != fn) {
                Log.w(TAG, "Unexpected provider signature, skipping");
                return;
            }
            XposedBridge.hookMethod(constructors[0], new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Object provider = param.args[ID_ARG];
                    if (!fn.isInstance(provider)) return;
                    try {
                        // Only this repository receives the wrapper. The provider class is shared.
                        param.args[ID_ARG] = UserIdProvider.wrap(fn, provider, millis -> {
                            if (UserIdProvider.firstWait()) Log.i(TAG, "Empty ID, retry delay active");
                            SystemClock.sleep(millis);
                        });
                        Log.i(TAG, "Wrapped active immersive user ID provider");
                    } catch (RuntimeException | LinkageError e) {
                        Log.e(TAG, "Provider unchanged", e);
                    }
                }
            });
            Log.i(TAG, "Installed constructor hook");
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "Skipping Library hook", e);
        }
    }
}
