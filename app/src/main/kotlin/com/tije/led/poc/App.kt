package com.tije.led.poc

import android.app.Application
import com.mascill.bx.Bx5Adapter
import com.mascill.bx.CaptionFont
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.adapter.Bx5AdapterBridge
import com.tije.led.poc.domain.adapter.LEDAdapter
import com.tije.led.poc.domain.adapter.SimpleTextAdapter
import com.tije.led.poc.domain.model.AdapterType
import com.tije.led.poc.domain.model.TjbxScreens
import com.tije.led.poc.serial.SerialPortManager

/**
 * Application class for manual dependency injection.
 * Provides SerialModuleAccess, one SerialPortManager, and an LEDAdapter.
 * SerialPortManager is also the BxTransport for the bx-communication module.
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CaptionFont.install(this)
    }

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
            AdapterType.BX_5 -> Bx5AdapterBridge(Bx5Adapter(serialPortManager, TjbxScreens))
        }
    }
}
