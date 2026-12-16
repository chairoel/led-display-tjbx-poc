package com.tije.led.poc

import android.app.Application
import com.mascill.bx.adapter.Bx5Adapter
import com.mascill.bx.serial.SerialPortManager as BxSerialPortManager
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.adapter.Bx5AdapterBridge
import com.tije.led.poc.domain.adapter.LEDAdapter
import com.tije.led.poc.domain.adapter.SimpleTextAdapter
import com.tije.led.poc.domain.model.AdapterType
import com.tije.led.poc.serial.SerialPortManager

/**
 * Application class untuk manual DI.
 * Menyediakan SerialModuleAccess, dua SerialPortManager, dan LEDAdapter.
 * Simple Text memakai manager app. BX-5 memakai manager modul bx-communication.
 */
class App : Application() {
    val serialModuleAccess by lazy { SerialModuleAccess() }
    val serialPortManager by lazy { SerialPortManager(serialModuleAccess) }
    val bxSerialPortManager by lazy { BxSerialPortManager(serialModuleAccess) }

    /**
     * Create LED adapter based on adapter type.
     *
     * @param type AdapterType to create
     * @return Appropriate LEDAdapter implementation
     */
    fun createAdapter(type: AdapterType): LEDAdapter {
        return when (type) {
            AdapterType.SIMPLE_TEXT -> SimpleTextAdapter(serialPortManager)
            AdapterType.BX_5 -> Bx5AdapterBridge(Bx5Adapter(bxSerialPortManager))
        }
    }
}
