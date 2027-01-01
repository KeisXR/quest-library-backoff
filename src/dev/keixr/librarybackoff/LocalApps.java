package dev.keixr.librarybackoff;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class LocalApps {
    // Quest 3 build 53145330044500520. See README for the device inventory and exclusions.
    static final Set<String> SYSTEM = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "com.oculus.browser",
        "com.oculus.hzosgallery",
        "com.oculus.store"
    )));

    static boolean publish(String name, boolean sideloaded, boolean managed, String status) {
        return !managed && "INSTALLED".equals(status) && (sideloaded || SYSTEM.contains(name));
    }

    static boolean inAll(long origins) {
        return origins == 0 || (origins & 2L) != 0;
    }
}
