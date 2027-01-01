package dev.keixr.librarybackoff;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ProviderTest {
    public interface Fn { Object invoke(); }
    public static void main(String[] args) {
        if (LocalApps.SYSTEM.size() != 3
                || !LocalApps.publish("com.oculus.hzosgallery", false, false, "INSTALLED")
                || !LocalApps.publish("com.oculus.store", false, false, "INSTALLED")
                || LocalApps.publish("com.oculus.metacam", false, false, "INSTALLED")
                || LocalApps.publish("com.android.documentsui", false, false, "INSTALLED")
                || LocalApps.publish("com.meta.HyperscapeHmdCapture", false, false, "INSTALLED")
                || !LocalApps.publish("app.rincast.vr", true, false, "INSTALLED")
                || !LocalApps.publish("com.oculus.browser", false, false, "INSTALLED")
                || LocalApps.publish("com.oculus.ocms", false, false, "INSTALLED")
                || LocalApps.publish("com.oculus.browser", true, true, "INSTALLED")
                || LocalApps.publish("app.rincast.vr", true, false, "UNINSTALLED")
                || !LocalApps.inAll(0) || !LocalApps.inAll(6) || LocalApps.inAll(1)
                || LocalApps.inAll(4)) throw new AssertionError("Local app filter");
        System.out.println("PASS: sideloads, visible system apps, exclusions, origin masks");
        List<Long> waits = new ArrayList<>();
        Object[] replies = {null, "", "123", "0", null};
        Fn original = new Fn() {
            int index;
            public Object invoke() { return replies[index++]; }
        };
        Fn wrapped = (Fn) UserIdProvider.wrap(Fn.class, original, waits::add);
        int expected = 0;
        for (Object reply : replies) {
            if (reply == null || "".equals(reply)) expected++;
            if (wrapped.invoke() != reply || waits.size() != expected) throw new AssertionError();
        }
        RuntimeException failure = new IllegalStateException();
        Fn broken = () -> { throw failure; };
        try {
            ((Fn) UserIdProvider.wrap(Fn.class, broken, waits::add)).invoke();
            throw new AssertionError();
        } catch (RuntimeException e) {
            if (e != failure) throw new AssertionError(e);
        }
        if (!waits.equals(Arrays.asList(1000L, 1000L, 1000L))) throw new AssertionError(waits);
        System.out.println("PASS: null, empty, nonempty, recovery, repeated retries, original exception");
    }
}
