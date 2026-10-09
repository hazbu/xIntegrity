package com.hazbu.xintegrity

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

object EmulatorHider {
    private const val TAG = "xIntegrity"

    fun handleLoadPackage() {
        spoofAbis()
        spoofBuildFields()
        hookSystemProperties()
        hookJavaSystemProperties()
        hookSettingsSecure()
    }

    private fun spoofBuildFields() {
        try {
            XposedHelpers.setStaticObjectField(Build::class.java, "BRAND", "google")
            XposedHelpers.setStaticObjectField(Build::class.java, "MANUFACTURER", "Google")
            XposedHelpers.setStaticObjectField(Build::class.java, "MODEL", "Pixel 8")
            XposedHelpers.setStaticObjectField(Build::class.java, "DEVICE", "shiba")
            XposedHelpers.setStaticObjectField(Build::class.java, "PRODUCT", "shiba")
            XposedHelpers.setStaticObjectField(Build::class.java, "HARDWARE", "shiba")
            XposedHelpers.setStaticObjectField(Build::class.java, "BOARD", "shiba")
            XposedHelpers.setStaticObjectField(Build::class.java, "BOOTLOADER", "shiba-1.0")
            XposedHelpers.setStaticObjectField(Build::class.java, "FINGERPRINT", "google/shiba/shiba:14/UD1A.230803.041/10808477:user/release-keys")
            XposedHelpers.setStaticObjectField(Build::class.java, "TAGS", "release-keys")
            XposedHelpers.setStaticObjectField(Build::class.java, "TYPE", "user")
        } catch (_: Throwable) {}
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
                        "ro.build.tags" -> param.result = "release-keys"
                        "ro.build.type" -> param.result = "user"
                        // Generic hidden states
                        "ro.boot.flash.locked" -> param.result = "1"
                        "ro.boot.verifiedbootstate" -> param.result = "green"
                        "ro.boot.vbmeta.device_state" -> param.result = "locked"
                    }
                }
            }

            XposedHelpers.findAndHookMethod(systemPropertiesClass, "get", String::class.java, propHook)
            XposedHelpers.findAndHookMethod(systemPropertiesClass, "get", String::class.java, String::class.java, propHook)

            // Hook getInt
            XposedHelpers.findAndHookMethod(
                systemPropertiesClass,
                "getInt",
                String::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args[0] as String
                        when (key) {
                            "ro.secure" -> param.result = 1
                            "ro.debuggable" -> param.result = 0
                            "ro.kernel.qemu" -> param.result = 0
                        }
                    }
                }
            )

            // Hook getBoolean
            XposedHelpers.findAndHookMethod(
                systemPropertiesClass,
                "getBoolean",
                String::class.java,
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args[0] as String
                        when (key) {
                            "ro.secure" -> param.result = true
                            "ro.debuggable" -> param.result = false
                            "ro.kernel.qemu" -> param.result = false
                        }
                    }
                }
            )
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
