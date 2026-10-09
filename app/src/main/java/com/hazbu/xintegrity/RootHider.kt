package com.hazbu.xintegrity

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File
import java.io.IOException

object RootHider {
    private const val TAG = "xIntegrity"

    private val ROOT_PACKAGES = setOf(
        "com.topjohnwu.magisk",
        "io.github.huskydg.magisk",
        "me.weishu.kernelsu",
        "com.rifsxd.ksu",
        "org.lsposed.manager",
        "eu.chainfire.supersu",
        "com.koushikdutta.superuser",
        "com.noshufou.android.su",
        "com.chelpus.lackypatch",
        "com.ramdroid.appquarantine",
        "com.devadvance.rootcloak",
        "de.robv.android.xposed.installer",
        "com.hazbu.xnet",
        "com.hazbu.xintegrity",
        "com.yellowes.su",
        "com.thirdparty.superuser",
        "com.noshufou.android.su.elite"
    )

    private val BLACKLISTED_PATHS = arrayOf(
        "/system/app/Superuser.apk",
        "/system/bin/app_process_xposed",
        "/system/lib/libxposed_art.so",
        "/system/framework/XposedBridge.jar",
        "/system/xbin/busybox",
        "/sbin/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/su",
        "/su/bin/su",
        "/system/etc/init.d/99SuperSUDaemon",
        "/dev/com.koushikdutta.superuser.daemon/",
        "/system/xbin/daemonsu",
        "/system/lib/libsupol.so",
        "/system/bin/.ext/.su",
        "/system/etc/.has_su_daemon",
        "/system/etc/.installed_su_daemon",
        "/dev/block/vold/179:1",
        "/dev/block/vold/179:64",
        "/data/adb/",
        "/data/adb/magisk",
        "/data/adb/ksu",
        "/data/adb/modules",
        // Emulator specific
        "/dev/socket/qemud",
        "/dev/qemu_pipe",
        "/system/lib/libc_malloc_debug_qemu.so",
        "/sys/qemu_trace",
        "/system/bin/qemu-props",
        "/dev/socket/genyd",
        "/dev/socket/baseband_genyd",
        // VirtualBox specific (LDPlayer)
        "/dev/vboxguest",
        "/dev/vboxuser",
        "/dev/vboxsf",
        "/sys/module/vboxguest",
        "/proc/irq/20/vboxguest",
        "/system/lib/libhoudini.so",
        "/system/lib64/libhoudini.so",
        "/system/bin/houdini",
        "/system/bin/houdini64",
        // Proc files that leak emulator info
        "/proc/cpuinfo",
        "/proc/version",
        "/proc/tty/drivers"
    )

    private val BLACKLISTED_FILENAMES = setOf(
        "su", "busybox", "magisk", "daemonsu", "Superuser.apk"
    )

    fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam? = null) {
        spoofBuildTags()
        hookFileChecks()
        hookRuntimeExec()
        hookProcessBuilder()
        hookPackageManager(lpparam)
        hookRootBeer(lpparam)
        hookFlutterMethodChannel(lpparam)
        hookLocationMock()
    }

    private fun spoofBuildTags() {
        try {
            XposedHelpers.setStaticObjectField(Build::class.java, "TAGS", "release-keys")
            XposedHelpers.setStaticObjectField(Build::class.java, "TYPE", "user")
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to spoof Build.TAGS: ${t.message}")
        }
    }

    private fun hookFileChecks() {
        // Hook File.exists()
        XposedHelpers.findAndHookMethod(
            File::class.java,
            "exists",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = param.thisObject as File
                    val path = file.absolutePath
                    if (BLACKLISTED_FILENAMES.contains(file.name) ||
                        BLACKLISTED_PATHS.any { path.contains(it) }
                    ) {
                        param.result = false
                    }
                }
            }
        )

        // Hook File.canExecute()
        XposedHelpers.findAndHookMethod(
            File::class.java,
            "canExecute",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = param.thisObject as File
                    if (BLACKLISTED_FILENAMES.contains(file.name) || file.absolutePath.endsWith("/su")) {
                        param.result = false
                    }
                }
            }
        )

        // Hook File.list() to hide su/busybox from directory scans
        XposedHelpers.findAndHookMethod(
            File::class.java,
            "list",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val list = param.result as? Array<*> ?: return
                    val filtered = list.filterIsInstance<String>().filter { name ->
                        !BLACKLISTED_FILENAMES.contains(name)
                    }.toTypedArray()
                    param.result = filtered
                }
            }
        )

        // Hook File.listFiles()
        XposedHelpers.findAndHookMethod(
            File::class.java,
            "listFiles",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val list = param.result as? Array<*> ?: return
                    val filtered = list.filterIsInstance<File>().filter { f ->
                        !BLACKLISTED_FILENAMES.contains(f.name)
                    }.toTypedArray()
                    param.result = filtered
                }
            }
        )
    }

    private fun hookRuntimeExec() {
        val execHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val cmd = when (val firstArg = param.args[0]) {
                    is String -> firstArg
                    is Array<*> -> firstArg.joinToString(" ")
                    else -> ""
                }

                if (cmd.contains("su") || cmd.contains("/su")) {
                    param.throwable = IOException("Command not found")
                    return
                }

                if (cmd.contains("which")) {
                    param.throwable = IOException("Command not found")
                    return
                }

                if (cmd == "uname -m" || cmd == "uname -a") {
                    param.result = object : Process() {
                        override fun getOutputStream() = java.io.ByteArrayOutputStream()
                        override fun getInputStream() = java.io.ByteArrayInputStream("aarch64\n".toByteArray())
                        override fun getErrorStream() = java.io.ByteArrayInputStream(ByteArray(0))
                        override fun waitFor() = 0
                        override fun exitValue() = 0
                        override fun destroy() {}
                    }
                    return
                }

                if (cmd.contains("getprop ro.build.tags")) {
                    param.result = object : Process() {
                        override fun getOutputStream() = java.io.ByteArrayOutputStream()
                        override fun getInputStream() = java.io.ByteArrayInputStream("release-keys\n".toByteArray())
                        override fun getErrorStream() = java.io.ByteArrayInputStream(ByteArray(0))
                        override fun waitFor() = 0
                        override fun exitValue() = 0
                        override fun destroy() {}
                    }
                    return
                }

                if (cmd.contains("getprop ro.debuggable")) {
                    param.result = object : Process() {
                        override fun getOutputStream() = java.io.ByteArrayOutputStream()
                        override fun getInputStream() = java.io.ByteArrayInputStream("0\n".toByteArray())
                        override fun getErrorStream() = java.io.ByteArrayInputStream(ByteArray(0))
                        override fun waitFor() = 0
                        override fun exitValue() = 0
                        override fun destroy() {}
                    }
                    return
                }
            }
        }

        XposedHelpers.findAndHookMethod(Runtime::class.java, "exec", String::class.java, execHook)
        XposedHelpers.findAndHookMethod(Runtime::class.java, "exec", Array<String>::class.java, Array<String>::class.java, File::class.java, execHook)
    }

    private fun hookProcessBuilder() {
        try {
            XposedHelpers.findAndHookMethod(
                ProcessBuilder::class.java,
                "start",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val pb = param.thisObject as ProcessBuilder
                        val cmdList = pb.command() ?: return
                        val fullCmd = cmdList.joinToString(" ")
                        if (fullCmd.contains("su") || fullCmd.contains("/su") || fullCmd.contains("which")) {
                            param.throwable = IOException("Cannot run program: No such file or directory")
                        }
                    }
                }
            )
        } catch (_: Throwable) {}
    }

    private fun hookPackageManager(lpparam: XC_LoadPackage.LoadPackageParam?) {
        try {
            val pmClass = XposedHelpers.findClass("android.app.ApplicationPackageManager", lpparam?.classLoader)

            // Hook getPackageInfo
            XposedHelpers.findAndHookMethod(
                pmClass,
                "getPackageInfo",
                String::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val pkg = param.args[0] as? String ?: return
                        if (ROOT_PACKAGES.contains(pkg)) {
                            param.throwable = PackageManager.NameNotFoundException(pkg)
                        }
                    }
                }
            )

            // Hook getApplicationInfo
            XposedHelpers.findAndHookMethod(
                pmClass,
                "getApplicationInfo",
                String::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val pkg = param.args[0] as? String ?: return
                        if (ROOT_PACKAGES.contains(pkg)) {
                            param.throwable = PackageManager.NameNotFoundException(pkg)
                        }
                    }
                }
            )

            // Hook getInstalledPackages
            XposedHelpers.findAndHookMethod(
                pmClass,
                "getInstalledPackages",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val list = param.result as? List<*> ?: return
                        val filtered = list.filterIsInstance<PackageInfo>().filter { pi ->
                            !ROOT_PACKAGES.contains(pi.packageName)
                        }
                        param.result = filtered
                    }
                }
            )

            // Hook getInstalledApplications
            XposedHelpers.findAndHookMethod(
                pmClass,
                "getInstalledApplications",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val list = param.result as? List<*> ?: return
                        val filtered = list.filterIsInstance<ApplicationInfo>().filter { ai ->
                            !ROOT_PACKAGES.contains(ai.packageName)
                        }
                        param.result = filtered
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook PackageManager: ${t.message}")
        }
    }

    private fun hookRootBeer(lpparam: XC_LoadPackage.LoadPackageParam?) {
        val cl = lpparam?.classLoader ?: return
        try {
            val rootBeerClass = XposedHelpers.findClass("com.scottyab.rootbeer.RootBeer", cl)
            for (m in rootBeerClass.declaredMethods) {
                if (m.returnType == java.lang.Boolean.TYPE) {
                    XposedBridge.hookMethod(m, XC_MethodReplacement.returnConstant(false))
                }
            }
            XposedBridge.log("$TAG: Successfully neutralized RootBeer Java checks")
        } catch (_: Throwable) {}

        try {
            val rootBeerNativeClass = XposedHelpers.findClass("com.scottyab.rootbeer.RootBeerNative", cl)
            for (m in rootBeerNativeClass.declaredMethods) {
                if (m.returnType == java.lang.Integer.TYPE) {
                    XposedBridge.hookMethod(m, XC_MethodReplacement.returnConstant(0))
                } else if (m.returnType == java.lang.Boolean.TYPE) {
                    XposedBridge.hookMethod(m, XC_MethodReplacement.returnConstant(false))
                }
            }
            XposedBridge.log("$TAG: Successfully neutralized RootBeerNative checks")
        } catch (_: Throwable) {}
    }

    private fun hookFlutterMethodChannel(lpparam: XC_LoadPackage.LoadPackageParam?) {
        val cl = lpparam?.classLoader ?: return
        try {
            val handlerClass = XposedHelpers.findClass("io.flutter.plugin.common.MethodChannel\$MethodCallHandler", cl)
            XposedHelpers.findAndHookMethod(
                "io.flutter.plugin.common.MethodChannel",
                cl,
                "setMethodCallHandler",
                handlerClass,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val originalHandler = param.args[0] ?: return
                        val proxyHandler = java.lang.reflect.Proxy.newProxyInstance(
                            cl,
                            arrayOf(handlerClass)
                        ) { _, method, args ->
                            if (method.name == "onMethodCall" && args != null && args.size >= 2) {
                                val call = args[0]
                                val result = args[1]
                                val methodName = XposedHelpers.getObjectField(call, "method") as? String ?: ""
                                val argsObj = XposedHelpers.getObjectField(call, "arguments")
                                XposedBridge.log("$TAG: [MethodCall] $methodName | args: $argsObj")
                                val lower = methodName.lowercase()

                                // 1. Must return TRUE for real device and safety confirmation:
                                if (lower == "isrealdevice" || lower == "issafedevice" || 
                                    lower == "isappintegrityvalid" || lower == "issecure" ||
                                    lower == "integrity#isvalid" || lower.endsWith("#isvalid") ||
                                    lower.contains("realdevice") || lower.contains("safedevice") ||
                                    lower.contains("isvalid") || lower.contains("integrity")
                                ) {
                                    XposedBridge.log("$TAG: [BYPASS-TRUE] Intercepted Flutter check: $methodName -> true")
                                    XposedHelpers.callMethod(result, "success", true)
                                    return@newProxyInstance null
                                }

                                // 2. Must return FALSE for root, emulator, mock location, debug, and hook detection:
                                if (lower.contains("root") || lower.contains("jailbreak") || lower.contains("emulator") ||
                                    lower.contains("mock") || lower.contains("tamper") || lower.contains("hook") ||
                                    lower.contains("debug") || lower.contains("development") ||
                                    lower == "isdevicerooted" || lower == "root#isdevicerooted" || lower == "rootbeercheck" ||
                                    lower == "emulator#isemulator" || lower == "tamper#istampered" || lower == "runtime#ishooked" ||
                                    lower == "rootdetectiondetails" || lower == "isjailbroken" || lower == "isdevelopmentmodeenable" ||
                                    lower == "usbdebuggingcheck" || lower == "is_mocked" || lower == "gps_is_mocked" ||
                                    lower == "ismocklocation" || lower == "canmocklocation"
                                ) {
                                    XposedBridge.log("$TAG: [BYPASS-FALSE] Intercepted Flutter check: $methodName -> false")
                                    XposedHelpers.callMethod(result, "success", false)
                                    return@newProxyInstance null
                                }
                            }
                            // Proceed to original handler
                            method.invoke(originalHandler, *(args ?: emptyArray()))
                        }
                        param.args[0] = proxyHandler
                    }
                }
            )
            XposedBridge.log("$TAG: Injected interceptor into Flutter MethodChannel.setMethodCallHandler")
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Flutter MethodChannel hook note: ${t.message}")
        }
    }

    private fun hookLocationMock() {
        try {
            XposedHelpers.findAndHookMethod(
                Location::class.java,
                "isFromMockProvider",
                XC_MethodReplacement.returnConstant(false)
            )
        } catch (_: Throwable) {}

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                XposedHelpers.findAndHookMethod(
                    Location::class.java,
                    "isMock",
                    XC_MethodReplacement.returnConstant(false)
                )
            } catch (_: Throwable) {}
        }
    }
}
