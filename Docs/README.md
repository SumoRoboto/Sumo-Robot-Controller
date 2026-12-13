# Mini Sumo Robot & Mobile Telemetry Platform

> Embedded firmware, modern Android mobile controller (Jetpack Compose), and integrated Web & REST Telemetry Platform with an SQLite database for an autonomous and RC-capable **Mini Sumo Robot**.

---

## Project Overview

The objective of this project is to build a complete software and hardware ecosystem for an autonomous and remote-controlled Mini Sumo Robot:
1. **Microcontroller Firmware**: Real-time sensor acquisition, Dohyo border edge detection, opponent tracking, and motor control.
2. **Android Mobile Application**: Bluetooth Classic (HC-05) remote control, built-in virtual robot simulation, live telemetry streaming, 60 FPS Sumo mini-game, and comprehensive telemetry session analysis with charting.
3. **Telemetry Platform (Backend & Web)**: Dual-stream data pipeline with Hot Path (immediate safety alerts) and Cold Path (normal operational logs) evaluated by an integrated Rule Engine, persisted in SQLite, and visualized on a browser dashboard.

---

## Repository Structure

```text
.
├── Application/              # Android Mobile Application source code (Kotlin, Jetpack Compose, Retrofit)
├── Assets/                   # Pre-built, ready-to-install APK binaries (SumoRobot.apk)
├── Backend/                  # Python virtual environment (venv) and requirements.txt dependencies
├── Docs/                     # Documentation (README.md, KANBAN.md, SumoRoboto.pdf)
├── Gravitas/                 # Microcontroller firmware (PlatformIO / Arduino Nano C++)
├── scripts/                  # Automation and server startup scripts (start_server.sh)
├── Start_Sumo_Server.command # 1-click desktop server launcher
└── TelemetryPlatform/        # Web interface and Python REST API server with SQLite database
    ├── backend/              # mock_server.py, telemetry.db database, and tests/ (pytest)
    └── web/                  # index.html (Web Dashboard) & test.html (Diagnostic Console)
```

---

## Android Mobile Application (`Application/`)

The mobile application is built using modern Android architecture components (**Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM pattern**, and **Coroutines / StateFlow**).

### Core Features:
* **Guided Robot Connection (`ConnectionScreen`)**:
  * 4-step Bluetooth pairing flow (Welcome → Prepare → Radar Scanning → Retry/Not Found) for HC-05 / HC-06 Classic SPP modules.
  * **Virtual Sumo Robot Mode**: Test app features without physical hardware, backed by a monotonic load-based battery discharge model.
* **Unified Telemetry & Data Hub (`TelemetryScreen` – `Telemetry` tab)**:
  * **Session Recorder & 5 Hz Generator**: Record live robot streams (`Felvétel` → `Mentés és feltöltés`) or generate simulated combat runs locally (`Generál` → `Generálás leállítása és mentése`), with `MATCH` / `FREE ROAM` modes and notes.
  * **Native Compose Canvas Chart**: Multi-metric plots (`Akku`, `Távolság`, `PWM`) for both live buffers and loaded database sessions (`GET /api/sessions/{id}/points`) with touch scrubbing.
  * **10-Item Rolling Feed & Filtering**: Real-time `Összes`, `Cold Path`, `Hot Path`, and `Menetek` filters, expandable search bar, and local-timezone timestamps.
* **Sumo Mini-Game (`DohyoScreen` & `SumoMiniGame` – `Arena` tab)**:
  * Hardware-accelerated touch-based Dohyo mini-game (`withFrameNanos` render loop).
  * State-machine AI opponent (`Könnyű`, `Normál`, `Nehéz`), round scoring, and ring boundary collision physics.
* **Settings (`SettingsScreen` – `Settings` tab)**:
  * Theme switcher (`Sötét`, `Világos`, `Auto`) and 8 custom accent color swatches.
  * Virtual battery recharge (`Feltöltés 100%-ra` to `8.40 V`), default chart metric & session mode preferences, backend health ping (`GET /api/health`), Bluetooth reconnect, and factory reset.

### Installing the App on a Phone:
1. Download the [Assets/SumoRobot.apk](../Assets/SumoRobot.apk) package directly onto your Android device.
2. Open the file to install (allow installation from unknown sources if prompted).

### Full System Documentation:
* See [SumoRoboto.pdf](./SumoRoboto.pdf) for the complete architecture, UML diagrams, backend/web specification, and test summary.

---

## Telemetry Platform & Backend (`TelemetryPlatform/`)

The telemetry platform handles data logging, persistence, safety rule evaluation, and real-time visualization for both the physical robot and the mobile app.

### REST API Endpoints (`TelemetryPlatform/backend/mock_server.py`):
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/health` | Health check endpoint (`{"status": "ok"}`) |
| `GET` | `/api/telemetry` | Current live telemetry stream |
| `GET` | `/api/history?type={all\|cold\|hot}` | Filtered telemetry logs and safety alert events |
| `GET` | `/api/sessions` | List of all recorded telemetry sessions |
| `POST` | `/api/sessions` | Upload a new telemetry session with data points |
| `GET` | `/api/sessions/<id>/points` | Retrieve granular telemetry points of a session for charting |
| `POST` | `/api/simulator/start` | Start the server-side simulation engine |
| `POST` | `/api/simulator/stop` | Stop and persist the server simulation session |
| `POST` | `/api/server/shutdown` | Gracefully shut down the server process remotely |
| `DELETE` | `/api/database/clear` | Clear the database and reset auto-increment IDs |

### Starting the Server:
* **Double-click (macOS)**: Run [Start_Sumo_Server.command](../Start_Sumo_Server.command) in the project root.
* **Terminal (macOS / Linux)**:
  ```bash
  ./scripts/start_server.sh
  ```
  *(The script automatically activates the Python virtual environment, configures `adb reverse tcp:8000 tcp:8000` for emulators, and prints local network IP addresses).*

---

## Robot Hardware & Firmware (`Gravitas/`)

* **Microcontroller**: Arduino Nano (ATmega328P, 16 MHz, 5V).
* **Motor Driver**: TB6612FNG Dual H-Bridge (PWMA: D5, PWMB: D6, STBY: A3).
* **Sensors**: 3× Analog Sensors (`S1`: A2, `S2`: A1, `S3`: A0) with multi-sample filtering (`SZURES_MERESEK = 5`).
* **Communication**: HC-05 / HC-06 Bluetooth Serial Module (UART).
* **Build System**: VS Code + **PlatformIO** (`platform = atmelavr`, `board = nanoatmega328`).

---

## Quick Start Guide

### 1. Running the App (Virtual Mode)
1. Open the `Application/` directory in **Android Studio**, or install [Assets/SumoRobot.apk](../Assets/SumoRobot.apk).
2. Launch the application.
3. On the connection screen, tap **"Use Virtual Sumo Robot (Demo)"**.
4. Test live telemetry, session recording/generation, the Arena mini-game, and preferences across the **"Telemetry"**, **"Arena"**, and **"Settings"** tabs.

### 2. Testing Database Synchronization
1. Start the server on your computer using `./scripts/start_server.sh` or double-click [Start_Sumo_Server.command](../Start_Sumo_Server.command).
2. In the Android app, stay on the **"Telemetry"** tab and tap **"Generál"**. Let it run for a few seconds, then tap **"Generálás leállítása és mentése"**.
3. The new session will immediately sync to the server's SQLite database and appear in the interactive chart and 10-item rolling feed.
4. Open [TelemetryPlatform/web/index.html](../TelemetryPlatform/web/index.html) (or `http://127.0.0.1:8000/`) in your web browser to view the live web dashboard.

---

## Tech Stack

* **Mobile**: Kotlin, Jetpack Compose, Material 3, Android Architecture Components, Coroutines, StateFlow, Retrofit 2, OkHttp 3.
* **Backend & Database**: Python 3, Flask, Flask-CORS, SQLite3.
* **Web Frontend**: HTML5, Tailwind CSS, Chart.js.
* **Embedded System**: C++, Arduino Framework, PlatformIO, AVR GCC.
