package com.betterleveling.integration.cobblemon;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Name-based zero-argument getter calls on Cobblemon objects, cached per runtime class. */
final class Reflect {

    private static final ClassValue<Map<String, Method>> GETTERS = new ClassValue<>() {
        @Override
        protected Map<String, Method> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    private Reflect() {
    }

    static Object get(Object target, String getter) {
        Objects.requireNonNull(target, () -> "target of " + getter + "()");
        Method method = GETTERS.get(target.getClass()).computeIfAbsent(getter, name -> publicGetter(target.getClass(), name));
        try {
            return method.invoke(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot call " + getter + "() on " + target.getClass().getName(), e);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(getter + "() failed on " + target.getClass().getName(), e.getCause());
        }
    }

    static boolean getBoolean(Object target, String getter) {
        return (Boolean) get(target, getter);
    }

    /** The constant's name for an enum value, or null for null. */
    static String enumName(Object value) {
        return value == null ? null : ((Enum<?>) value).name();
    }

    static void requireGetters(ClassLoader loader, String className, Iterable<String> getters)
            throws ReflectiveOperationException {
        Class<?> type = Class.forName(className, false, loader);
        for (String getter : getters) {
            Method method = type.getMethod(getter);
            if (Modifier.isStatic(method.getModifiers())) {
                throw new NoSuchMethodException(className + "." + getter + "() is static");
            }
        }
    }

    private static Method publicGetter(Class<?> type, String name) {
        Deque<Class<?>> queue = new ArrayDeque<>();
        Set<Class<?>> seen = new HashSet<>();
        queue.add(type);
        while (!queue.isEmpty()) {
            Class<?> current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            if (Modifier.isPublic(current.getModifiers())) {
                try {
                    Method method = current.getMethod(name);
                    if (Modifier.isPublic(method.getDeclaringClass().getModifiers()) && !Modifier.isStatic(method.getModifiers())) {
                        return method;
                    }
                } catch (NoSuchMethodException ignored) {
                    // keep searching supertypes
                }
            }
            if (current.getSuperclass() != null) {
                queue.add(current.getSuperclass());
            }
            queue.addAll(List.of(current.getInterfaces()));
        }
        throw new IllegalStateException("No public " + name + "() on " + type.getName());
    }
}
