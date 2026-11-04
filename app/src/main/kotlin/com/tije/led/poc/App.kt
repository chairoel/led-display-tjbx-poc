package com.tije.led.poc

import android.app.Application
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.adapter.Bx5Adapter
import com.tije.led.poc.domain.adapter.LEDAdapter
import com.tije.led.poc.domain.adapter.SimpleTextAdapter
import com.tije.led.poc.domain.model.AdapterType
import com.tije.led.poc.serial.SerialPortManager

/**
 * Application class untuk manual DI.
 * Menyediakan singleton instance SerialModuleAccess, SerialPortManager, dan LEDAdapter.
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
