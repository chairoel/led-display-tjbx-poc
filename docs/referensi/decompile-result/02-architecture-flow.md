# Arsitektur Sistem & Flow End-to-End

## Arsitektur Keseluruhan

```mermaid
graph TB
    subgraph Hardware["🔌 Hardware"]
        GPS["📡 GPS Receiver<br/>COM2 @ 4800 baud"]
        GSM["📶 Modem GSM/GPRS<br/>COM8 @ 115200 baud"]
        READER["💳 Card Reader<br/>COM1 @ 9600 baud"]
        LED1["🟢 LED Display 1<br/>128×32 px (depan)"]
        LED2["🟢 LED Display 2<br/>96×16 px (dalam)"]
        LED3["🟢 LED Display 3<br/>96×16 px (samping)"]
        LED4["🟢 LED Display 4<br/>96×16 px (samping)"]
        SPEAKER["🔊 Speaker"]
    end

    subgraph Software["💻 Liliput Mini PC (Windows CE)"]
        AUTORUN["AUTORUN.EXE<br/>(BUSTRACK)<br/>Main Application"]
        TJBX["TJBX.exe<br/>LED Display Controller<br/>(BX-5 Adapter)"]
        VSPD["vspd.dll<br/>Virtual Serial Port"]
    end

    subgraph Config["📄 Config Files"]
        BUSTRACKINI["BUSTRACKINI.txt"]
        PISDATA["PISDATA.txt"]
        ROUTELIST["ROUTELIST.txt"]
        TJBXTXT["TJBX.txt"]
    end

    subgraph Assets["🎵 Audio Assets"]
        VOC["VOC/*.wav<br/>355 file audio"]
    end

    subgraph Server["☁️ Server"]
        TRACK["gps-tracking.transjakarta.co.id<br/>Port 13002"]
    end

    BUSTRACKINI --> AUTORUN
    PISDATA --> AUTORUN
    ROUTELIST --> AUTORUN
    TJBXTXT --> TJBX

    GPS -->|NMEA sentences| AUTORUN
    GSM <-->|AT commands| AUTORUN
    READER -->|RFID data| AUTORUN
    AUTORUN -->|"Play WAV"| SPEAKER
    AUTORUN -->|"$BRT,... (GPRS)"| GSM
    GSM -->|TCP/IP| TRACK
    VOC --> AUTORUN

    AUTORUN -->|"Simple text protocol<br/>$000~text%$100~text%<br/>via _spRT (RTPORT=VSP0)<br/><b>@ 2400 baud</b>"| VSPD
    VSPD -->|"Bridge to<br/>RTPort=COM5<br/>@ 2400 baud"| TJBX
    TJBX -->|"ONBON BX-5 Protocol<br/>Binary frames via BTPort<br/><b>@ 57600 baud</b>"| LED1
    TJBX -->|"BX-5 @ 57600"| LED2
    TJBX -->|"BX-5 @ 57600"| LED3
    TJBX -->|"BX-5 @ 57600"| LED4

    style TJBX fill:#ff6b35,stroke:#333,color:#fff
    style AUTORUN fill:#2196F3,stroke:#333,color:#fff
    style VSPD fill:#9C27B0,stroke:#333,color:#fff
```

## Flow End-to-End: Data dikirim ke LED Display

```mermaid
sequenceDiagram
    participant GPS as GPS Receiver
    participant AUTO as AUTORUN.EXE<br/>(BUSTRACK)
    participant VSPD as vspd.dll<br/>(Virtual Serial)
    participant TJBX as TJBX.exe<br/>(LED Controller)
    participant LED as LED Display<br/>(BX-5 Hardware)

    Note over AUTO: Boot → Baca BUSTRACKINI.txt,<br/>PISDATA.txt, ROUTELIST.txt

    rect rgb(230, 245, 255)
        Note over GPS,AUTO: 1. GPS Tracking Loop
        GPS->>AUTO: NMEA ($GPRMC, $GPGGA, $GPGSA)
        AUTO->>AUTO: Parse lat, lon, heading, speed
    end

    rect rgb(255, 245, 230)
        Note over AUTO: 2. Geofence Check (PIS)
        AUTO->>AUTO: Bandingkan posisi GPS<br/>dengan waypoint PISDATA.txt
        AUTO->>AUTO: Hitung distance & angledifference
        AUTO->>AUTO: distance ≤ DIST_TOL (80m)?<br/>angledifference ≤ HEAD_TOL (40°)?
    end

    rect rgb(230, 255, 230)
        Note over AUTO: 3. Generate Running Text
        AUTO->>AUTO: Set pesanrtindoor =<br/>"Menuju {halte}"
        AUTO->>AUTO: Set pesanrtsamping =<br/>staticleft + "Menuju {halte}"
    end

    rect rgb(255, 230, 230)
        Note over AUTO,LED: 4. Kirim ke LED Display
        AUTO->>AUTO: sendrunningtext()<br/>Format: $000~{indoor}%$100~{side}%
        AUTO->>VSPD: Serial Write ke RTPORT (VSP0)
        VSPD->>TJBX: Bridge ke RTPort (COM5)
        TJBX->>TJBX: Parse "$000~text%$100~text%"
        TJBX->>TJBX: Match BTID per screen
        TJBX->>TJBX: Render text → Bitmap
        TJBX->>TJBX: Encode color (RG dual-color)
        TJBX->>TJBX: Build BX-5 frame +<br/>CRC16 + Escape
        TJBX->>LED: WriteProgram via BX-5 Protocol
        LED->>TJBX: ACK Response
    end

    rect rgb(245, 230, 255)
        Note over AUTO: 5. Play Audio (paralel)
        AUTO->>AUTO: PlaySound("VOC/{file}.wav",<br/>SND_FILENAME | SND_ASYNC)
    end
```

## Flow Detail: TJBX.exe WriteProgram

```mermaid
sequenceDiagram
    participant MAIN as TJBX Main Loop
    participant SCREEN as BxScreen
    participant FRAME as FrameBuilder
    participant SERIAL as SerialPort<br/>(BTPort)
    participant HW as LED Controller<br/>Hardware

    MAIN->>MAIN: Read() dari RTPort<br/>Parse "$000~text%$100~text%"

    loop Untuk setiap Screen yang BTID match
        MAIN->>SCREEN: WriteProgram(areas[])

        Note over SCREEN: Step 1: Unlock Program
        SCREEN->>FRAME: Build ProgramLock(UNLOCK)
        FRAME->>SERIAL: Send frame
        SERIAL->>HW: Binary BX-5 frame
        HW-->>SERIAL: Response
        SERIAL-->>SCREEN: Parse response

        Note over SCREEN: Step 2: Render Text ke Bitmap
        SCREEN->>SCREEN: FontMetrics("Tahoma", fontSize)
        SCREEN->>SCREEN: Graphics.DrawString(text)
        SCREEN->>SCREEN: EncodeColorRG(bitmap)<br/>(or EncodeColorR / EncodeColor565)

        Note over SCREEN: Step 3: Start File Transfer
        SCREEN->>FRAME: Build StartFileTransf
        FRAME->>SERIAL: Send frame
        HW-->>SCREEN: ACK

        Note over SCREEN: Step 4: Upload Program File
        SCREEN->>SCREEN: GenerateBxProgramFile()
        loop Untuk setiap block
            SCREEN->>FRAME: Build WriteFileBlock(data)
            FRAME->>SERIAL: Send frame
            HW-->>SCREEN: ACK
        end

        Note over SCREEN: Step 5: End File Transfer
        SCREEN->>FRAME: Build EndFileTransf
        FRAME->>SERIAL: Send frame
        HW-->>SCREEN: ACK

        Note over SCREEN: Step 6: Lock & Save
        SCREEN->>FRAME: Build ProgramLock(SAVE_NO_POWER)
        FRAME->>SERIAL: Send frame
        HW-->>SCREEN: ACK
    end
```

## Koneksi Serial Port — Mapping

```mermaid
graph LR
    subgraph AUTORUN["AUTORUN.EXE"]
        spGPS["_spGPS"]
        spGSM["_spGSM"]
        spReader["_spReader"]
        spRT["_spRT"]
    end

    subgraph Ports["Serial Ports"]
        COM1["COM1"]
        COM2["COM2<br/>4800 baud"]
        COM8["COM8<br/>115200 baud"]
        VSP0["VSP0<br/>2400 baud<br/>(Virtual)"]
        COM5["COM5<br/>2400 baud<br/>(Virtual Bridge)"]
        BTPort["BTPort<br/>57600 baud<br/>(VSP1 / physical)"]
    end

    subgraph TJBX["TJBX.exe"]
        rtRead["Read()<br/>RTPort"]
        btWrite["Send()<br/>BTPort"]
    end

    subgraph HW["Hardware"]
        GPS2["GPS"]
        GSM2["Modem"]
        RFID["Card Reader"]
        LEDs["LED Displays"]
    end

    spGPS --> COM2 --> GPS2
    spGSM --> COM8 --> GSM2
    spReader --> COM1 --> RFID
    spRT --> VSP0
    VSP0 -.->|"vspd.dll bridge"| COM5
    COM5 --> rtRead
    btWrite --> BTPort --> LEDs

    style VSP0 fill:#9C27B0,stroke:#333,color:#fff
    style COM5 fill:#9C27B0,stroke:#333,color:#fff
    style spRT fill:#ff6b35,stroke:#333,color:#fff
    style rtRead fill:#ff6b35,stroke:#333,color:#fff
    style btWrite fill:#ff6b35,stroke:#333,color:#fff
```
