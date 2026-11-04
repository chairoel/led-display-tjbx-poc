package com.tije.led.poc

import android.app.Application
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.serial.SerialPortManager

/**
 * Application class untuk manual DI.
 * Menyediakan singleton instance SerialModuleAccess dan SerialPortManager.
 */
class App : Application() {
    val serialModuleAccess by lazy { SerialModuleAccess() }
    val serialPortManager by lazy { SerialPortManager(serialModuleAccess) }
}
