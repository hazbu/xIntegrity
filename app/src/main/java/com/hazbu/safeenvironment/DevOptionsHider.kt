package com.hazbu.safeenvironment

import android.provider.Settings
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

object DevOptionsHider {
    fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val settingsHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val name = param.args[1] as? String ?: return
                if (name == Settings.Global.DEVELOPMENT_SETTINGS_ENABLED || 
                    name == Settings.Global.ADB_ENABLED) {
                    param.result = 0
                }
            }
        }

        XposedHelpers.findAndHookMethod(Settings.Global::class.java, "getInt", "android.content.ContentResolver", String::class.java, Int::class.java, settingsHook)
        XposedHelpers.findAndHookMethod(Settings.Secure::class.java, "getInt", "android.content.ContentResolver", String::class.java, Int::class.java, settingsHook)
    }
}
