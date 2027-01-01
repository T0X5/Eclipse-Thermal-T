package com.t0x5.thermal.fusion;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed entry point shipped inside the main app APK.
 * Scope: com.milink.service (only the :ui process is hooked).
 */
public final class FusionHook implements IXposedHookZygoteInit, IXposedHookLoadPackage {
    private static final String MILINK_PKG = "com.milink.service";

    @Override
    public void initZygote(StartupParam startupParam) {
        if (startupParam != null) {
            FusionArtwork.setModulePath(startupParam.modulePath);
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null) return;
        if (!MILINK_PKG.equals(lpparam.packageName)) return;
        if (lpparam.processName != null && lpparam.processName.endsWith(":subSystemHealth")) return;
        try {
            XposedBridge.log("[ThermalFusion] Hooking fusion center UI process: "
                    + (lpparam.processName != null ? lpparam.processName : lpparam.packageName));
            FusionCenterHook.install(lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }
}
