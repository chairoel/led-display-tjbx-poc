# TJBX.exe — LED Display Controller (Class Map)

> Hasil decompile dari .NET metadata. Build: Visual Studio 2008, .NET Framework 2.0
> PDB: `D:\Projects\Visual Studio 2008\TJBX\TJBX\obj\Debug\TJBX.pdb`

## Class Diagram

```mermaid
classDiagram
    class Program {
        -SerialPort _tjSerialPort
        -Dictionary~int,BxScreen~ _screens
        +Main()
        +Read()
    }

    class Configuration {
        -XmlDocument _doc
        +Init()
        +GetBTPort() String
        +GetRTPort() String
        +GetScreens() Dictionary~int,BxScreen~
        +GetScreen(id) BxScreen
    }

    class BxScreen {
        -SerialPort _client
        -int _width
        -int _height
        -int _fontSize
        -int _colorType
        -int _speed
        -String _btID
        -String _text
        -AutoResetEvent _autoEvent
        -Object _expectedResponseLock
        +PortName : String
        +ControllerAddress : String
        +Width : int
        +Height : int
        +FontSize : int
        +ColorType : int
        +Speed : int
        +BTID : String
        +Connect()
        +Disconnect()
        +Send(bytes)
        +CanPing() bool
        +WriteProgram(areas BxTextCaptionArea[])
        +LockProgram()
        +UnlockProgram()
        +TurnOn()
        +TurnOff()
        +ReadProgramList()
        +DeletePrograms(names String[])
        -_client_DataReceived(sender, args)
    }

    class BxTextCaptionArea {
        +text : String
        +displayMode : int
        +speed : int
        +fontColor : Color
    }

    class BxMessage {
        -BxMessageHeader _msgHeader
        -byte[] _body
        +Header : BxMessageHeader
        +Body : byte[]
        +Escape() byte[]
        +Unescape(data) BxMessage
    }

    class BxMessageHeader {
        -byte _dstAddr
        -byte _srcAddr
        -byte _protocolVer
        -byte _protocolType
        -byte _deviceType
        -byte _phyType
        -int _msgSeq
        -int _frameLenMax
        -byte _encryptionType
        -byte _randomNumber
        -byte[] _secret
        +DstAddr : byte
        +SrcAddr : byte
        +ProtocolVer : byte
        +ProtocolType : byte
        +DeviceType : byte
        +PhyType : byte
        +MsgSeq : int
        +FrameLenMax : int
        +EncryptionType : byte
        +Serialize() byte[]
        +Deserialize(data)
    }

    class FrameBuilder {
        -byte[] _buffer
        +Buffer : byte[]
        +AppendBytes(bytes)
        +AppendByte(b)
        +AppendString(s)
        +AppendInt(i)
    }

    class Checksum {
        -int[] crc_16
        -int[] crc_32
        +CRC16(data) int
        +CRC32(data) int
    }

    class ByteUtils {
        +Reverse(bytes) byte[]
        +BCDValue(b) int
        +ShortValue(bytes) short
        +UIntValue(bytes) uint
        +IntValue(bytes) int
        +LongValue(bytes) long
        +CopyBits(src,dst,offset)
        +OffsetBits(data,offset)
        +ToHexString(bytes) String
        +ToBitString(bytes) String
    }

    class FontMetrics {
        -Font font
        -int height
        +Height : int
        +stringWidth(text) int
    }

    class BxUtility {
        +CurrentTimeMillis() long
        +FindBytes(source,find) int
        +ReplaceBytes(source,find,repl)
        +GetProgramFiles(areas) BxProgramFile[]
        +Encode(bitmap,colorType) byte[]
        +EncodeColorR(bitmap) byte[]
        +EncodeColorRG(bitmap) byte[]
        +EncodeColor565(bitmap) byte[]
    }

    class BxProgramFile {
        -String _name
        -byte[] _full
        +Name : String
        +Type : FileTypes
        +Full : byte[]
        +Len : int
        +GenerateBxProgramFile()
    }

    class BTMessage {
        +Data : byte[]
        +Color : int
    }

    Program --> Configuration : reads config
    Program --> BxScreen : manages screens
    BxScreen --> BxMessage : builds messages
    BxScreen --> BxTextCaptionArea : receives text areas
    BxScreen --> FrameBuilder : constructs frames
    BxMessage --> BxMessageHeader : contains header
    BxScreen --> BxUtility : encodes bitmaps
    BxUtility --> FontMetrics : measures text
    BxUtility --> Checksum : calculates CRC
    BxUtility --> BxProgramFile : generates files
    BxUtility --> ByteUtils : byte operations
    Program --> BTMessage : processes input
```

## Enum Types

```mermaid
classDiagram
    class ErrorTypes {
        <<enumeration>>
        OUT_OF_GROUP
        NOCMD
        BUSY
        MEMORY_VOLUME
        CHECKSUM
        FILE_NOT_EXIST
        FLASH
        FILE_DOWNLOAD
        FILE_NAME
        FILE_TYPE
        FILE_CRC16
        FONT_NOT_EXIST
        FIRMWARE_TYPE
        DATE_TIME_FORMAT
        FILE_EXIST
        FILE_BLOCK_SUM
        CONTROLLER_TYPE
        SCREEN_PARAM
        CONTROLLER_ID
        USER_SECRET
        OLD_USER_SECRET
        PHY1_NO_SECRET
        PHY1_USE_SECRET
        CMD_PARAM
        CASCADE_COMM
        NO_BATTLE_AREA
        NO_TIME_AREA
        TIMEOUT
        CONN_BROKEN
    }

    class PhyTypes {
        <<enumeration>>
        RS232
        GPRS
    }

    class EncryptionTypes {
        <<enumeration>>
        DEFAULT
        CUSTOM
    }

    class FileTypes {
        <<enumeration>>
        PROGRAM
        CONTROL_CONFIG
        SCAN_CONFIG
        PLAYING_LIST
        FIRMWARE
        FONT_LIBRARY
        LOG_FILE
        INFO_LIBRARY
        CUSTOMIZE
    }

    class ProgramLockTypes {
        <<enumeration>>
        LOCK
        UNLOCK
        SAVE_NO_POWER
        UNSAVE_NO_POWER
    }

    class ProtocolVersions {
        <<enumeration>>
        PROTOCOL_3G
        PROTOCOL_4G
        PROTOCOL_5G
    }
```

## Response / Request Classes (OFS & LED Commands)

```mermaid
classDiagram
    class AbstractOfsReq {
        <<abstract>>
        +RtnReq : byte
        +CmdGroup : byte
        +Cmd : byte
        +DataLen : int
        +Serialize() byte[]
    }

    class AbstractOfsResp {
        <<abstract>>
        +Deserialize(data)
    }

    class AbstractLedReq {
        <<abstract>>
        +Serialize() byte[]
    }

    class AbstractLedResp {
        <<abstract>>
        +Status : byte
        +Error : ErrorTypes
        +Reserved0 : byte
        +IsConnected() bool
        +IsNack() bool
        +Deserialize(data)
    }

    class Ping {
        +Serialize() byte[]
    }

    class ReturnPingStatus {
        +ControllerType : byte
        +FirmwareVersion : String
        +ScreenParaStatus : byte
        +Address : byte
        +Baudrate : int
        +ScreenWidth : int
        +ScreenHeight : int
        +Color : int
        +CurrentBrigtness : int
        +CurrentOnOffStatus : byte
        +ScanConfNumber : int
        +RowsPerChanel : int
        +GrayFlag : byte
        +UnitWidth : int
        +CascadeMode : byte
        +HostFlag : byte
        +PackageMode : byte
        +Deserialize(data)
    }

    class SwitchOnOffScreen {
        +ScreenStatus : byte
        +Serialize() byte[]
    }

    class StartFileTransf {
        +FileName : String
        +FileLen : int
        +Overwrite : bool
        +Serialize() byte[]
    }

    class WriteFileBlock {
        +FileOffset : int
        +Data : byte[]
        +Serialize() byte[]
    }

    class EndFileTransf {
        +Serialize() byte[]
    }

    class GetMemVolume {
        +Serialize() byte[]
    }

    class ReturnMemVolume {
        +TotalMemVolume : int
        +AvailableMemVolume : int
        +Deserialize(data)
    }

    class ProgramLock {
        +Nonvolatile : byte
        +Locked : byte
        +ProgramName : String
        +LockDuration : int
        +Serialize() byte[]
    }

    AbstractLedReq <|-- Ping
    AbstractLedReq <|-- SwitchOnOffScreen
    AbstractLedReq <|-- ProgramLock
    AbstractLedResp <|-- ReturnPingStatus
    AbstractOfsReq <|-- StartFileTransf
    AbstractOfsReq <|-- WriteFileBlock
    AbstractOfsReq <|-- EndFileTransf
    AbstractOfsReq <|-- GetMemVolume
    AbstractOfsResp <|-- ReturnMemVolume
```

## Method — Log Messages (dari embedded strings)

| Method Context | Log/Debug Message |
|---|---|
| `WriteProgram` (success) | `Screen {0}: write program success.` |
| `WriteProgram` (fail) | `Screen {0}: write program failed.` |
| `StartFileTransf` | `Screen {0}: SFT.` |
| `ReadDirBlock` | `Screen {0}: RDB.` |
| `GetMemVolume` | `Screen {0}: GMV.` |
| `StartWriteFile` | `Screen {0}: SWF.` |
| `WriteFileBlock` | `Screen {0}: WFB.` |
| `EndFileTransf` | `Screen {0}: EFT.` |
| Port closed | `Port {0} Closed.` |
| Memory check | `MEM not enough.` |
| Ping response | `%S@%S, screen:(%s,%s), color:%s, brightness:%s, onOff:%s, ver:%s` |
| Boot | `TJBX 20170429.` |
