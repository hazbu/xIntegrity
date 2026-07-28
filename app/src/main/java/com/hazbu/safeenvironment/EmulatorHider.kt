package com.hazbu.safeenvironment

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

object EmulatorHider {
    private const val TAG = "SafeEnvironment"

    fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        spoofAbis()
        hookSystemProperties()
        hookJavaSystemProperties()
        hookSettingsSecure()
    }

    private fun spoofAbis() {
        // CPU ABI Spoofing - Crucial for Flutter/Unity to hide x86_64
        val armAbis = arrayOf("arm64-v8a", "armeabi-v7a", "armeabi")
        XposedHelpers.setStaticObjectField(Build::class.java, "SUPPORTED_ABIS", armAbis)
        XposedHelpers.setStaticObjectField(Build::class.java, "SUPPORTED_32_BIT_ABIS", arrayOf("armeabi-v7a", "armeabi"))
        XposedHelpers.setStaticObjectField(Build::class.java, "SUPPORTED_64_BIT_ABIS", arrayOf("arm64-v8a"))
        XposedHelpers.setStaticObjectField(Build::class.java, "CPU_ABI", "arm64-v8a")
        XposedHelpers.setStaticObjectField(Build::class.java, "CPU_ABI2", "armeabi-v7a")
    }

    private fun hookSystemProperties() {
        try {
            val systemPropertiesClass = XposedHelpers.findClass("android.os.SystemProperties", null)
            
            val propHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as String
                    when (key) {
                        "ro.kernel.qemu" -> param.result = "0"
                        "ro.secure" -> param.result = "1"
                        "ro.debuggable" -> param.result = "0"
                        // Generic hidden states
                        "ro.boot.flash.locked" -> param.result = "1"
                        "ro.boot.verifiedbootstate" -> param.result = "green"
                        "ro.boot.vbmeta.device_state" -> param.result = "locked"
                    }
                }
            }

            XposedHelpers.findAndHookMethod(systemPropertiesClass, "get", String::class.java, propHook)
            XposedHelpers.findAndHookMethod(systemPropertiesClass, "get", String::class.java, String::class.java, propHook)
        } catch (e: Throwable) {
            XposedBridge.log("$TAG: Failed to hook SystemProperties: ${e.message}")
        }
    }

    private fun hookJavaSystemProperties() {
        try {
            XposedHelpers.findAndHookMethod(
                System::class.java,
                "getProperty",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args[0] as String
                        when (key) {
                            "os.arch" -> param.result = "aarch64"
                            "os.name" -> param.result = "Linux"
                        }
                    }
                }
            )
        } catch (e: Throwable) {
            XposedBridge.log("$TAG: Failed to hook Java System properties: ${e.message}")
        }
    }

    private fun hookSettingsSecure() {
        try {
            XposedHelpers.findAndHookMethod(
                Settings.Secure::class.java,
                "getString",
                ContentResolver::class.java,
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val name = param.args[1] as? String ?: return
                        if (name == Settings.Secure.ANDROID_ID) {
                            param.result = "8badf00d8badf00d"
                        }
                    }
                }
            )
        } catch (_: Throwable) {}
    }
}
