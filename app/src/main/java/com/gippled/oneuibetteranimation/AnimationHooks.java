package com.gippled.oneuibetteranimation;

import android.app.AndroidAppHelper;
import android.app.Application;
import android.animation.ValueAnimator;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Rect;
import android.os.SystemClock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class AnimationHooks implements IXposedHookLoadPackage {
    private static final Set<Class<?>> HOOKED_SPRING_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Class<?>> HOOKED_BLUR_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Method> HOOKED_RADIUS_METHODS =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Class<?>> HOOKED_ANIMATION_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Class<?>> INSPECTED_TRANSITION_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Class<?>> HOOKED_CARD_ANIMATION_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<Method> HOOKED_ANIMATION_METHODS =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<String> MISSING_FIELDS = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<Object, Long> ANIMATION_STARTS =
            new ConcurrentHashMap<>();

    private volatile float stiffness = Settings.DEFAULT_STIFFNESS;
    private volatile float damping = Settings.DEFAULT_DAMPING;
    private volatile float blurDp = Settings.DEFAULT_BLUR_DP;
    private volatile float density = 1f;
    private volatile boolean transitionLogging;
    private volatile boolean centerCardTransition = true;
    private volatile String packageName;
    private volatile long lastCardAnimationAt;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackageParam) {
        packageName = loadPackageParam.packageName;
        if (!"com.sec.android.app.launcher".equals(packageName)
                && !"com.android.systemui".equals(packageName)) {
            return;
        }
        Context context = AndroidAppHelper.currentApplication();
        if (context != null) {
            readSettings(context, packageName);
        } else {
            readXposedPreferences(packageName);
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            readSettings((Context) param.args[0], packageName);
                        }
                    });
        }
        hookSpringClass(loadPackageParam.classLoader,
                "androidx.dynamicanimation.animation.SpringForce");
        hookBlurClass(loadPackageParam.classLoader, "android.view.Window");
        hookBlurClass(loadPackageParam.classLoader, "android.view.SurfaceControl$Transaction");
        hookClassLoading();
    }

    private void readSettings(Context context, String packageName) {
        density = context.getResources().getDisplayMetrics().density;
        try (Cursor cursor = context.getContentResolver().query(
                SettingsProvider.CONTENT_URI, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                stiffness = cursor.getFloat(cursor.getColumnIndexOrThrow(Settings.KEY_STIFFNESS));
                damping = cursor.getFloat(cursor.getColumnIndexOrThrow(Settings.KEY_DAMPING));
                blurDp = cursor.getFloat(cursor.getColumnIndexOrThrow(Settings.KEY_BLUR));
                transitionLogging = cursor.getInt(cursor.getColumnIndexOrThrow(
                        Settings.KEY_TRANSITION_LOGGING)) != 0;
                centerCardTransition = cursor.getInt(cursor.getColumnIndexOrThrow(
                        Settings.KEY_CENTER_CARD_TRANSITION)) != 0;
                hookValueAnimatorDiagnostics();
                return;
            }
        } catch (RuntimeException exception) {
            XposedBridge.log("Unable to read module settings from provider: " + exception);
        }
        readXposedPreferences(packageName);
    }

    private void readXposedPreferences(String packageName) {
        try {
            de.robv.android.xposed.XSharedPreferences prefs =
                    new de.robv.android.xposed.XSharedPreferences(
                            "com.gippled.oneuibetteranimation", Settings.PREFS_NAME);
            prefs.reload();
            stiffness = Settings.stiffness(prefs);
            damping = Settings.damping(prefs);
            blurDp = Settings.blurDp(prefs);
            transitionLogging = Settings.transitionLogging(prefs);
            centerCardTransition = Settings.centerCardTransition(prefs);
            hookValueAnimatorDiagnostics();
        } catch (RuntimeException exception) {
            XposedBridge.log("Unable to read module settings for " + packageName + ": " + exception);
        }
    }

    private void hookClassLoading() {
        XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.getResult() instanceof Class<?> loadedClass)) return;
                String name = loadedClass.getName();
                if (transitionLogging) inspectTransitionClass(loadedClass);
                if (loadedClass.getName().endsWith("AnimOpenProperties")) {
                    hookCardAnimationClass(loadedClass);
                }
                if (name.endsWith("SpringForce")) {
                    hookSpring(loadedClass);
                } else if (name.endsWith("SpringAnimation")) {
                    hookSpringAnimation(loadedClass);
                    if (transitionLogging) hookAnimationTiming(loadedClass);
                }
            }
        });
    }

    private void hookSpringClass(ClassLoader classLoader, String className) {
        Class<?> springClass = XposedHelpers.findClassIfExists(className, classLoader);
        if (springClass != null) hookSpring(springClass);
    }

    private void hookSpring(Class<?> springClass) {
        if (!HOOKED_SPRING_CLASSES.add(springClass)) return;
        XposedBridge.hookAllConstructors(springClass, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                applySpringValues(param.thisObject);
            }
        });
        hookSpringSetter(springClass, "setStiffness", this::safeStiffness);
        hookSpringSetter(springClass, "setDampingRatio", this::safeDamping);
    }

    private void hookSpringAnimation(Class<?> animationClass) {
        if (!HOOKED_ANIMATION_CLASSES.add(animationClass)) return;
        for (Method method : animationClass.getDeclaredMethods()) {
            if (!method.getName().equals("setSpring") || method.getParameterCount() != 1) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args[0] != null) applySpringValues(param.args[0]);
                }
            });
        }
    }

    private void applySpringValues(Object spring) {
        setFloatFieldIfPresent(spring, "mStiffness", safeStiffness());
        setFloatFieldIfPresent(spring, "mDampingRatio", safeDamping());
    }

    private void hookSpringSetter(Class<?> springClass, String methodName, FloatValue value) {
        for (Method method : springClass.getDeclaredMethods()) {
            if (!method.getName().equals(methodName) || method.getParameterCount() != 1
                    || method.getParameterTypes()[0] != float.class) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    param.args[0] = value.get();
                }
            });
        }
    }

    private interface FloatValue {
        float get();
    }

    private float safeStiffness() {
        return clamp(stiffness, Settings.DEFAULT_STIFFNESS, 80f, 500f);
    }

    private float safeDamping() {
        return clamp(damping, Settings.DEFAULT_DAMPING, 0.35f, 1f);
    }

    private float clamp(float value, float fallback, float min, float max) {
        if (!Float.isFinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }

    private void setFloatFieldIfPresent(Object instance, String name, float value) {
        try {
            Field field = XposedHelpers.findField(instance.getClass(), name);
            field.setFloat(instance, value);
        } catch (NoSuchFieldError ignored) {
            String missing = instance.getClass().getName() + "." + name;
            if (MISSING_FIELDS.add(missing)) {
                XposedBridge.log("Float field unavailable; override skipped for "
                        + missing);
            }
        } catch (IllegalAccessException exception) {
            XposedBridge.log("Unable to update " + name + ": " + exception);
        }
    }

    private void hookBlurClass(ClassLoader classLoader, String className) {
        Class<?> blurClass = XposedHelpers.findClassIfExists(className, classLoader);
        if (blurClass != null) hookBlur(blurClass);
    }

    private void hookBlur(Class<?> blurClass) {
        if (!HOOKED_BLUR_CLASSES.add(blurClass)) return;
        for (Method method : blurClass.getDeclaredMethods()) {
            String methodName = method.getName();
            if (methodName.equals("setCornerRadius")) {
                hookCornerRadius(method);
            }
            if (transitionLogging && (methodName.equals("setWindowCrop")
                    || methodName.equals("setCrop")
                    || methodName.equals("setCornerRadius")
                    || methodName.equals("setMatrix")
                    || methodName.equals("setPosition"))) {
                hookSurfaceDiagnostic(method);
            }
            if (!methodName.equals("setBackgroundBlurRadius")) continue;
            boolean hasInteger = false;
            for (Class<?> parameter : method.getParameterTypes()) {
                hasInteger |= parameter == int.class;
            }
            if (!hasInteger) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    for (int i = param.args.length - 1; i >= 0; i--) {
                        if (param.args[i] instanceof Integer) {
                            param.args[i] = Math.round(blurDp * density);
                            break;
                        }
                    }
                }
            });
        }
    }

    private void hookCornerRadius(Method method) {
        if (!HOOKED_RADIUS_METHODS.add(method)) return;
        boolean hasFloat = false;
        for (Class<?> parameter : method.getParameterTypes()) {
            hasFloat |= parameter == float.class;
        }
        if (!hasFloat) return;
        XposedBridge.hookMethod(method, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!centerCardTransition
                        || !"com.sec.android.app.launcher".equals(packageName)
                        || SystemClock.elapsedRealtime() - lastCardAnimationAt > 900) return;
                float maximumRadius = 24f * density;
                for (int i = 0; i < param.args.length; i++) {
                    if (!(param.args[i] instanceof Float radius)) continue;
                    float resolvedRadius = Float.isFinite(radius)
                            ? Math.min(Math.max(0f, radius), maximumRadius)
                            : 0f;
                    if (resolvedRadius != radius) {
                        param.args[i] = resolvedRadius;
                        if (transitionLogging) {
                            logDiagnostic("cornerRadius clamped " + radius + " -> "
                                    + resolvedRadius + "px");
                        }
                    }
                    break;
                }
            }
        });
    }

    private void hookSurfaceDiagnostic(Method method) {
        XposedBridge.hookMethod(method, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!transitionLogging) return;
                StringBuilder message = new StringBuilder("surface ")
                        .append(method.getName()).append('(');
                for (int i = 0; i < param.args.length; i++) {
                    if (i > 0) message.append(", ");
                    Object argument = param.args[i];
                    if (argument instanceof Rect rect) {
                        message.append("targetRect=").append(rect);
                    } else {
                        message.append(String.valueOf(argument));
                    }
                }
                logDiagnostic(message.append(')').toString());
            }
        });
    }

    private void inspectTransitionClass(Class<?> type) {
        String name = type.getName().toLowerCase(java.util.Locale.ROOT);
        if (!(name.startsWith("com.android.launcher3")
                || name.startsWith("com.sec.android.app.launcher"))
                || !(name.contains("transition") || name.contains("quickstep")
                || name.contains("animation") || name.contains("taskview"))) {
            return;
        }
        if (!INSPECTED_TRANSITION_CLASSES.add(type)) return;

        StringBuilder details = new StringBuilder("class ").append(type.getName());
        for (Field field : type.getDeclaredFields()) {
            Class<?> fieldType = field.getType();
            String fieldName = field.getName().toLowerCase(java.util.Locale.ROOT);
            if (Rect.class.isAssignableFrom(fieldType)
                    || fieldName.matches(".*(rect|bound|radius|duration|scale|clip).*")) {
                details.append(" field=").append(field.getName())
                        .append(':').append(fieldType.getSimpleName());
            }
        }
        for (Method method : type.getDeclaredMethods()) {
            String methodName = method.getName().toLowerCase(java.util.Locale.ROOT);
            if (methodName.contains("transition") || methodName.contains("target")
                    || methodName.contains("duration") || methodName.contains("bound")) {
                details.append(" method=").append(method.getName());
            }
        }
        logDiagnostic(details.toString());
    }

    private void hookAnimationTiming(Class<?> animationClass) {
        for (Class<?> current = animationClass;
             current != null && current != Object.class; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                String name = method.getName();
                if (name.equals("start")) {
                    hookAnimationMethod(method, true);
                } else if (name.equals("endAnimationInternal")
                        || name.equals("cancel") || name.equals("end")
                        || name.equals("skipToEnd")) {
                    hookAnimationMethod(method, false);
                }
            }
        }
    }

    private void hookValueAnimatorDiagnostics() {
        if (transitionLogging && "com.sec.android.app.launcher".equals(packageName)) {
            hookAnimationTiming(ValueAnimator.class);
        }
    }

    private void hookCardAnimationClass(Class<?> propertiesClass) {
        if (!HOOKED_CARD_ANIMATION_CLASSES.add(propertiesClass)) return;
        XposedBridge.hookAllConstructors(propertiesClass, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!centerCardTransition
                        || !"com.sec.android.app.launcher".equals(packageName)) return;
                Rect targetBounds = null;
                for (Object argument : param.args) {
                    if (argument instanceof Rect rect && rect.width() > 0 && rect.height() > 0) {
                        targetBounds = rect;
                        break;
                    }
                }
                if (targetBounds == null) {
                    logDiagnostic("center-card transition skipped: target window bounds unavailable "
                            + propertiesClass.getName());
                    return;
                }

                int cardSide = Math.max(1, Math.round(
                        Math.min(targetBounds.width(), targetBounds.height()) * 0.16f));
                lastCardAnimationAt = SystemClock.elapsedRealtime();
                int centerX = targetBounds.centerX();
                int centerY = targetBounds.centerY();
                setIntFieldIfPresent(param.thisObject, "cropCenterXStart", centerX);
                setIntFieldIfPresent(param.thisObject, "cropCenterYStart", centerY);
                setIntFieldIfPresent(param.thisObject, "cropWidthStart", cardSide);
                setIntFieldIfPresent(param.thisObject, "cropHeightStart", cardSide);
                setFloatFieldIfPresent(param.thisObject, "iconAlphaStart", 0f);

                int half = cardSide / 2;
                Rect resolvedBounds = new Rect(centerX - half, centerY - half,
                        centerX - half + cardSide, centerY - half + cardSide);
                logDiagnostic("center-card targetRect=" + resolvedBounds
                        + " windowBounds=" + targetBounds);
            }
        });
    }

    private void setIntFieldIfPresent(Object instance, String name, int value) {
        try {
            Field field = XposedHelpers.findField(instance.getClass(), name);
            field.setInt(instance, value);
        } catch (NoSuchFieldError ignored) {
            String missing = instance.getClass().getName() + "." + name;
            if (MISSING_FIELDS.add(missing)) {
                logDiagnostic("center-card field unavailable: " + missing);
            }
        } catch (IllegalAccessException exception) {
            XposedBridge.log("Unable to update " + name + ": " + exception);
        }
    }

    private void hookAnimationMethod(Method method, boolean start) {
        if (!HOOKED_ANIMATION_METHODS.add(method)) return;
        XposedBridge.hookMethod(method, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!transitionLogging) return;
                if (start) {
                    ANIMATION_STARTS.put(param.thisObject, SystemClock.elapsedRealtime());
                    if (param.thisObject instanceof ValueAnimator valueAnimator) {
                        logDiagnostic("value animator duration=" + valueAnimator.getDuration()
                                + "ms class=" + param.thisObject.getClass().getName());
                    }
                    return;
                }
                Long startedAt = ANIMATION_STARTS.remove(param.thisObject);
                if (startedAt != null) {
                    logDiagnostic("animation duration="
                            + (SystemClock.elapsedRealtime() - startedAt)
                            + "ms class=" + param.thisObject.getClass().getName());
                }
            }
        });
    }

    private void logDiagnostic(String message) {
        XposedBridge.log("[OneUIAnimHook] " + message);
    }
}
