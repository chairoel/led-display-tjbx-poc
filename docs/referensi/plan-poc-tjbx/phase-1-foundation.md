# Phase 1: Foundation — AI Agent Execution Plan

> **Status**: ✅ **COMPLETED** (4 Nov 2026)
> **Commit**: `1bb6f42 feat: initial Phase 1 foundation setup`
>
> **Estimasi**: 1 hari
> **Prasyarat**: Android Studio Panda 4 (2025.3.4+), NDK + CMake ter-install
> **Output**: Project Android buildable, serial port bisa connect/disconnect

---

## ⚠️ Catatan Penyesuaian Versi

Plan awal menggunakan versi terbaru yang belum compatible. Versi yang **digunakan**:

| Component | Plan | Actual | Alasan |
|-----------|------|--------|--------|
| AGP | 9.2.1 | **8.11.1** | AGP 9.2.1 + Kotlin 2.2.10 error "Cannot add extension with name 'kotlin'" |
| Kotlin | 2.2.10 | **2.0.21** | Compatible dengan AGP 8.11.1 |
| Gradle | 9.4.1 | **8.13** | Minimum untuk AGP 8.11.1 |
| Compose BOM | 2026.06.01 | **2024.12.01** | Stable version |
| Lifecycle | 2.10.0 | **2.8.7** | Stable version |

---

## Tujuan Phase Ini

Buat project Android `led-display-poc` dari nol, include serial-port sebagai local
module, buat domain models, dan buat serial layer yang mendukung bidirectional
communication.

---

## Step 1.1 — Buat Project Structure

Buat folder project `led-display-poc/` di dalam workspace root
(`/Users/chairulamri/Documents/Transjakarta/IoT/liliput-tj-bx/led-display-poc/`).

### 1.1.1 — Copy Serial Port Module

```bash
cp -r /Users/chairulamri/Documents/Transjakarta/AndroidLibrary/serial-port/serial-port \
      /Users/chairulamri/Documents/Transjakarta/IoT/liliput-tj-bx/led-display-poc/serial-port

cd /Users/chairulamri/Documents/Transjakarta/IoT/liliput-tj-bx/led-display-poc/serial-port
rm -rf build .cxx .gradle .DS_Store
```

### 1.1.2 — Serial Port Module: Keep As-Is

**JANGAN modifikasi** file apapun di `serial-port/` — baik source code maupun
`build.gradle.kts`. Module ini di-copy persis apa adanya dari repo lokal.

Yang terjadi saat build dengan AGP 9.2.1 + Kotlin 2.2.10:

| Item di `serial-port/build.gradle.kts` | Status |
|---|---|
| `alias(libs.plugins.android.library)` | ✅ Baca dari version catalog root → AGP 9.2.1 |
| `alias(libs.plugins.kotlin.android)` | ✅ Baca dari version catalog root → Kotlin 2.2.10 |
| `id("maven-publish")` | ✅ Gradle core plugin, tidak bermasalah |
| `kotlinOptions { jvmTarget = "17" }` | ⚠️ Deprecated warning (bukan error) |
| `externalNativeBuild { cmake { ... } }` | ✅ Masih supported di AGP 9.x |
| `publishing { singleVariant("release") { ... } }` | ✅ Tidak mengganggu |
| `afterEvaluate { publishing { ... } }` | ✅ Menambah tasks publish yang tidak dipakai |

> **Expected build warning** (bisa diabaikan):
> `'kotlinOptions' is deprecated. Use 'kotlin { compilerOptions { } }' instead.`

### 1.1.3 — Buat `gradle/libs.versions.toml`

```toml
[versions]
# Sesuai AS Panda 4 (2025.3.4 Patch 1)
agp = "9.2.1"
kotlin = "2.2.10"
compose-bom = "2026.06.01"
lifecycle = "2.10.0"
coroutines = "1.11.0"
coreKtx = "1.17.0"
activity-compose = "1.13.0"
navigation-compose = "2.9.8"

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
# ⬇️ Dipakai juga oleh serial-port/build.gradle.kts (as-is)
android-library = { id = "com.android.library", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }

[libraries]
# ⬇️ Dipakai juga oleh serial-port/build.gradle.kts (as-is)
androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "coreKtx" }
compose-bom = { module = "androidx.compose:compose-bom", version.ref = "compose-bom" }
compose-material3 = { module = "androidx.compose.material3:material3" }
compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }
compose-material-icons-extended = { module = "androidx.compose.material:material-icons-extended" }
activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activity-compose" }
lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "navigation-compose" }
coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
```

> **Kenapa Lifecycle 2.10.0?** — Lifecycle 2.11.0 membutuhkan compileSdk 37.
> Kita pakai compileSdk 36 agar konsisten dengan serial-port module (as-is).
>
> **Catatan version catalog**: Entries `android-library`, `kotlin-android`, dan
> `androidx-core-ktx` **wajib ada** — serial-port module mereferensikan via `alias(libs.plugins.*)`
> dan `libs.androidx.core.ktx`.

### 1.1.4 — Buat `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "led-display-poc"
include(":app")
include(":serial-port")
```

### 1.1.5 — Buat `build.gradle.kts` (root)

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose.compiler) apply false
}
```

### 1.1.6 — Buat `gradle.properties`

```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
```

> **Catatan**: `android.nonTransitiveRClass=true` tidak perlu — sudah default di AGP 9.x.

### 1.1.7 — Buat `app/build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.tije.led.poc"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tije.led.poc"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    // Local module
    implementation(project(":serial-port"))

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    // AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)

    // Coroutines
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)
}
```

### 1.1.8 — Buat `app/src/main/AndroidManifest.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <application
        android:name=".App"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="LED Display PoC"
        android:supportsRtl="true"
        android:theme="@style/Theme.LedDisplayPoc">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:theme="@style/Theme.LedDisplayPoc">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>

</manifest>
```

### 1.1.9 — Buat minimal `res/values/themes.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.LedDisplayPoc" parent="android:Theme.Material.Light.NoActionBar" />
</resources>
```

---

## Step 1.2 — Domain Models

Buat semua file di `app/src/main/kotlin/com/tije/led/poc/domain/model/`.

### `DisplayTarget.kt`

```kotlin
package com.tije.led.poc.domain.model

enum class DisplayTarget(val prefix: String, val label: String) {
    INDOOR("\$000", "Indoor"),
    SIDE("\$100", "Side"),
    FRONT_REAR("\$200", "Front/Rear"),
}
```

### `TextColor.kt`

```kotlin
package com.tije.led.poc.domain.model

enum class TextColor(val escape: String, val label: String, val argb: Int) {
    YELLOW("~", "Yellow", 0xFFFFFF00.toInt()),
    RED("{", "Red", 0xFFFF0000.toInt()),
    GREEN("}", "Green", 0xFF00FF00.toInt()),
}
```

### `AdapterType.kt`

```kotlin
package com.tije.led.poc.domain.model

enum class AdapterType(val label: String) {
    SIMPLE_TEXT("Simple Text Protocol (\$000~text%)"),
    BX_5("ONBON BX-5 Protocol (binary)"),
}
```

### `RunningTextPayload.kt`

```kotlin
package com.tije.led.poc.domain.model

data class RunningTextPayload(
    val indoor: SectionPayload = SectionPayload(),
    val side: SectionPayload = SectionPayload(),
    val frontRear: SectionPayload = SectionPayload(),
)

data class SectionPayload(
    val staticText: String = "",
    val staticColor: TextColor = TextColor.YELLOW,
    val dynamicText: String = "",
    val dynamicColor: TextColor = TextColor.YELLOW,
    val enabled: Boolean = true,
)
```

### `Bx5ScreenConfig.kt`

```kotlin
package com.tije.led.poc.domain.model

data class Bx5ScreenConfig(
    val width: Int = 96,
    val height: Int = 16,
    val fontSize: Int = 12,
    val colorType: Int = 2,           // 1=Mono, 2=RG, 3=RGB565
    val controllerAddress: Int = 1,   // 0-255
    val scrollSpeed: Int = 4,         // 1-8
)
```

### `ConnectionConfig.kt`

```kotlin
package com.tije.led.poc.domain.model

data class ConnectionConfig(
    val portName: String = "",
    val baudRate: Int = 9600,
    val adapterType: AdapterType = AdapterType.SIMPLE_TEXT,
    val bx5Config: Bx5ScreenConfig = Bx5ScreenConfig(),
)
```

### `LogEntry.kt`

```kotlin
package com.tije.led.poc.domain.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val direction: LogDirection,
    val rawData: ByteArray? = null,
    val message: String = "",
) {
    enum class LogDirection { TX, RX, STATUS, ERROR }

    fun formatTimestamp(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))

    fun formatHex(): String =
        rawData?.joinToString(" ") { "%02X".format(it) } ?: ""

    companion object {
        fun tx(data: ByteArray) = LogEntry(direction = LogDirection.TX, rawData = data)
        fun rx(data: ByteArray) = LogEntry(direction = LogDirection.RX, rawData = data)
        fun status(msg: String) = LogEntry(direction = LogDirection.STATUS, message = msg)
        fun error(msg: String) = LogEntry(direction = LogDirection.ERROR, message = msg)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LogEntry) return false
        return timestamp == other.timestamp && direction == other.direction &&
            rawData.contentEquals(other.rawData) && message == other.message
    }

    override fun hashCode(): Int {
        var result = timestamp.hashCode()
        result = 31 * result + direction.hashCode()
        result = 31 * result + (rawData?.contentHashCode() ?: 0)
        result = 31 * result + message.hashCode()
        return result
    }
}
```

---

## Step 1.3 — Serial Layer

Buat file di `app/src/main/kotlin/com/tije/led/poc/serial/`.

### `BidirectionalSerialController.kt`

```kotlin
package com.tije.led.poc.serial

import com.mascill.serialport.helper.SerialHelper
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class BidirectionalSerialController : SerialHelper() {

    private val _responseFlow = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val responseFlow: SharedFlow<ByteArray> = _responseFlow.asSharedFlow()

    override fun onDataReceived(comRecData: ByteArray) {
        // comRecData format: [nPort byte][actual serial data...]
        // Strip nPort byte — actual payload starts at index 1
        if (comRecData.size > 1) {
            val payload = comRecData.copyOfRange(1, comRecData.size)
            _responseFlow.tryEmit(payload)
        }
    }
}
```

> **PENTING**: `ReadThread` di serial-port library prepend `nPort` byte di index [0].
> Kita strip di sini supaya consumer (`SerialPortManager`) dapat data serial murni.

### `SerialPortManager.kt`

```kotlin
package com.tije.led.poc.serial

import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.domain.model.LogEntry
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume

class SerialPortManager(
    private val serialModuleAccess: SerialModuleAccess,
) {
    val controller = BidirectionalSerialController()

    private val _logFlow = MutableSharedFlow<LogEntry>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val logFlow: SharedFlow<LogEntry> = _logFlow.asSharedFlow()

    fun listPorts(): List<String> {
        return serialModuleAccess.getListPort()
            .filterNotNull()
            .filter { it != "unknown" }
    }

    suspend fun connect(portName: String, baudRate: Int): Result<Unit> {
        return suspendCancellableCoroutine { cont ->
            serialModuleAccess.connect(controller, portName, baudRate) { ok, msg ->
                if (ok) {
                    _logFlow.tryEmit(LogEntry.status("Connected to $portName @ $baudRate"))
                    cont.resume(Result.success(Unit))
                } else {
                    _logFlow.tryEmit(LogEntry.error("Connect failed: $msg"))
                    cont.resume(Result.failure(Exception(msg)))
                }
            }
        }
    }

    fun send(data: ByteArray): Result<Unit> {
        return try {
            _logFlow.tryEmit(LogEntry.tx(data))
            // Gunakan SerialHelper.send(ByteArray) langsung — support binary
            controller.send(data)
            Result.success(Unit)
        } catch (e: Exception) {
            _logFlow.tryEmit(LogEntry.error("Send failed: ${e.message}"))
            Result.failure(e)
        }
    }

    suspend fun sendAndReceive(
        data: ByteArray,
        timeoutMs: Long = 3000,
    ): Result<ByteArray> {
        _logFlow.tryEmit(LogEntry.tx(data))
        controller.send(data)
        return withTimeoutOrNull(timeoutMs) {
            controller.responseFlow.first().also { payload ->
                _logFlow.tryEmit(LogEntry.rx(payload))
            }
        }?.let { Result.success(it) }
            ?: Result.failure(TimeoutException("No response within ${timeoutMs}ms"))
    }

    fun disconnect() {
        if (controller.isOpen) {
            controller.destroySend()
            controller.close()
            _logFlow.tryEmit(LogEntry.status("Disconnected"))
        }
    }

    val isConnected: Boolean get() = controller.isOpen
}
```

---

## Step 1.4 — Minimal App Entry Points

### `App.kt` — `app/src/main/kotlin/com/tije/led/poc/App.kt`

```kotlin
package com.tije.led.poc

import android.app.Application
import com.mascill.serialport.access.SerialModuleAccess
import com.tije.led.poc.serial.SerialPortManager

class App : Application() {
    val serialModuleAccess by lazy { SerialModuleAccess() }
    val serialPortManager by lazy { SerialPortManager(serialModuleAccess) }
}
```

### `MainActivity.kt` — `app/src/main/kotlin/com/tije/led/poc/MainActivity.kt`

```kotlin
package com.tije.led.poc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    Text("LED Display PoC — Phase 1 OK")
                }
            }
        }
    }
}
```

---

## Gradle Wrapper

Pastikan Gradle wrapper sudah ada. Jika belum, jalankan:

```bash
cd led-display-poc
gradle wrapper --gradle-version 9.4.1
```

Atau copy `gradle/wrapper/` dari project Android yang sudah ada.
Pastikan `gradle/wrapper/gradle-wrapper.properties` berisi:

```properties
distributionUrl=https\://services.gradle.org/distributions/gradle-9.4.1-bin.zip
```

---

## Validasi Phase 1 — Checklist

Semua checklist ini HARUS pass sebelum lanjut ke Phase 2:

- [ ] `./gradlew assembleDebug` berhasil tanpa error
- [ ] APK bisa di-install dan menampilkan "LED Display PoC — Phase 1 OK"
- [ ] Native `libserial_port.so` ter-compile (cek di build output)
- [ ] Class `SerialPortManager` bisa di-instantiate tanpa crash
- [ ] `serialPortManager.listPorts()` return list (boleh kosong di emulator)
- [ ] Semua domain model classes bisa di-instantiate

---

## File Structure Akhir Phase 1

```
led-display-poc/
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── kotlin/com/tije/led/poc/
│   │   │   ├── App.kt
│   │   │   ├── MainActivity.kt
│   │   │   ├── domain/model/
│   │   │   │   ├── AdapterType.kt
│   │   │   │   ├── Bx5ScreenConfig.kt
│   │   │   │   ├── ConnectionConfig.kt
│   │   │   │   ├── DisplayTarget.kt
│   │   │   │   ├── LogEntry.kt
│   │   │   │   ├── RunningTextPayload.kt
│   │   │   │   └── TextColor.kt
│   │   │   └── serial/
│   │   │       ├── BidirectionalSerialController.kt
│   │   │       └── SerialPortManager.kt
│   │   └── res/values/themes.xml
│   └── build.gradle.kts
├── serial-port/                    ← copy as-is dari repo lokal (tidak dimodifikasi)
│   ├── src/main/...
│   └── build.gradle.kts            ← as-is (termasuk publish config)
├── gradle/libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

---

## Catatan untuk AI Agent

1. **JANGAN** modifikasi file apapun di `serial-port/` — baik source code maupun `build.gradle.kts`.
   Module ini di-copy **as-is** dari repo lokal.
2. **AGP `9.2.1` dan Kotlin `2.2.10`** — sesuai AS Panda 4 (2025.3.4 Patch 1).
   Serial-port module membaca dari version catalog, jadi otomatis ikut.
3. **Expected warning**: `'kotlinOptions' is deprecated` dari serial-port module — ini
   **bukan error**, build tetap sukses. Abaikan warning ini.
4. Jika build gagal karena NDK tidak ditemukan, instruksikan user install NDK via SDK Manager
5. Phase 1 fokus **foundation only** — JANGAN buat UI lengkap atau protocol implementation
6. Setelah Phase 1 selesai, lanjut ke `phase-2-simple-text.md`
