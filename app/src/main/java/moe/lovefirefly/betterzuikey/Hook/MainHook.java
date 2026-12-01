/* Migrated: Legacy Xposed API → libxposed API 102 (LSPosed 2.0.0+) */

package moe.lovefirefly.betterzuikey.Hook;

import android.os.IBinder;
import android.view.KeyEvent;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

import moe.lovefirefly.betterzuikey.Config.Config;
import moe.lovefirefly.betterzuikey.Config.ConfigResolver;
import moe.lovefirefly.betterzuikey.Region.FeatureHook;
import moe.lovefirefly.betterzuikey.Utils.LogHelper;
import moe.lovefirefly.betterzuikey.Utils.ZuiDetector;
import moe.lovefirefly.betterzuikey.ime.IMEProfileManager;
import moe.lovefirefly.betterzuikey.ime.IMEProfile;
import moe.lovefirefly.betterzuikey.ime.IMEDispatcher;
import static moe.lovefirefly.betterzuikey.Utils.LogHelper.VerboseLevel;

public class MainHook extends XposedModule {

    private static final String CLASS_KSC =
            "com.zui.server.input.keyboard.key.policy.KeyboardShortcutController";
    private static final String CLASS_KEY_GESTURE_EVENT =
            "android.hardware.input.KeyGestureEvent";
    public static volatile boolean globalEnabled = false;
    private static volatile ClassLoader sSystemServerClassLoader;

    private ClassLoader mClassLoader;
    private PlatformHookProfile platformProfile;
    private HookContext ctx;
    private Config cfg;
    private ConfigIPCManager mConfigIPC;
    private volatile boolean mSelfHookDone;
    private volatile boolean mBootMarked;
    private volatile boolean mSystemServerInstalled;
    private android.os.Handler mBootMarkHandler;
    private Runnable mBootMarkRunnable;
    private android.os.Handler mRuntimeHandler;
    private Runnable mRuntimeRunnable;

    /** Required public no-arg constructor for libxposed. */
    public MainHook() {
        super();
    }

    // ----------------------------------------------------------------
    //  Lifecycle: system_server hooks
    // ----------------------------------------------------------------

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        ClassLoader classLoader = param.getClassLoader();
        if (classLoader == null) {
            setError("System server class loader unavailable");
            return;
        }
        sSystemServerClassLoader = classLoader;
        installSystemServer(classLoader, false);
    }

    /**
     * API 102 calls this on the old module generation before its hooks are frozen.
     * All callbacks owned by this generation must be stopped before returning.
     */
    @Override
    public boolean onHotReloading(XposedModuleInterface.HotReloadingParam param) {
        if (mClassLoader != null) sSystemServerClassLoader = mClassLoader;
        if (sSystemServerClassLoader == null) sSystemServerClassLoader = IMEDispatcher.systemClassLoader;
        Object kscInstance = ctx != null ? ctx.kscInstance : null;
        Object policyInstance = ctx != null ? ctx.policyInstance : null;
        Object kgcInstance = ctx != null ? ctx.kgcInstance : null;
        Object pwmInstance = ctx != null ? ctx.pwmInstance : null;
        LogHelper.log(VerboseLevel.DEBUG,
                "[WIN-HOT] onHotReloading ctx=", ctx != null ? "present" : "null",
                " loader=", mClassLoader != null ? mClassLoader.toString() : "null",
                " installed=", String.valueOf(mSystemServerInstalled),
                " ksc=", kscInstance != null ? "ok" : "null",
                " policy=", policyInstance != null ? "ok" : "null");
        param.setSavedInstanceState(new Object[]{
                sSystemServerClassLoader, kscInstance, policyInstance, kgcInstance, pwmInstance
        });
        stopRuntimeTasks();
        LogHelper.log(VerboseLevel.DEBUG,
                "API 102 hot reload: old generation stopped",
                " [WIN-HOT] afterStop installed=", String.valueOf(mSystemServerInstalled));
        return true;
    }

    /**
     * API 102 does not replay onSystemServerStarting. Recover the target class loader
     * from an old hook handle, remove the old generation's hooks, then install a
     * completely fresh runtime.
     */
    @Override
    public void onHotReloaded(XposedModuleInterface.HotReloadedParam param) {
        LogHelper.log(VerboseLevel.DEBUG,
                "[WIN-HOT] onHotReloaded isSystemServer=", String.valueOf(param.isSystemServer()));
        if (!param.isSystemServer()) return;
        try {
            java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> oldHandles =
                    param.getOldHookHandles();
            LogHelper.log(VerboseLevel.DEBUG,
                    "[WIN-HOT] oldHookHandles=", String.valueOf(
                            oldHandles != null ? oldHandles.size() : -1));
            ClassLoader classLoader = findTargetClassLoader(oldHandles);
            Object savedInstanceState = param.getSavedInstanceState();
            ClassLoader savedLoader = null;
            Object kscInstance = null;
            Object policyInstance = null;
            Object kgcInstance = null;
            Object pwmInstance = null;
            if (savedInstanceState instanceof Object[] && ((Object[]) savedInstanceState).length >= 3) {
                Object[] saved = (Object[]) savedInstanceState;
                savedLoader = saved[0] instanceof ClassLoader ? (ClassLoader) saved[0] : null;
                kscInstance = saved[1];
                policyInstance = saved[2];
                if (saved.length >= 5) {
                    kgcInstance = saved[3];
                    pwmInstance = saved[4];
                }
            }
            if (classLoader == null && savedLoader != null) {
                classLoader = savedLoader;
                LogHelper.log(VerboseLevel.DEBUG,
                        "[WIN-HOT] recovered loader from saved instance state");
            }
            if (classLoader == null) classLoader = sSystemServerClassLoader;
            if (classLoader == null) classLoader = IMEDispatcher.systemClassLoader;
            if (classLoader == null) {
                classLoader = resolveFallbackClassLoader();
            }
            if (classLoader == null) {
                setError("Unable to recover system server class loader after hot reload");
                return;
            }
            unhookOldGeneration(oldHandles);
            installSystemServer(classLoader, true, kscInstance, policyInstance,
                    kgcInstance, pwmInstance);
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "Hot reload installation failed:", t.getMessage());
            setError("Injection error: " + t.toString() + "\n\n" + KeyInjector.stackTraceToString(t));
        }
    }

    private void installSystemServer(ClassLoader classLoader, boolean hotReload) {
        installSystemServer(classLoader, hotReload, null, null, null, null);
    }

    private void installSystemServer(ClassLoader classLoader, boolean hotReload,
                                     Object kscInstance, Object policyInstance,
                                     Object kgcInstance, Object pwmInstance) {
        LogHelper.log(VerboseLevel.DEBUG,
                "[WIN-HOT] installSystemServer hotReload=", String.valueOf(hotReload),
                " alreadyInstalled=", String.valueOf(mSystemServerInstalled));
        if (mSystemServerInstalled) return;
        try {
            platformProfile = PlatformHookProfile.forSdk(android.os.Build.VERSION.SDK_INT);
            LogHelper.log(VerboseLevel.INFO, "Hook profile: ", platformProfile.name,
                    " SDK=", String.valueOf(platformProfile.sdk),
                    " rawZUI=", String.valueOf(ZuiDetector.INSTANCE.getRawZuiVersion()),
                    " ro.config.lgsi.fp.incremental=",
                    readPlatformProperty("ro.config.lgsi.fp.incremental"),
                    hotReload ? " (API 102 hot reload)" : "");
            if (!ZuiDetector.INSTANCE.isZuxOS()) {
                LogHelper.log(VerboseLevel.WARNING,
                        "Non-ZUXOS device: ZUI property absent; hooks skipped");
                setError("Non-ZUXOS device, module disabled");
                return;
            }
            if (!platformProfile.supportsVersionDependentHooks()) {
                LogHelper.log(VerboseLevel.WARNING,
                        "Unsupported profile ", platformProfile.name,
                        ": skipping all hooks (missing/unverified architecture); no future SDK fallback");
                setError("Unsupported Android SDK " + platformProfile.sdk + "; hooks skipped");
                return;
            }

            prepareRuntime(classLoader);
            if (ctx != null) {
                if (kscInstance != null || policyInstance != null) {
                    ctx.kscInstance = kscInstance;
                    ctx.policyInstance = policyInstance;
                    LogHelper.log(VerboseLevel.DEBUG,
                            "[WIN-HOT] restored runtime instances ksc=",
                            kscInstance != null ? "ok" : "null",
                            " policy=", policyInstance != null ? "ok" : "null");
                    if (policyInstance != null) {
                        installAssistantRunnableHook(policyInstance);
                    }
                }
                if (kgcInstance != null) ctx.kgcInstance = kgcInstance;
                if (pwmInstance != null) ctx.pwmInstance = pwmInstance;
            }
            installHooks();
            startRuntimeTasks();
            mSystemServerInstalled = true;
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "Hook installation failed:", t.getMessage());
            setError("Injection error: " + t.toString() + "\n\n" + KeyInjector.stackTraceToString(t));
        }
    }

    private void prepareRuntime(ClassLoader classLoader) {
        cfg = Config.load();
        mClassLoader = classLoader;
        globalEnabled = cfg.zuxKeyboardFuncEnabled;

        LogHelper.log(VerboseLevel.INFO, "Module loaded! Ciallo～(∠・ω< )⌒★");
        LogHelper.log(VerboseLevel.INFO, "Config loaded from:", Config.CONFIG_PATH,
                " zux=", String.valueOf(cfg.zuxKeyboardFuncEnabled));

        if (!cfg.isSystemDetected()) {
            LogHelper.log(VerboseLevel.INFO, "First run: detecting system capabilities...");
            cfg.detectFromSystem(mClassLoader);
        } else {
            LogHelper.log(VerboseLevel.INFO, "Refreshing system switch states...");
            cfg.readSystemSwitchesPublic();
        }

        mConfigIPC = new ConfigIPCManager();
        Config ipcConfig = mConfigIPC.init();
        if (ipcConfig != null) {
            ipcConfig.injected = cfg.injected;
            ipcConfig.injectError = cfg.injectError;
            ipcConfig.readSystemSwitchesPublic();
            cfg = ipcConfig;
            LogHelper.currentLevel = cfg.verboseLevel;
            LogHelper.log(VerboseLevel.INFO,
                    "Config replaced with ContentProvider version, templates=",
                    String.valueOf(cfg.templates != null ? cfg.templates.size() : 0));
        }

        try {
            IMEProfileManager.clear();
            String profilesJson = mConfigIPC.pullProfiles();
            LogHelper.log(VerboseLevel.INFO, "IMEProfileManager: IPC pull len=",
                    String.valueOf(profilesJson.length()));
            IMEProfileManager.loadFromJsonArray(profilesJson);
            LogHelper.log(VerboseLevel.INFO, "IMEProfileManager initialized with ",
                    String.valueOf(IMEProfileManager.getProfileCount()), " profile(s)");
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "IMEProfileManager init failed:", t.getMessage());
        }

        IMEDispatcher.initClassLoader(mClassLoader);
        ConfigResolver resolver = new ConfigResolver(cfg);
        FnKeyManager fnKeyManager = new FnKeyManager(cfg, mConfigIPC);
        ForegroundTracker foregroundTracker = new ForegroundTracker(resolver);
        ctx = new HookContext(cfg, resolver, fnKeyManager, foregroundTracker, mConfigIPC);
    }

    private void installHooks() {
        LogHelper.log(VerboseLevel.INFO, "Installing FeatureHook...");
        FeatureHook.install(this, mClassLoader, cfg);
        LogHelper.log(VerboseLevel.INFO, "Installing foreground tracker...");
        ctx.foregroundTracker.install(this, mClassLoader);

        LogHelper.log(VerboseLevel.INFO, "Installing constructor hook...");
        if (platformProfile.usesLegacyInputChain()) {
            hookLegacyPolicyConstructor();
            hookLegacyInputChain();
        } else {
            hookConstructor();
        }
        if (platformProfile.supportsLegacyAssistantRunnable()
                && !platformProfile.usesLegacyInputChain()) {
            hookLaunchAssistantRunnable();
        } else {
            LogHelper.log(VerboseLevel.INFO,
                    "Profile uses policy-specific assistant handling");
        }

        if (!platformProfile.usesLegacyInputChain()) {
            LogHelper.log(VerboseLevel.INFO, "Installing L0 hook...");
            hookL0_BeforeQueueing();
            LogHelper.log(VerboseLevel.INFO, "Installing L1 hook...");
            hookL1_BeforeDispatching();
            LogHelper.log(VerboseLevel.INFO, "Installing L4 hook...");
            hookL4_HandleKeyGestureEvent();
            LogHelper.log(VerboseLevel.INFO, "Installing L3 hook (PhoneWindowManager)...");
            hookL3_PhoneWindowManager();
            LogHelper.log(VerboseLevel.INFO, "Installing KeyGestureController hook...");
            hookKeyGestureController();
        }
        LogHelper.log(VerboseLevel.INFO, "Installing PhoneWindowManager system-keys hook...");
        hookPhoneWindowManagerSystemKeys();
        LogHelper.log(VerboseLevel.INFO, "Installing L2 debug hook...");
        hookL2_DebugInterceptBeforeDispatching();
        if (MetaTrace.isTraceOnly()) {
            LogHelper.log(VerboseLevel.INFO,
                    "MetaTrace TRACE_ONLY=true — Meta routing observe-only, no consume/inject/menu");
        }
    }

    private void startRuntimeTasks() {
        cfg.injected = true;
        cfg.injectError = "";
        LogHelper.log(VerboseLevel.INFO,
                "Hook installation pass finished; see profile capability warnings for skipped hooks");
        if (!mBootMarked) {
            mBootMarked = true;
            markBootDelayed(mConfigIPC);
        }
        startEscCheckWatcher();
    }

    private ClassLoader findTargetClassLoader(
            java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles) {
        if (handles == null) return null;
        for (io.github.libxposed.api.XposedInterface.HookHandle handle : handles) {
            try {
                java.lang.reflect.Executable executable = handle.getExecutable();
                ClassLoader loader = executable.getDeclaringClass().getClassLoader();
                if (loader != null && canLoadTargetClass(loader)) return loader;
            } catch (Throwable t) {
                LogHelper.log(VerboseLevel.DEBUG,
                        "Hot reload: unable to recover class loader from old hook:", t.getMessage());
            }
        }
        return null;
    }

    private ClassLoader resolveFallbackClassLoader() {
        ClassLoader[] candidates = {
                Thread.currentThread().getContextClassLoader(),
                ClassLoader.getSystemClassLoader(),
                MainHook.class.getClassLoader()
        };
        for (ClassLoader candidate : candidates) {
            if (candidate != null && canLoadTargetClass(candidate)) return candidate;
        }
        return null;
    }

    private boolean canLoadTargetClass(ClassLoader loader) {
        try {
            Class.forName(CLASS_KSC, false, loader);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void unhookOldGeneration(
            java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles) {
        if (handles == null) return;
        for (io.github.libxposed.api.XposedInterface.HookHandle handle : handles) {
            try {
                handle.unhook();
            } catch (Throwable t) {
                LogHelper.log(VerboseLevel.WARNING,
                        "Hot reload: failed to unhook old handle:", t.getMessage());
            }
        }
        LogHelper.log(VerboseLevel.INFO, "API 102 hot reload: old hooks removed count=",
                String.valueOf(handles.size()));
    }

    // ----------------------------------------------------------------
    //  Lifecycle: app process hooks
    //  isFirstPackage() prevents duplicate installation across packages.
    //
    //  NOTE: Self-check is now handled by ModuleServiceBridge +
    //  XposedProvider (libxposed-service official API), not by hooking
    //  ModuleStatus here.  onPackageReady is NOT called for the module's
    //  own UI package in libxposed / LSPosed.
    // ----------------------------------------------------------------

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        String packageName = param.getPackageName();
        ClassLoader appCl = param.getClassLoader();
        LogHelper.log(VerboseLevel.INFO, "onPackageReady: package=", packageName,
                " firstPackage=", String.valueOf(param.isFirstPackage()));

        if (mSelfHookDone) return;
        if (!param.isFirstPackage()) return;

        mSelfHookDone = true;

        // Boot mark: only the module's own app process is a scope error.
        // Module loading in other apps alongside system_server is legitimate.
        if (!mBootMarked && "moe.lovefirefly.betterzuikey".equals(packageName)) {
            mBootMarked = true;
            if (mConfigIPC == null) {
                mConfigIPC = new ConfigIPCManager();
                mConfigIPC.init();
            }
            markBootDelayed(mConfigIPC);
        }
        LogHelper.log(VerboseLevel.INFO, "onPackageReady: first package = ",
                param.getPackageName());
    }

    private void setError(String msg) {
        try {
            if (cfg == null) cfg = Config.load();
            cfg.injected = false;
            cfg.injectError = msg;
        } catch (Exception e) {
            LogHelper.log(VerboseLevel.DEBUG, "setError failed:", e.getMessage());
        }
    }

    /**
     * Retry writing a boot-time marker every 5 s for up to 1 min.
     * - system_server (UID 1000) → writes boot_time   → UI shows green
     * - any other process (wrong scope) → writes boot_time_app → UI shows yellow
     * Early-boot ContentProvider calls may fail; retries guarantee delivery.
     */
    private void markBootDelayed(ConfigIPCManager configIPC) {
        stopBootMarkRetry();
        final boolean isSystem = android.os.Process.myUid() == android.os.Process.SYSTEM_UID;
        final String label = isSystem ? "system" : "app(uid=" + android.os.Process.myUid() + ")";
        LogHelper.log(VerboseLevel.INFO, "Boot mark: process=", label);

        final int delay = 5_000;
        final int maxTries = 12;
        android.os.Handler handler = new android.os.Handler(
                android.os.Looper.getMainLooper());
        Runnable retry = new Runnable() {
            int tries = 0;
            @Override
            public void run() {
                tries++;
                if (isSystem) {
                    configIPC.sendBootMark();
                } else {
                    configIPC.sendBootMarkApp();
                }
                if (tries < maxTries) {
                    handler.postDelayed(this, delay);
                } else {
                    LogHelper.log(VerboseLevel.INFO, "Boot mark retry finished (",
                            label, ", ", String.valueOf(maxTries), " attempts)");
                    // All attempts failed — reset flag so future triggers can retry
                    if (mBootMarkRunnable == this) {
                        mBootMarkHandler = null;
                        mBootMarkRunnable = null;
                        mBootMarked = false;
                    }
                }
            }
        };
        mBootMarkHandler = handler;
        mBootMarkRunnable = retry;
        handler.postDelayed(retry, delay);
    }

    private void stopBootMarkRetry() {
        if (mBootMarkHandler != null && mBootMarkRunnable != null) {
            mBootMarkHandler.removeCallbacks(mBootMarkRunnable);
        }
        mBootMarkHandler = null;
        mBootMarkRunnable = null;
    }

    // ----------------------------------------------------------------
    //  ESC→BACK async detection watcher
    //  App writes SP flag → system_server reads ABX file (system UID),
    //  byte-searches for ESC(111)→BACK(4) strings (ABX stores strings in plain UTF-8),
    //  sends result back via ContentProvider → App picks up from SharedPreferences.
    // ----------------------------------------------------------------

    private static final String ESC_CHECK_SP_KEY = "esc_check_requested";
    /** Secure keys allowed through the async write queue (whitelist). */
    private static final java.util.Set<String> ALLOWED_SECURE_KEYS =
        java.util.Collections.unmodifiableSet(new java.util.HashSet<>(java.util.Arrays.asList(
            "accessibility_bounce_keys",
            "accessibility_mouse_keys_enabled",
            "accessibility_sticky_keys",
            "accessibility_slow_keys"
        )));

    private void startEscCheckWatcher() {
        stopEscCheckWatcher();
        final android.os.Handler handler = new android.os.Handler(
                android.os.Looper.getMainLooper());
        Runnable poll = new Runnable() {
            @Override
            public void run() {
                processEscCheckRequest();
                processSysWriteRequest();
                processLsposedOpenRequest();
                processGrantSecureRequest();
                processGrantTermuxRequest();
                if (mRuntimeRunnable == this) {
                    handler.postDelayed(this, 1000); // 1s polling (Binder IPC overhead <1ms)
                }
            }
        };
        mRuntimeHandler = handler;
        mRuntimeRunnable = poll;
        handler.postDelayed(poll, 5000);
    }

    private void stopEscCheckWatcher() {
        if (mRuntimeHandler != null && mRuntimeRunnable != null) {
            mRuntimeHandler.removeCallbacks(mRuntimeRunnable);
        }
        mRuntimeHandler = null;
        mRuntimeRunnable = null;
    }

    private void stopRuntimeTasks() {
        stopBootMarkRetry();
        stopEscCheckWatcher();
        if (mClassLoader != null) sSystemServerClassLoader = mClassLoader;
        if (sSystemServerClassLoader == null) sSystemServerClassLoader = IMEDispatcher.systemClassLoader;
        if (ctx != null) {
            ctx.cancelPendingTasks();
            if (ctx.fnKeyManager != null) {
                ctx.fnKeyManager.cancelWinLongPressTimer();
                ctx.fnKeyManager.stopWinLongPressRepeat();
            }
        }
        FeatureHook.resetForHotReload();
        IMEDispatcher.clearClassLoader(mClassLoader);
        mClassLoader = null;
        platformProfile = null;
        mConfigIPC = null;
        ctx = null;
        cfg = null;
        mAssistantRunnableHooked = false;
        globalEnabled = false;
        mSystemServerInstalled = false;
        LogHelper.log(VerboseLevel.INFO, "Runtime tasks stopped for module generation retirement");
    }

    /** Process pending ESC check request if any. */
    private void processEscCheckRequest() {
        if (mConfigIPC == null || mConfigIPC.getResolver() == null) return;
        try {
            android.os.Bundle result = mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "getEscRequest", null, null);
            if (result == null || !result.getBoolean("requested", false)) return;
        } catch (Exception e) {
            return;
        }

        LogHelper.log(VerboseLevel.INFO, "ESC check: request detected, scanning ABX...");
        boolean detected = detectEscToBackSystem();
        mConfigIPC.sendEscCheckResult(detected);
        LogHelper.log(VerboseLevel.INFO,
                "ESC check: result sent → ", detected ? "DETECTED" : "not found");
    }

    /** Atomically drain and process pending Settings.System write queue.
     *  Single ContentProvider call reads + clears to avoid race with app writes. */
    private void processSysWriteRequest() {
        if (mConfigIPC == null || mConfigIPC.getResolver() == null) return;
        try {
            android.os.Bundle req = mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "drainSysWriteQueue", null, null);
            if (req == null) return;
            String json = req.getString("queue", "[]");
            if ("[]".equals(json)) return;

            LogHelper.log(VerboseLevel.INFO, "SysWrite: processing queue: ", json);
            java.lang.reflect.Type listType = new com.google.gson.reflect.TypeToken<
                    java.util.List<moe.lovefirefly.betterzuikey.SysWriteQueueEntry>>() {}.getType();
            java.util.List<moe.lovefirefly.betterzuikey.SysWriteQueueEntry> entries =
                    new com.google.gson.Gson().fromJson(json, listType);
            if (entries == null) return;
            for (moe.lovefirefly.betterzuikey.SysWriteQueueEntry entry : entries) {
                String key = entry.k;
                int val = entry.v;
                String sysKey = Config.SWITCH_KEY_MAP.get(key);
                if (sysKey != null) {
                    android.provider.Settings.System.putInt(mConfigIPC.getResolver(), sysKey, val);
                } else if (ALLOWED_SECURE_KEYS.contains(key)) {
                    android.provider.Settings.Secure.putInt(mConfigIPC.getResolver(), key, val);
                } else {
                    // Unknown key → potential attack, alert the app
                    LogHelper.log(VerboseLevel.WARNING, "SysWrite: REJECTED unknown key: ", key);
                    android.os.Bundle alert = new android.os.Bundle();
                    alert.putBoolean("alert", true);
                    mConfigIPC.getResolver().call(
                        moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                        "setSysWriteAlert", null, alert);
                }
            }
        } catch (Exception e) {
            LogHelper.log(VerboseLevel.DEBUG, "processSysWriteRequest failed:", e.getMessage());
        }
    }

    /** Process pending WRITE_SECURE_SETTINGS grant request via system_server's own pm. */
    private void processGrantSecureRequest() {
        if (mConfigIPC == null || mConfigIPC.getResolver() == null) return;
        try {
            android.os.Bundle req = mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "getGrantSecureRequest", null, null);
            if (req == null || !req.getBoolean("requested", false)) return;

            // Clear flag BEFORE granting (grant is idempotent, flag isn't)
            mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "clearGrantSecureRequest", null, null);

            LogHelper.log(VerboseLevel.INFO, "GrantSecure: granting via PackageManager...");
            Object pm = Class.forName("android.app.ActivityThread")
                    .getMethod("getPackageManager").invoke(null);
            pm.getClass().getMethod("grantRuntimePermission",
                    String.class, String.class, int.class)
                    .invoke(pm, "moe.lovefirefly.betterzuikey",
                            "android.permission.WRITE_SECURE_SETTINGS",
                            0 /* userId 0 = owner */);
            LogHelper.log(VerboseLevel.INFO, "GrantSecure: granted via Binder");
        } catch (Exception e) {
            LogHelper.log(VerboseLevel.INFO, "GrantSecure: failed:", e.getMessage());
        }
    }

    /** Process pending com.termux.permission.RUN_COMMAND grant via system_server pm. */
    private void processGrantTermuxRequest() {
        if (mConfigIPC == null || mConfigIPC.getResolver() == null) return;
        try {
            android.os.Bundle req = mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "getGrantTermuxRequest", null, null);
            if (req == null || !req.getBoolean("requested", false)) return;

            mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "clearGrantTermuxRequest", null, null);

            LogHelper.log(VerboseLevel.INFO, "GrantTermux: granting RUN_COMMAND via PackageManager...");
            Object pm = Class.forName("android.app.ActivityThread")
                    .getMethod("getPackageManager").invoke(null);
            pm.getClass().getMethod("grantRuntimePermission",
                    String.class, String.class, int.class)
                    .invoke(pm, "moe.lovefirefly.betterzuikey",
                            "com.termux.permission.RUN_COMMAND",
                            0 /* userId 0 = owner */);
            LogHelper.log(VerboseLevel.INFO, "GrantTermux: granted via Binder");
        } catch (Exception e) {
            LogHelper.log(VerboseLevel.INFO, "GrantTermux: failed:", e.getMessage());
        }
    }

    /** Process pending LSPosed open request via system_server's own Context.
     *  No shell needed — system_server IS the platform. */
    private void processLsposedOpenRequest() {
        if (mConfigIPC == null || mConfigIPC.getResolver() == null) return;
        try {
            android.os.Bundle req = mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "getLsposedOpenRequest", null, null);
            if (req == null || !req.getBoolean("requested", false)) return;

            // Clear FIRST to avoid re-entry
            android.os.Bundle clear = new android.os.Bundle();
            clear.putBoolean("requested", false);
            mConfigIPC.getResolver().call(
                moe.lovefirefly.betterzuikey.ConfigSyncProvider.RELOAD_URI,
                "setLsposedOpenRequest", null, clear);

            LogHelper.log(VerboseLevel.INFO, "LSPosed: broadcasting via system context...");
            // Get system context (same as ConfigIPCManager.init)
            Object at = Class.forName("android.app.ActivityThread")
                    .getMethod("currentActivityThread").invoke(null);
            android.content.Context ctx = (android.content.Context)
                    at.getClass().getMethod("getSystemContext").invoke(at);

            android.content.Intent intent = new android.content.Intent(
                    "android.telephony.action.SECRET_CODE");
            intent.setData(android.net.Uri.parse("android_secret_code://5776733"));
            intent.addFlags(android.content.Intent.FLAG_RECEIVER_FOREGROUND);
            intent.setPackage("android");

            ctx.sendBroadcast(intent);
            LogHelper.log(VerboseLevel.INFO, "LSPosed: broadcast sent");
        } catch (Exception e) {
            LogHelper.log(VerboseLevel.INFO, "LSPosed: broadcast failed:",
                    e.getMessage());
        }
    }

    /** Detect ESC(111)→BACK(4) remapping. Uses Android Binary XML parser
     *  since system_server has no su in PATH and ABX byte-search is unreliable. */
    private static boolean detectEscToBackSystem() {
        // Android Binary XML native parser (system_server IS the framework)
        try {
            java.io.InputStream is = new java.io.FileInputStream(
                    "/data/system/input-manager-state.xml");
            // android.util.Xml.newBinaryPullParser() is a hidden API — use reflection
            Class<?> xmlClass = Class.forName("android.util.Xml");
            java.lang.reflect.Method newParser = xmlClass.getMethod("newBinaryPullParser");
            org.xmlpull.v1.XmlPullParser parser =
                    (org.xmlpull.v1.XmlPullParser) newParser.invoke(null);
            parser.setInput(is, "UTF-8");

            int eventType = parser.getEventType();
            while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (eventType == org.xmlpull.v1.XmlPullParser.START_TAG
                        && "remap".equals(parser.getName())) {
                    String fromKey = parser.getAttributeValue(null, "from-key");
                    String toKey = parser.getAttributeValue(null, "to-key");
                    if ("111".equals(fromKey) && "4".equals(toKey)) {
                        is.close();
                        return true;
                    }
                }
                eventType = parser.next();
            }
            is.close();
        } catch (Exception e) {
            LogHelper.log(VerboseLevel.INFO,
                    "ESC check: ABX parse failed:", e.getMessage());
        }
        return false;
    }

    // ----------------------------------------------------------------
    //  Hook installers (use HookCompat to bridge old callback API)
    // ----------------------------------------------------------------

    private static String readPlatformProperty(String key) {
        try {
            return (String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class).invoke(null, key, "");
        } catch (Throwable ignored) {
            return "<unavailable>";
        }
    }

    // Resolve before registering: HookCompat's convenience overloads swallow lookup errors.
    // A missing legacy capability must be reported as unsupported, not an installed hook.
    private void hookCheckedMethod(MainHook module, String className, ClassLoader loader,
            String name, HookCompat.HookCallback callback, Class<?>... parameters) throws Throwable {
        hookCheckedMethod(module, HookCompat.findClass(className, loader), name, callback, parameters);
    }

    private void hookCheckedMethod(MainHook module, Class<?> target, String name,
            HookCompat.HookCallback callback, Class<?>... parameters) throws Throwable {
        java.lang.reflect.Method method;
        try {
            method = target.getDeclaredMethod(name, parameters);
        } catch (NoSuchMethodException missing) {
            LogHelper.log(VerboseLevel.WARNING, "Profile ", platformProfile.name,
                    " unsupported capability: ", target.getName(), ".", name,
                    java.util.Arrays.toString(parameters));
            throw missing;
        }
        if (("interceptKeyBeforeDispatching".equals(name)
                && "com.android.server.policy.PhoneWindowManager".equals(target.getName()))) {
            Class<?> expected = platformProfile.hasPolicyFlagsInPwmDispatch() ? long.class : boolean.class;
            if (method.getReturnType() != expected) {
                throw new NoSuchMethodException("PWM debug signature return mismatch: " + method);
            }
        }
        if ((name.equals(platformProfile.keyGestureMetaMethod())
                || "interceptSystemKeysAndShortcuts".equals(name))
                && method.getReturnType() != boolean.class) {
            throw new NoSuchMethodException("Meta consumer must return boolean: " + method);
        }
        method.setAccessible(true);
        HookCompat.hookMethod(module, method, callback);
        LogHelper.log(VerboseLevel.INFO, "Profile capability installed: ", method.toString());
    }

    private void hookConstructor() {
        try {
            Class<?> policyClass = HookCompat.findClass(
                    "com.zui.server.input.keyboard.key.policy.KeyboardZuiKeyInputPolicy",
                    mClassLoader);
            HookCompat.hookConstructor(
                    this, CLASS_KSC, mClassLoader,
                    new Class<?>[]{android.content.Context.class, android.os.Handler.class, policyClass},
                    hparam -> {
                        ctx.kscInstance = hparam.thisObject;
                        ctx.policyInstance = hparam.args[2];
                        installAssistantRunnableHook(hparam.args[2]);
                        LogHelper.log(VerboseLevel.INFO,
                                "KeyboardShortcutController and policy instance captured!");
                    });
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "Failed to hook constructor:", t.getMessage());
        }
    }

    private void hookLegacyPolicyConstructor() {
        try {
            Class<?> policyClass = HookCompat.findClass(
                    "com.zui.server.input.keyboard.key.policy.KeyboardZuiKeyInputPolicy",
                    mClassLoader);
            Class<?> serviceThread = HookCompat.findClass(
                    "com.android.server.ServiceThread", mClassLoader);
            HookCompat.hookConstructor(
                    this, policyClass.getName(), mClassLoader,
                    new Class<?>[]{android.content.Context.class, serviceThread},
                    hparam -> {
                        ctx.policyInstance = hparam.thisObject;
                        installAssistantRunnableHook(hparam.thisObject);
                        LogHelper.log(VerboseLevel.INFO,
                                "Legacy KeyboardZuiKeyInputPolicy instance captured");
                    });
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR,
                    "Failed to hook legacy policy constructor:", t.getMessage());
        }
    }

    private void hookLegacyInputChain() {
        final L0Interceptor l0 = new L0Interceptor(ctx);
        final L1Interceptor l1 = new L1Interceptor(ctx);
        final String policyClassName =
                "com.zui.server.input.keyboard.key.policy.KeyboardZuiKeyInputPolicy";
        try {
            hookCheckedMethod(this, policyClassName, mClassLoader,
                    "interceptKeyBeforeQueueingBefore",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            l0.intercept(param);
                        }
                    }, KeyEvent.class, int.class, boolean.class);
            LogHelper.log(VerboseLevel.INFO,
                    "Legacy QueueingBefore hook installed");
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR,
                    "Legacy QueueingBefore hook failed:", t.getMessage());
        }
        try {
            hookCheckedMethod(this, policyClassName, mClassLoader,
                    "interceptKeyBeforeDispatchingBefore",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            l1.intercept(param);
                        }
                    }, KeyEvent.class, int.class);
            LogHelper.log(VerboseLevel.INFO,
                    "Legacy DispatchingBefore hook installed");
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR,
                    "Legacy DispatchingBefore hook failed:", t.getMessage());
        }
    }

    /** Hook ZUI Meta long-press branch ({@code mLaunchAssistantRunnable}, 2s). */
    private void hookLaunchAssistantRunnable() {
        try {
            Class<?> policyClass = HookCompat.findClass(
                    "com.zui.server.input.keyboard.key.policy.KeyboardZuiKeyInputPolicy",
                    mClassLoader);
            HookCompat.hookOptionalConstructor(
                    this, policyClass.getName(), mClassLoader,
                    new Class<?>[]{android.content.Context.class},
                    hparam -> {
                        Object policy = hparam.thisObject;
                        ctx.policyInstance = policy;
                        installAssistantRunnableHook(policy);
                    });
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.DEBUG,
                    "Optional assistant-runnable constructor fallback unavailable:",
                    t.getMessage());
        }
    }

    private volatile boolean mAssistantRunnableHooked = false;

    private void installAssistantRunnableHook(Object policy) {
        if (!platformProfile.supportsLegacyAssistantRunnable()
                || mAssistantRunnableHooked || policy == null) return;
        try {
            Object runnable = HookCompat.getObjectField(policy, "mLaunchAssistantRunnable");
            if (runnable == null) return;
            final MetaKeyRouter router = new MetaKeyRouter(ctx);
            hookCheckedMethod(
                    this, runnable.getClass(), "run",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            if (router.handleAssistantLongPress()) {
                                param.setResult(null);
                            }
                        }
                    });
            mAssistantRunnableHooked = true;
            LogHelper.log(VerboseLevel.INFO,
                    "mLaunchAssistantRunnable hook installed (ZUI Meta long branch)");
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR,
                    "Failed to hook mLaunchAssistantRunnable:", t.getMessage());
        }
    }

    private void hookL0_BeforeQueueing() {
        try {
            final L0Interceptor interceptor = new L0Interceptor(ctx);
            hookCheckedMethod(
                    this, CLASS_KSC, mClassLoader,
                    "interceptSystemKeysAndShortcutsBeforeQueueing",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            interceptor.intercept(param);
                        }
                    },
                    KeyEvent.class, int.class, boolean.class);
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "Failed to hook L0:", t.getMessage());
        }
    }

    private void hookL1_BeforeDispatching() {
        try {
            final L1Interceptor interceptor = new L1Interceptor(ctx);
            hookCheckedMethod(
                    this, CLASS_KSC, mClassLoader,
                    "interceptSystemKeysAndShortcutsBeforeDispatching",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            interceptor.intercept(param);
                        }
                    },
                    KeyEvent.class, int.class);
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "Failed to hook L1:", t.getMessage());
        }
    }

    private void hookL4_HandleKeyGestureEvent() {
        try {
            Class<?> kgClass = HookCompat.findClass(CLASS_KEY_GESTURE_EVENT, mClassLoader);
            final L4Interceptor interceptor = new L4Interceptor(ctx);
            hookCheckedMethod(
                    this, CLASS_KSC, mClassLoader, "handleKeyGestureEvent",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            interceptor.intercept(param);
                        }
                    },
                    kgClass, IBinder.class);
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "Failed to hook L4:", t.getMessage());
        }
    }

    private void hookL3_PhoneWindowManager() {
        String[] classCandidates = {
            "com.zui.server.policy.ZuiPhoneWindowManager",
            "com.android.server.policy.PhoneWindowManager",
        };

        for (String className : classCandidates) {
            try {
                Class<?> kgClass = HookCompat.findClass(CLASS_KEY_GESTURE_EVENT, mClassLoader);
                if (kgClass == null) {
                    kgClass = Class.forName("android.hardware.input.KeyGestureEvent");
                }

                final L3Interceptor interceptor = new L3Interceptor(ctx);
                hookCheckedMethod(
                        this, className, mClassLoader, "handleKeyGestureEvent",
                        new HookCompat.HookCallback() {
                            @Override
                            protected void beforeHookedMethod(HookCompat.HookParam param) {
                                interceptor.intercept(param);
                            }
                        },
                        kgClass, IBinder.class);
                LogHelper.log(VerboseLevel.INFO, "L3 hook installed: ", className);
                return;
            } catch (Throwable t) {
                LogHelper.log(VerboseLevel.DEBUG, "L3: ", className, " not available (",
                        t.getMessage(), ")");
            }
        }
        LogHelper.log(VerboseLevel.WARNING,
                "L3 hook: PhoneWindowManager not found, AOSP shortcuts cannot be blocked");
    }

    /**
     * 放行 Meta 的关键：AOSP {@code KeyGestureController} 对 keyCode 117/118 硬编码消费
     * （DOWN 记账、UP 合成 type=21 → 开始菜单/程序坞）。不把这个消费点按下去，
     * 模块在 L0/L1 无论怎么 consume + 重新注入都没用 —— 注入的 Meta 同样会被它吃掉，
     * 这就是之前「要么吞了 keydown、要么漏了 keyup」的根因。
     *
     * <p>这里只在 metaSingle == OFF（放行）时把该方法结果强制为 false：
     * 既不当作系统手势、也不合成事件，物理 Meta DOWN/UP 便自然派发给前台应用。
     * Win+字母 等组合的 keyCode 不是 117/118，仍走系统快捷键表正常消费。
     */
    private void hookKeyGestureController() {
        try {
            Class<?> kgc = HookCompat.findClass(
                    "com.android.server.input.KeyGestureController", mClassLoader);
            if (kgc == null) {
                LogHelper.log(VerboseLevel.WARNING,
                        "KeyGestureController not found; Meta passthrough unavailable");
                return;
            }
            hookCheckedMethod(
                    this, kgc, platformProfile.keyGestureMetaMethod(),
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            if (ctx.kgcInstance == null && param.thisObject != null) {
                                ctx.kgcInstance = param.thisObject;
                            }
                            Object raw = param.args.length > 1 ? param.args[1] : null;
                            if (!(raw instanceof KeyEvent)) return;
                            KeyEvent event = (KeyEvent) raw;
                            if (ctx.isPassthroughReplayEvent(event)) {
                                param.setResult(false);
                                return;
                            }
                            int keyCode = event.getKeyCode();
                            if (keyCode != KeyEvent.KEYCODE_META_LEFT
                                    && keyCode != KeyEvent.KEYCODE_META_RIGHT) {
                                return;
                            }
                            ctx.checkConfigChanged();
                            if (ctx.cfg != null && ctx.cfg.zuxKeyboardFuncEnabled
                                    && !MetaTrace.isTraceOnly()) {
                                param.setResult(false);
                                MetaTrace.decision("KGC", "block system Meta",
                                        event.getAction() == KeyEvent.ACTION_DOWN ? "DOWN" : "UP");
                            }
                        }
                    },
                    IBinder.class, KeyEvent.class);
            LogHelper.log(VerboseLevel.INFO,
                    "KeyGestureController Meta hook installed: ",
                    platformProfile.keyGestureMetaMethod());
            if (platformProfile.sdk == 37) {
                hookCheckedMethod(
                        this, kgc, "interceptShortcutsBeforeKeyCapture",
                        new HookCompat.HookCallback() {
                            @Override
                            protected void beforeHookedMethod(HookCompat.HookParam param) {
                                Object raw = param.args.length > 1 ? param.args[1] : null;
                                if (raw instanceof KeyEvent
                                        && ctx.isPassthroughReplayEvent((KeyEvent) raw)) {
                                    param.setResult(false);
                                }
                            }
                        },
                        IBinder.class, KeyEvent.class);
                hookCheckedMethod(
                        this, kgc, "interceptKeyBeforeDispatching",
                        new HookCompat.HookCallback() {
                            @Override
                            protected void afterHookedMethod(HookCompat.HookParam param) {
                                Object raw = param.args.length > 1 ? param.args[1] : null;
                                if (!(raw instanceof KeyEvent)) return;
                                KeyEvent event = (KeyEvent) raw;
                                if (!event.isMetaPressed()) return;
                                ctx.checkConfigChanged();
                                if (ctx.cfg == null || !ctx.cfg.zuxKeyboardFuncEnabled
                                        || MetaTrace.isTraceOnly()) {
                                    return;
                                }
                                int kc = event.getKeyCode();
                                boolean isMetaTap = ctx.isSyntheticMetaTap(event)
                                        && (kc == KeyEvent.KEYCODE_META_LEFT
                                                || kc == KeyEvent.KEYCODE_META_RIGHT);
                                if (ctx.isPassthroughReplayEvent(event) || isMetaTap) {
                                    param.setResult(0L);
                                    MetaTrace.decision("KGC",
                                            "passthrough interceptKeyBeforeDispatching → 0",
                                            "kc=", String.valueOf(kc),
                                            event.getAction() == KeyEvent.ACTION_DOWN ? " D" : " U");
                                }
                            }
                        },
                        IBinder.class, KeyEvent.class, int.class);
                // SDK 37 ZUI: REMOTE_DESKTOP_APP_LIST (ToDesk/UU/Sunlogin) in immersive mode
                // returns true from shouldSkipSystemKeyHandle(), which skips L1 (KSC beforeDispatching)
                // and breaks Win "Map to...", Win+X, Alt+Tab, etc.
                hookCheckedMethod(
                        this,
                        "com.zui.server.input.keyboard.key.policy.KeyboardZuiKeyInputPolicy",
                        mClassLoader, "shouldSkipSystemKeyHandle",
                        new HookCompat.HookCallback() {
                            @Override
                            protected void beforeHookedMethod(HookCompat.HookParam param) {
                                ctx.checkConfigChanged();
                                if (ctx.cfg != null && ctx.cfg.zuxKeyboardFuncEnabled) {
                                    param.setResult(false);
                                }
                            }
                        },
                        KeyEvent.class);
            }
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR,
                    "KeyGestureController hook failed:", t.getMessage());
        }
    }

    /**
     * 放行 Meta 的第二个必拆点：AOSP {@code PhoneWindowManager.interceptSystemKeysAndShortcuts()}。
     *
     * <p>该方法尾部等价于：
     * <pre>
     *   if ((event.getMetaState() &amp; KeyEvent.META_META_ON) != 0) {
     *       return true;   // 消费：不派发给前台应用
     *   }
     *   return false;
     * </pre>
     * 也就是「只要 Win 处于按下状态，这个事件就不给应用」。Meta 自身的 DOWN/UP 的
     * metaState 同样带着 {@code META_META_ON}，所以物理 Meta 会被它整条吞掉 ——
     * 这才是「KeyGestureController 已经放行、应用却仍然收不到」的根因。
     *
     * <p>这里只对 keyCode 117/118 把结果强制为 false。{@code Win+字母} 的 keyCode
     * 不是 Meta 键（且这类组合在 {@code KeyGestureController} 就已被 Type 1/300+ 消费，
     * 根本走不到这里），因此不受影响。
     */
    private void hookPhoneWindowManagerSystemKeys() {
        try {
            hookCheckedMethod(
                    this, "com.android.server.policy.PhoneWindowManager", mClassLoader,
                    "interceptSystemKeysAndShortcuts",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            if (ctx.pwmInstance == null && param.thisObject != null) {
                                ctx.pwmInstance = param.thisObject;
                            }
                            Object raw = param.args.length > 1 ? param.args[1] : null;
                            if (!(raw instanceof KeyEvent)) return;
                            KeyEvent event = (KeyEvent) raw;
                            if (ctx.isPassthroughReplayEvent(event)) {
                                param.setResult(false);
                                return;
                            }
                            int keyCode = event.getKeyCode();
                            if (keyCode != KeyEvent.KEYCODE_META_LEFT
                                    && keyCode != KeyEvent.KEYCODE_META_RIGHT) {
                                return;
                            }
                            ctx.checkConfigChanged();
                            if (ctx.cfg != null && ctx.cfg.zuxKeyboardFuncEnabled
                                    && !MetaTrace.isTraceOnly()) {
                                param.setResult(false);
                                String phase = event.getAction() == KeyEvent.ACTION_DOWN
                                        ? "DOWN" : "UP";
                                MetaTrace.decision("PWM", "block system Meta", phase,
                                        " metaState=0x",
                                        Integer.toHexString(event.getMetaState()));
                            }
                        }
                    },
                    IBinder.class, KeyEvent.class);
            LogHelper.log(VerboseLevel.INFO,
                    "PhoneWindowManager.interceptSystemKeysAndShortcuts hook installed");
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR,
                    "PhoneWindowManager system-keys hook failed:", t.getMessage());
        }
    }

    private void hookL2_DebugInterceptBeforeDispatching() {
        try {
            hookCheckedMethod(
                    this, "com.android.server.policy.PhoneWindowManager", mClassLoader,
                    "interceptKeyBeforeDispatching",
                    new HookCompat.HookCallback() {
                        @Override
                        protected void beforeHookedMethod(HookCompat.HookParam param) {
                            KeyEvent event = (KeyEvent) param.args[1];
                            if (PassthroughTrace.shouldTrace(event)) {
                                PassthroughTrace.in("L2", event, ctx);
                            } else if (event.getKeyCode() == KeyEvent.KEYCODE_META_LEFT
                                    || event.getKeyCode() == KeyEvent.KEYCODE_META_RIGHT) {
                                MetaTrace.event("L2", event, ctx);
                            }
                        }
                    },
                    platformProfile.hasPolicyFlagsInPwmDispatch()
                            ? new Class<?>[]{IBinder.class, KeyEvent.class, int.class}
                            : new Class<?>[]{IBinder.class, KeyEvent.class});
            LogHelper.log(VerboseLevel.INFO,
                    "L2 debug hook installed: PhoneWindowManager.interceptKeyBeforeDispatching");
        } catch (Throwable t) {
            LogHelper.log(VerboseLevel.ERROR, "L2 hook failed:", t.getMessage());
        }
    }
}
