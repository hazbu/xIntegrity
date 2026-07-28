package com.hazbu.safeenvironment

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File
import java.io.IOException

object RootHider {
    private val BLACKLISTED_PATHS = arrayOf(
        "/system/app/Superuser.apk",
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

    fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // Hook File.exists()
        XposedHelpers.findAndHookMethod(
            File::class.java,
            "exists",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = param.thisObject as File
                    if (BLACKLISTED_PATHS.any { file.absolutePath.contains(it) }) {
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
                    if (file.absolutePath.endsWith("/su")) {
                        param.result = false
                    }
                }
            }
        )

        // Hook Runtime.exec
        val execHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val cmd = when (val firstArg = param.args[0]) {
                    is String -> firstArg
                    is Array<*> -> firstArg.joinToString(" ")
                    else -> ""
                }
                if (cmd.contains("su") || cmd.contains("/su")) {
                    param.throwable = IOException("Command not found")
                }
                
                // Hijack uname to report arm64
                if (cmd == "uname -m" || cmd == "uname -a") {
                    param.result = object : Process() {
                        override fun getOutputStream() = java.io.ByteArrayOutputStream()
                        override fun getInputStream() = java.io.ByteArrayInputStream("aarch64\n".toByteArray())
                        override fun getErrorStream() = java.io.ByteArrayInputStream(ByteArray(0))
                        override fun waitFor() = 0
                        override fun exitValue() = 0
                        override fun destroy() {}
                    }
                }
            }
        }
        
        XposedHelpers.findAndHookMethod(Runtime::class.java, "exec", String::class.java, execHook)
        XposedHelpers.findAndHookMethod(Runtime::class.java, "exec", Array<String>::class.java, Array<String>::class.java, File::class.java, execHook)
    }
}
