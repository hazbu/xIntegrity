package com.hazbu.safeenvironment

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

object LicenseHider {
    private const val TAG = "SafeEnvironment"
    private const val PAIRIP_APP_CLASS = "com.pairip.application.Application"

    fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == "com.android.vending" || lpparam.packageName == "com.google.android.gms") {
            return
        }

        XposedBridge.log("$TAG: Processing ${lpparam.packageName}")

        fixApplicationInstantiation(lpparam)
        bypassPairip(lpparam)
        bypassStandardLVL(lpparam)
        fakeGmsAvailability(lpparam)
        spoofInstaller(lpparam)
    }

    private fun bypassPairip(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.pairip.licensecheck.LicenseClient",
                lpparam.classLoader,
                "connectToLicensingService",
                XC_MethodReplacement.returnConstant(null)
            )
        } catch (_: Throwable) {}

        try {
            XposedHelpers.findAndHookMethod(
                "com.pairip.licensecheck.LicenseActivity",
                lpparam.classLoader,
                "showErrorDialog",
                XC_MethodReplacement.returnConstant(null)
            )
        } catch (_: Throwable) {}
    }

    private fun bypassStandardLVL(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.vending.licensing.LicenseChecker",
                lpparam.classLoader,
                "checkAccess",
                "com.android.vending.licensing.LicenseCheckerCallback",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val callback = param.args[0] ?: return
                        XposedBridge.log("$TAG: Forcing valid LVL license for ${lpparam.packageName}")
                        XposedHelpers.callMethod(callback, "allow", 0x0100) // LICENSED
                        param.result = null
                    }
                }
            )
        } catch (_: Throwable) {}
    }

    private fun fakeGmsAvailability(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.google.android.gms.common.GoogleApiAvailability",
                lpparam.classLoader,
                "isGooglePlayServicesAvailable",
                "android.content.Context",
                XC_MethodReplacement.returnConstant(0) // SUCCESS
            )
        } catch (_: Throwable) {}
    }

    private fun spoofInstaller(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            val pmHook = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args[0] == lpparam.packageName) {
                        param.result = "com.android.vending"
                    }
                }
            }
            XposedHelpers.findAndHookMethod("android.app.ApplicationPackageManager", lpparam.classLoader, "getInstallerPackageName", String::class.java, pmHook)

            XposedHelpers.findAndHookMethod(
                "android.app.ApplicationPackageManager",
                lpparam.classLoader,
                "getInstallSourceInfo",
                String::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val info = param.result ?: return
                        if (param.args[0] == lpparam.packageName) {
                            XposedHelpers.setObjectField(info, "mInstallingPackageName", "com.android.vending")
                            XposedHelpers.setObjectField(info, "mInitiatingPackageName", "com.android.vending")
                        }
                    }
                }
            )
        } catch (_: Throwable) {}
    }

    private fun fixApplicationInstantiation(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            // Layer 1: ActivityThread (System Hook)
            XposedHelpers.findAndHookMethod(
                "android.app.ActivityThread",
                null,
                "handleBindApplication",
                "android.app.ActivityThread\$AppBindData",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val data = param.args[0]
                        val appInfo = XposedHelpers.getObjectField(data, "appInfo") as? android.content.pm.ApplicationInfo
                        if (appInfo?.className == PAIRIP_APP_CLASS) {
                            XposedBridge.log("$TAG: [ActivityThread] Spoofing className to android.app.Application")
                            appInfo.className = "android.app.Application"
                        }
                    }
                }
            )

            // Layer 2: LoadedApk (System Hook)
            XposedHelpers.findAndHookMethod(
                "android.app.LoadedApk",
                null,
                "makeApplication",
                java.lang.Boolean.TYPE,
                android.app.Instrumentation::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val appInfo = XposedHelpers.getObjectField(param.thisObject, "mApplicationInfo") as? android.content.pm.ApplicationInfo
                        if (appInfo?.className == PAIRIP_APP_CLASS) {
                            XposedBridge.log("$TAG: [LoadedApk] Spoofing className to android.app.Application")
                            appInfo.className = "android.app.Application"
                        }
                    }
                }
            )

            // Layer 3: AppComponentFactory (Framework Hook)
            XposedHelpers.findAndHookMethod(
                android.app.AppComponentFactory::class.java,
                "instantiateApplication",
                ClassLoader::class.java,
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.args[1] == PAIRIP_APP_CLASS) {
                            XposedBridge.log("$TAG: [AppComponentFactory] Redirecting to android.app.Application")
                            param.result = android.app.Application()
                        }
                    }
                }
            )

            // Layer 4: Instrumentation (Final Safety Net with Context)
            XposedHelpers.findAndHookMethod(
                android.app.Instrumentation::class.java,
                "newApplication",
                ClassLoader::class.java,
                String::class.java,
                android.content.Context::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val className = param.args[1] as? String ?: return
                        if (className == PAIRIP_APP_CLASS) {
                            val cl = param.args[0] as ClassLoader
                            val context = param.args[2] as android.content.Context
                            try {
                                cl.loadClass(className)
                            } catch (_: ClassNotFoundException) {
                                XposedBridge.log("$TAG: [Instrumentation] Class not found, attaching standard Application")
                                val app = android.app.Application()
                                XposedHelpers.callMethod(app, "attach", context)
                                param.result = app
                            }
                        }
                    }
                }
            )
        } catch (e: Throwable) {
            XposedBridge.log("$TAG: Redirection setup failed: ${e.message}")
        }
    }
}
