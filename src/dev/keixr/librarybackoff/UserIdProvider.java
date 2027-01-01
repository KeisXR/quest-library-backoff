package dev.keixr.librarybackoff;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

final class UserIdProvider {
    interface Wait { void sleep(long millis); }
    private static final AtomicBoolean logged = new AtomicBoolean();
    static boolean firstWait() { return logged.compareAndSet(false, true); }

    // Prism WAIT_FOR_USER_ID semantics. Never synthesize or cache an account ID.
    static Object wrap(Class<?> fn, Object provider, Wait wait) {
        return Proxy.newProxyInstance(fn.getClassLoader(), new Class<?>[] {fn}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "equals": return proxy == args[0];
                    case "hashCode": return System.identityHashCode(proxy);
                    case "toString": return "QuestLibraryBackoffProvider";
                }
            }
            Object value;
            try {
                value = method.invoke(provider, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            if (method.getName().equals("invoke") && method.getParameterCount() == 0
                    && (value == null || "".equals(value))) {
                wait.sleep(1000L);
            }
            return value;
        });
    }
}
