# Kia Logger — Application Specification

## 1. Purpose & Overview
**Kia Logger** is a native Android vehicle telemetry and OBD-II/CAN diagnostics application tailored for Kia vehicles (UI header: `"Kia Sonet Driving Stats"`). It connects to Bluetooth SPP ELM327 OBD-II adapters (and includes an extensible USB-to-Serial host skeleton) to poll standard diagnostic PIDs, display live vehicle metrics in a dark-mode dashboard, and stream timestamped raw bus responses to an on-screen console.

---

## 2. Target Platform & Technical Stack
- **Application ID / Namespace:** `com.kia.logger`
- **Minimum SDK:** API 21 (Android 5.0)
- **Target / Compile SDK:** API 34
- **Language & Build:** Kotlin (JVM target 1.8), Gradle Kotlin DSL
- **UI Toolkit:** Android Views / AppCompat (`activity_main.xml` with `ScrollView`, `GridLayout`, Material Components)
- **Transport Services:**
  - `BluetoothService` (Classic Bluetooth RFCOMM / SPP)
  - `UsbService` (Android USB Host API skeleton + `usb_device_filter.xml`)

---

## 3. Permissions & Hardware Declarations (`AndroidManifest.xml`)
- **Bluetooth:**
  - `BLUETOOTH`, `BLUETOOTH_ADMIN` (maxSdkVersion 30)
  - `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT` (Android 12+)
  - `ACCESS_FINE_LOCATION`
- **Storage (Legacy Export Prep):**
  - `WRITE_EXTERNAL_STORAGE` (maxSdkVersion 28), `READ_EXTERNAL_STORAGE`
- **Hardware Features (optional):** `android.hardware.bluetooth`, `android.hardware.usb.host`
- **USB Device Filter (`res/xml/usb_device_filter.xml`):** Intercepts `USB_DEVICE_ATTACHED` for common OBD-II USB-UART bridge chips:
  - FTDI (`VID 1027`, `PID 24577` / `24597`)
  - Prolific (`VID 1659`, `PID 8963`)
  - CH340 (`VID 6790` / `4363`, `PID 29987`)
  - CP2102 (`VID 4292`, `PID 60000`)

---

## 4. Functional Specification

### 4.1 Telemetry Dashboard & Demo Simulation (`MainActivity.kt`, `activity_main.xml`)
- **Connection Header:** Displays connection status (`Disconnected`, `Connecting...`, `Bluetooth Connected`, `Error`) and a **Connect Bluetooth OBD-II** button.
- **Dashboard Metrics Grid:**
  - `SPEED` (`tvSpeed`, km/h)
  - `RPM` (`tvRpm`)
  - `ACCEL` (`tvAccel`, %)
  - `BRAKE` (`tvBrake`)
  - `HEADLAMP` (`tvHeadlamp`)
  - `AC TEMP` (`tvAcTemp`, °C)
  - `GEAR` (`tvGear`)
  - `HEALTH` (`tvHealth`)
- **Raw Bus Log Console (`tvRawLogs`):** Appends `[HH:mm:ss.SSS]` timestamped incoming payloads and trims buffer above 5,000 characters to prevent unbounded memory growth.
- **Demo Mode (`simulateDataForDemo`):** Periodically populates simulated telemetry and sample `41 0D` frames every 2 seconds while disconnected or in demo state so the UI can be previewed without a physical adapter.
- **Export Button (`btnExport`):** Present in the layout (`MainActivity` binds `btnExport`; file export handler is reserved for future implementation).

### 4.2 Bluetooth OBD-II Service (`BluetoothService.kt`)
- Connects to a selected paired device via standard Serial Port Profile UUID `00001101-0000-1000-8000-00805F9B34FB` on a background `ConnectThread`.
- Spawns `ConnectedThread` to continuously read `InputStream` bytes and broadcast `ACTION_BT_DATA` (`raw_data`).
- Runs a 1-second auto-polling loop cycling through standard OBD-II Mode 01 PIDs:
  - `010C\r` — Engine RPM
  - `010D\r` — Vehicle Speed
  - `0104\r` — Calculated Engine Load
  - `0105\r` — Engine Coolant Temperature
- Broadcasts lifecycle events (`ACTION_BT_CONNECTED`, `ACTION_BT_DISCONNECTED`, `ACTION_BT_ERROR`) to `MainActivity`.
- `MainActivity.parseCanData()` currently decodes `410D` hex speed responses and logs all raw frames.

### 4.3 USB Serial Service (`UsbService.kt`)
- Skeleton `Service` using `UsbManager` that checks `usbManager.deviceList` on `onStartCommand` and defines broadcast actions (`ACTION_USB_CONNECTED`, `ACTION_USB_DISCONNECTED`, `ACTION_USB_DATA`) for future wired ELM327 / CAN adapter serial I/O.

---

## 5. Architecture & File Map
- `app/src/main/java/com/kia/logger/MainActivity.kt` — Permissions, paired Bluetooth picker dialog, broadcast receiver, OBD response parser, demo telemetry generator, and log console.
- `app/src/main/java/com/kia/logger/bluetooth/BluetoothService.kt` — RFCOMM SPP socket management and 1 Hz OBD-II PID polling.
- `app/src/main/java/com/kia/logger/usb/UsbService.kt` — USB host attachment skeleton.
- `app/src/main/res/layout/activity_main.xml` — Dark-mode telemetry grid and log console layout.
- `app/src/main/res/xml/usb_device_filter.xml` — Supported USB-to-Serial vendor/product IDs.
