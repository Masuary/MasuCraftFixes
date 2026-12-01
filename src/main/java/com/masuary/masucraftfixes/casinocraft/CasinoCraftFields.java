package com.masuary.masucraftfixes.casinocraft;

import com.masuary.masucraftfixes.MasuCraftFixes;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads CasinoCraft's members by name (MasuCraftFixes does not compile against CasinoCraft). Lookups are cached; a
 * member that is missing (another CasinoCraft version) is reported once with one WARN and then reads as the fallback,
 * so the audit lines show it instead of failing every packet.
 */
final class CasinoCraftFields {

    private static final Map<String, Optional<Field>> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Method>> METHODS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED_MISSING_MEMBERS = ConcurrentHashMap.newKeySet();

    private CasinoCraftFields() {
    }

    static Object staticField(String className, String fieldName) {
        Optional<Field> field = FIELDS.computeIfAbsent(className + "#" + fieldName,
                key -> findStaticField(className, fieldName));
        return field.map(found -> read(found, null)).orElse(null);
    }

    static Object instanceField(Object target, String fieldName) {
        if (target == null) {
            return null;
        }
        Class<?> targetClass = target.getClass();
        Optional<Field> field = FIELDS.computeIfAbsent(targetClass.getName() + "#" + fieldName,
                key -> findInstanceField(targetClass, fieldName));
        return field.map(found -> read(found, target)).orElse(null);
    }

    static Object invokeWithoutArguments(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        Class<?> targetClass = target.getClass();
        Optional<Method> method = METHODS.computeIfAbsent(targetClass.getName() + "#" + methodName + "()",
                key -> findMethod(targetClass, methodName));
        return method.map(found -> invoke(found, target)).orElse(null);
    }

    static int intField(Object target, String fieldName, int fallback) {
        return instanceField(target, fieldName) instanceof Integer value ? value : fallback;
    }

    static int staticIntField(String className, String fieldName, int fallback) {
        return staticField(className, fieldName) instanceof Integer value ? value : fallback;
    }

    static boolean staticBooleanField(String className, String fieldName, boolean fallback) {
        return staticField(className, fieldName) instanceof Boolean value ? value : fallback;
    }

    private static Optional<Field> findStaticField(String className, String fieldName) {
        try {
            Class<?> ownerClass = Class.forName(className, false, CasinoCraftFields.class.getClassLoader());
            return accessible(ownerClass.getDeclaredField(fieldName));
        } catch (ClassNotFoundException | NoSuchFieldException missing) {
            reportMissing(className + "." + fieldName);
            return Optional.empty();
        }
    }

    private static Optional<Field> findInstanceField(Class<?> targetClass, String fieldName) {
        for (Class<?> type = targetClass; type != null; type = type.getSuperclass()) {
            try {
                return accessible(type.getDeclaredField(fieldName));
            } catch (NoSuchFieldException notDeclaredHere) {
                continue;
            }
        }
        reportMissing(targetClass.getName() + "." + fieldName);
        return Optional.empty();
    }

    private static Optional<Method> findMethod(Class<?> targetClass, String methodName) {
        for (Class<?> type = targetClass; type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(methodName);
                method.setAccessible(true);
                return Optional.of(method);
            } catch (NoSuchMethodException notDeclaredHere) {
                continue;
            }
        }
        reportMissing(targetClass.getName() + "." + methodName + "()");
        return Optional.empty();
    }

    private static Optional<Field> accessible(Field field) {
        field.setAccessible(true);
        return Optional.of(field);
    }

    private static Object read(Field field, Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException unreadable) {
            throw new IllegalStateException("CasinoCraft field " + field + " is not readable after setAccessible", unreadable);
        }
    }

    private static Object invoke(Method method, Object target) {
        try {
            return method.invoke(target);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("CasinoCraft method " + method + " failed", failure);
        }
    }

    private static void reportMissing(String member) {
        if (REPORTED_MISSING_MEMBERS.add(member)) {
            MasuCraftFixes.LOGGER.warn("[CasinoCraftAudit] {} does not exist in this CasinoCraft version (tested: 19.0);"
                    + " audit lines show a fallback value for it", member);
        }
    }
}
