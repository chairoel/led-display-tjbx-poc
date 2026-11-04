package com.mascill.serialport.helper

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.mascill.serialport.constant.SerialAccess
import com.mascill.serialport.helper.ShellUtils.execCommand

data class HardwareSerialInfo(
    val value: String,
    val source: String
)

object DeviceSerialHelper {

    private const val UNKNOWN = "unknown"

    fun getHardwareSerial(context: Context): HardwareSerialInfo {
        readFromProperty(SerialAccess.SERIAL_PROP_RO_SERIALNO)?.let {
            return HardwareSerialInfo(it, "ro.serialno")
        }
        readFromProperty(SerialAccess.SERIAL_PROP_RO_BOOT_SERIALNO)?.let {
            return HardwareSerialInfo(it, "ro.boot.serialno")
        }
        readFromSysfs(SerialAccess.SERIAL_SYSFS_ANDROID_USB)?.let {
            return HardwareSerialInfo(it, "android_usb")
        }
        val fromBuild = readFromBuild()
        if (isValid(fromBuild)) {
            return HardwareSerialInfo(fromBuild, "Build.getSerial")
        }
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        )
        if (isValid(androidId)) {
            return HardwareSerialInfo(androidId, "ANDROID_ID")
        }
        return HardwareSerialInfo(UNKNOWN, "none")
    }

    private fun readFromProperty(command: String): String? {
        val result = execCommand(command, false)
        return result.successMsg?.trim()?.takeIf { isValid(it) }
    }

    private fun readFromSysfs(path: String): String? {
        val result = execCommand("cat $path", false)
        return result.successMsg?.trim()?.takeIf { isValid(it) }
    }

    @SuppressLint("HardwareIds")
    private fun readFromBuild(): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Build.getSerial()
            } else {
                @Suppress("DEPRECATION")
                Build.SERIAL
            }
        } catch (_: SecurityException) {
            UNKNOWN
        }
    }

    private fun isValid(value: String?): Boolean {
        val serial = value?.trim().orEmpty()
        return serial.isNotEmpty() &&
            !serial.equals(UNKNOWN, ignoreCase = true) &&
            !serial.equals("null", ignoreCase = true)
    }
}
