package com.personal.minimalistlauncher.service

import android.content.Context
import android.provider.Settings

object GrayscaleController {
    private const val DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
    private const val DALTONIZER = "accessibility_display_daltonizer"
    private const val MONOCHROME_MODE = 0

    fun isSupported(context: Context): Boolean = PermissionUtils.hasWriteSecureSettings(context)

    fun isEnabled(context: Context): Boolean = runCatching {
        Settings.Secure.getInt(context.contentResolver, DALTONIZER_ENABLED, 0) == 1 &&
            Settings.Secure.getInt(context.contentResolver, DALTONIZER, -1) == MONOCHROME_MODE
    }.getOrDefault(false)

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        if (!isSupported(context)) return false
        return runCatching {
            if (enabled) {
                Settings.Secure.putInt(context.contentResolver, DALTONIZER, MONOCHROME_MODE)
                Settings.Secure.putInt(context.contentResolver, DALTONIZER_ENABLED, 1)
            } else {
                Settings.Secure.putInt(context.contentResolver, DALTONIZER_ENABLED, 0)
            }
            true
        }.getOrDefault(false)
    }
}
