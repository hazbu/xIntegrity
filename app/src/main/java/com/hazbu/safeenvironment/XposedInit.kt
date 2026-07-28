package com.hazbu.safeenvironment

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

class XposedInit : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == "com.hazbu.safeenvironment") return

        XposedBridge.log("SafeEnvironment: Initializing hooks for ${lpparam.packageName}")

        RootHider.handleLoadPackage(lpparam)
        DevOptionsHider.handleLoadPackage(lpparam)
        EmulatorHider.handleLoadPackage(lpparam)
        LicenseHider.handleLoadPackage(lpparam)
    }
}
