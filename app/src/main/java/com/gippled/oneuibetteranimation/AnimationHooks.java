package com.gippled.oneuibetteranimation;

import android.app.Application;
import android.content.Context;
import android.database.Cursor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.AndroidAppHelper;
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
    private static final Set<Class<?>> HOOKED_ANIMATION_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<String> MISSING_FIELDS = ConcurrentHashMap.newKeySet();

    private volatile float stiffness = Settings.DEFAULT_STIFFNESS;
    private volatile float damping = Settings.DEFAULT_DAMPING;
    private volatile float blurDp = Settings.DEFAULT_BLUR_DP;
    private volatile float density = 1f;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackageParam) {
        String packageName = loadPackageParam.packageName;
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
                if (name.endsWith("SpringForce")) {
                    hookSpring(loadedClass);
                } else if (name.endsWith("SpringAnimation")) {
                    hookSpringAnimation(loadedClass);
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
                setFloatFieldIfPresent(param.thisObject, "mStiffness", stiffness);
                setFloatFieldIfPresent(param.thisObject, "mDampingRatio", damping);
            }
        });
        hookSpringSetter(springClass, "setStiffness", () -> stiffness);
        hookSpringSetter(springClass, "setDampingRatio", () -> damping);
    }

    private void hookSpringAnimation(Class<?> animationClass) {
        if (!HOOKED_ANIMATION_CLASSES.add(animationClass)) return;
        for (Method method : animationClass.getDeclaredMethods()) {
            if (!method.getName().equals("setSpring") || method.getParameterCount() != 1) continue;
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object spring = param.args[0];
                    if (spring != null) {
                        setFloatFieldIfPresent(spring, "mStiffness", stiffness);
                        setFloatFieldIfPresent(spring, "mDampingRatio", damping);
                    }
                }
            });
        }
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

    private void setFloatFieldIfPresent(Object instance, String name, float value) {
        try {
            Field field = XposedHelpers.findField(instance.getClass(), name);
            field.setFloat(instance, value);
        } catch (NoSuchFieldError ignored) {
            String missing = instance.getClass().getName() + "." + name;
            if (MISSING_FIELDS.add(missing)) {
                XposedBridge.log("Spring field unavailable; setter hooks will be used when present: "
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
            if (!method.getName().equals("setBackgroundBlurRadius")) continue;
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
}
