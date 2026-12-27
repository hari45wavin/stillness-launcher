package com.personal.minimalistlauncher.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Optional Device Admin used solely for double-tap-to-lock via DevicePolicyManager.lockNow(),
 * avoiding AccessibilityService so UPI and banking apps remain unaffected.
 */
class StillnessDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) = Unit
    override fun onDisabled(context: Context, intent: Intent) = Unit
}
