package app.mrcool.extension.smartlauncher;

import android.os.Looper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Build 660340 host bindings. No launcher classes are packaged with the extension. */
final class Launcher034 {
    private Launcher034() {}

    static Class<?> type(String name) throws ReflectiveOperationException {
        return Class.forName(name);
    }

    static Object field(Object owner, String name) throws ReflectiveOperationException {
        Class<?> cls = owner instanceof Class ? (Class<?>) owner : owner.getClass();
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner instanceof Class ? null : owner);
    }

    static Object call(Object owner, String name, Class<?>[] signature, Object... args)
            throws ReflectiveOperationException {
        Class<?> cls = owner instanceof Class ? (Class<?>) owner : owner.getClass();
        Method method = cls.getMethod(name, signature);
        return method.invoke(owner instanceof Class ? null : owner, args);
    }

    static Object get(Object owner, String name) throws ReflectiveOperationException {
        return call(owner, name, new Class<?>[0]);
    }

    static Object create(String name, Class<?>[] signature, Object... args)
            throws ReflectiveOperationException {
        Constructor<?> constructor = type(name).getDeclaredConstructor(signature);
        constructor.setAccessible(true);
        return constructor.newInstance(args);
    }

    // Use the launcher's Kotlin runtime. Its suspend methods may return immediately
    // or resume the supplied continuation after Room or the blur worker finishes.
    static Object run(Object block) throws ReflectiveOperationException {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Main thread");
        Object io = get(type("kotlinx.coroutines.Dispatchers"), "getIO");
        return call(type("kotlinx.coroutines.BuildersKt"), "runBlocking",
                new Class<?>[]{type("qk2"), type("s45")}, io, block);
    }

    static Object await(Object owner, String name, Class<?>[] signature, Object... args)
            throws ReflectiveOperationException {
        Class<?> function = type("s45");
        Object block = Proxy.newProxyInstance(function.getClassLoader(), new Class<?>[]{function},
                (proxy, method, values) -> {
                    switch (method.getName()) {
                        case "invoke":
                            for (int i = 0; i < signature.length; i++) {
                                if (signature[i] == type("zi2")) args[i] = values[1];
                            }
                            return call(owner, name, signature, args);
                        case "toString": return "Smart Launcher " + name;
                        case "equals": return proxy == values[0];
                        case "hashCode": return System.identityHashCode(proxy);
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
        return run(block);
    }
}
