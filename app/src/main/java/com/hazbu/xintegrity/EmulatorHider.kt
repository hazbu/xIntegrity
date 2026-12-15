package com.hazbu.xintegrity

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

object EmulatorHider {
    private const val TAG = "xIntegrity"

    private const val SPOOF_BRAND = "google"
    private const val SPOOF_MANUFACTURER = "Google"
    private const val SPOOF_MODEL = "Pixel 8"
    private const val SPOOF_DEVICE = "shiba"
    private const val SPOOF_PRODUCT = "shiba"
    private const val SPOOF_HARDWARE = "shiba"
    private const val SPOOF_BOARD = "zuma"
    private const val SPOOF_BOOTLOADER = "shiba-1.0"
    private const val SPOOF_BUILD_ID = "UD1A.230803.041"
    private const val SPOOF_INCREMENTAL = "10808477"
    private const val SPOOF_RELEASE = "14"
    private const val SPOOF_SECURITY_PATCH = "2023-10-05"
    private const val SPOOF_FINGERPRINT =
        "google/shiba/shiba:14/UD1A.230803.041/10808477:user/release-keys"
    private const val SPOOF_RADIO_VERSION = "g5300q-230626-230818-B-10679424"
    private const val SPOOF_SERIAL = "38291FDJH004A2"
    private const val SPOOF_ANDROID_ID = "3c8a1f4e9b2d7056"

    private val SPOOFED_STRING_PROPS = mapOf(
        // Product & device identity (including partition-specific props)
        "ro.product.brand" to SPOOF_BRAND,
        "ro.product.system.brand" to SPOOF_BRAND,
        "ro.product.vendor.brand" to SPOOF_BRAND,
        "ro.product.odm.brand" to SPOOF_BRAND,
        "ro.product.manufacturer" to SPOOF_MANUFACTURER,
        "ro.product.system.manufacturer" to SPOOF_MANUFACTURER,
        "ro.product.vendor.manufacturer" to SPOOF_MANUFACTURER,
        "ro.product.odm.manufacturer" to SPOOF_MANUFACTURER,
        "ro.product.model" to SPOOF_MODEL,
        "ro.product.system.model" to SPOOF_MODEL,
        "ro.product.vendor.model" to SPOOF_MODEL,
        "ro.product.odm.model" to SPOOF_MODEL,
        "ro.product.device" to SPOOF_DEVICE,
        "ro.product.system.device" to SPOOF_DEVICE,
        "ro.product.vendor.device" to SPOOF_DEVICE,
        "ro.product.odm.device" to SPOOF_DEVICE,
        "ro.product.name" to SPOOF_PRODUCT,
        "ro.product.system.name" to SPOOF_PRODUCT,
        "ro.product.vendor.name" to SPOOF_PRODUCT,
        "ro.product.odm.name" to SPOOF_PRODUCT,
        // Hardware & board
        "ro.hardware" to SPOOF_HARDWARE,
        "ro.hardware.chipname" to SPOOF_BOARD,
        "ro.boot.hardware" to SPOOF_HARDWARE,
        "ro.board.platform" to SPOOF_BOARD,
        "ro.product.board" to SPOOF_BOARD,
        "ro.bootloader" to SPOOF_BOOTLOADER,
        "ro.serialno" to SPOOF_SERIAL,
        "ro.boot.serialno" to SPOOF_SERIAL,
        // Build & fingerprint
        "ro.build.id" to SPOOF_BUILD_ID,
        "ro.build.display.id" to SPOOF_BUILD_ID,
        "ro.build.tags" to "release-keys",
        "ro.build.type" to "user",
        "ro.build.user" to "android-build",
        "ro.build.host" to "abfarm-release-2004-0095",
        "ro.build.fingerprint" to SPOOF_FINGERPRINT,
        "ro.system.build.fingerprint" to SPOOF_FINGERPRINT,
        "ro.vendor.build.fingerprint" to SPOOF_FINGERPRINT,
        "ro.bootimage.build.fingerprint" to SPOOF_FINGERPRINT,
        "ro.odm.build.fingerprint" to SPOOF_FINGERPRINT,
        "ro.build.version.release" to SPOOF_RELEASE,
        "ro.build.version.release_or_codename" to SPOOF_RELEASE,
        "ro.build.version.security_patch" to SPOOF_SECURITY_PATCH,
        "ro.build.version.incremental" to SPOOF_INCREMENTAL,
        // CPU ABI
        "ro.product.cpu.abi" to "arm64-v8a",
        "ro.product.cpu.abilist" to "arm64-v8a,armeabi-v7a,armeabi",
        "ro.product.cpu.abilist32" to "armeabi-v7a,armeabi",
        "ro.product.cpu.abilist64" to "arm64-v8a",
        "ro.zygote" to "zygote64_32",
        // Emulator & security state
        "ro.kernel.qemu" to "0",
        "ro.boot.qemu" to "0",
        "ro.kernel.android.qemud" to "",
        "init.svc.qemud" to "",
        "init.svc.qemu-props" to "",
        "init.svc.goldfish-logcat" to "",
        "init.svc.goldfish-setup" to "",
        "ro.secure" to "1",
        "ro.debuggable" to "0",
        "ro.boot.flash.locked" to "1",
        "ro.boot.verifiedbootstate" to "green",
        "ro.boot.vbmeta.device_state" to "locked"
    )

    private val SPOOFED_INT_PROPS = mapOf(
        "ro.secure" to 1,
        "ro.debuggable" to 0,
        "ro.kernel.qemu" to 0,
        "ro.boot.qemu" to 0,
        "ro.boot.flash.locked" to 1
    )

    private val SPOOFED_BOOL_PROPS = mapOf(
        "ro.secure" to true,
        "ro.debuggable" to false,
        "ro.kernel.qemu" to false,
        "ro.boot.qemu" to false
    )

    private val isX86Architecture: Boolean by lazy {
        val abis = Build.SUPPORTED_ABIS ?: emptyArray()
        val osArch = System.getProperty("os.arch")?.lowercase() ?: ""
        abis.any { it.contains("x86", ignoreCase = true) } ||
            osArch.contains("x86") ||
            osArch.contains("i686") ||
            osArch.contains("amd64")
    }

    fun handleLoadPackage() {
        if (!isX86Architecture) {
            return
        }

        spoofAbis()
        spoofBuildFields()
        hookBuildMethods()
        hookSystemProperties()
        hookJavaSystemProperties()
        hookSettingsSecure()
    }

    private fun spoofBuildFields() {
        try {
            XposedHelpers.setStaticObjectField(Build::class.java, "BRAND", SPOOF_BRAND)
            XposedHelpers.setStaticObjectField(Build::class.java, "MANUFACTURER", SPOOF_MANUFACTURER)
            XposedHelpers.setStaticObjectField(Build::class.java, "MODEL", SPOOF_MODEL)
            XposedHelpers.setStaticObjectField(Build::class.java, "DEVICE", SPOOF_DEVICE)
            XposedHelpers.setStaticObjectField(Build::class.java, "PRODUCT", SPOOF_PRODUCT)
            XposedHelpers.setStaticObjectField(Build::class.java, "HARDWARE", SPOOF_HARDWARE)
            XposedHelpers.setStaticObjectField(Build::class.java, "BOARD", SPOOF_BOARD)
            XposedHelpers.setStaticObjectField(Build::class.java, "BOOTLOADER", SPOOF_BOOTLOADER)
            XposedHelpers.setStaticObjectField(Build::class.java, "ID", SPOOF_BUILD_ID)
            XposedHelpers.setStaticObjectField(Build::class.java, "DISPLAY", SPOOF_BUILD_ID)
            XposedHelpers.setStaticObjectField(Build::class.java, "FINGERPRINT", SPOOF_FINGERPRINT)
            XposedHelpers.setStaticObjectField(Build::class.java, "TAGS", "release-keys")
            XposedHelpers.setStaticObjectField(Build::class.java, "TYPE", "user")
            XposedHelpers.setStaticObjectField(Build::class.java, "USER", "android-build")
            XposedHelpers.setStaticObjectField(Build::class.java, "HOST", "abfarm-release-2004-0095")
            XposedHelpers.setStaticObjectField(Build::class.java, "SERIAL", SPOOF_SERIAL)

            // Keep Build.VERSION.SDK_INT untouched to avoid NoSuchMethodError on older OS images
            XposedHelpers.setStaticObjectField(Build.VERSION::class.java, "RELEASE", SPOOF_RELEASE)
            XposedHelpers.setStaticObjectField(Build.VERSION::class.java, "INCREMENTAL", SPOOF_INCREMENTAL)
            XposedHelpers.setStaticObjectField(Build.VERSION::class.java, "SECURITY_PATCH", SPOOF_SECURITY_PATCH)
        } catch (_: Throwable) {}
    }

    private fun hookBuildMethods() {
        try {
            XposedHelpers.findAndHookMethod(
                Build::class.java,
                "getRadioVersion",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = SPOOF_RADIO_VERSION
                    }
                }
            )
            XposedHelpers.findAndHookMethod(
                Build::class.java,
                "getSerial",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = SPOOF_SERIAL
                    }
                }
            )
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
                    val key = param.args[0] as? String ?: return
                    SPOOFED_STRING_PROPS[key]?.let { param.result = it }
                }
            }

            XposedHelpers.findAndHookMethod(systemPropertiesClass, "get", String::class.java, propHook)
            XposedHelpers.findAndHookMethod(systemPropertiesClass, "get", String::class.java, String::class.java, propHook)

            XposedHelpers.findAndHookMethod(
                systemPropertiesClass,
                "getInt",
                String::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args[0] as? String ?: return
                        SPOOFED_INT_PROPS[key]?.let { param.result = it }
                    }
                }
            )

            XposedHelpers.findAndHookMethod(
                systemPropertiesClass,
                "getBoolean",
                String::class.java,
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args[0] as? String ?: return
                        SPOOFED_BOOL_PROPS[key]?.let { param.result = it }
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
                        val key = param.args[0] as? String ?: return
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
                            param.result = SPOOF_ANDROID_ID
                        }
                    }
                }
            )
        } catch (_: Throwable) {}
    }
}
