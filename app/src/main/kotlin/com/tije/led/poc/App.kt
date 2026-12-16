package com.tije.led.poc

import android.app.Application
import com.mascill.bx.adapter.Bx5Adapter
import com.mascill.bx.adapter.LEDAdapter
import com.mascill.bx.serial.SerialPortManager
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.adapter.SimpleTextAdapter
import com.tije.led.poc.domain.model.AdapterType

/**
 * Application class untuk manual DI.
 * Menyediakan SerialModuleAccess, satu SerialPortManager (dari modul bx-communication),
 * dan LEDAdapter. Simple Text dan BX-5 memakai manager yang sama.
 */
class App : Application() {
    val serialModuleAccess by lazy { SerialModuleAccess() }
    val serialPortManager by lazy { SerialPortManager(serialModuleAccess) }

    /**
     * Create LED adapter based on adapter type.
     *
     * @param type AdapterType to create
     * @return Appropriate LEDAdapter implementation
     */
    fun createAdapter(type: AdapterType): LEDAdapter {
        return when (type) {
            AdapterType.SIMPLE_TEXT -> SimpleTextAdapter(serialPortManager)
            AdapterType.BX_5 -> Bx5Adapter(serialPortManager)
        }
    }
}
