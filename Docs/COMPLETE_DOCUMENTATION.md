# SumoRoboto Android Alkalmazás – Rendszertervezési és Működési Dokumentáció

---

## 1. Bevezetés és Rendszer-áttekintés

### 1.1. A projekt rendeltetése
A **Sumo Roboto** egy autonóm és távvezérelhető Mini Sumo Robot számára készült natív Android kliensalkalmazás, amely egyaránt szolgál telemetria-gyűjtőként, valós idejű adatelemzőként és hardver nélküli tesztkörnyezetként. A rendszer fő feladatai:

* Bluetooth kapcsolaton keresztül érkező robot-telemetria (távolságérzékelők, vonalérzékelők, akkumulátorfeszültség) valós idejű fogadása és megjelenítése.
* Beépített **Virtuális Sumo Robot** és telefonon futó **harci adatgenerátor** biztosítása, hogy a teljes rendszer fizikai robot nélkül is tesztelhető és bemutatható legyen.
* Mérési munkamenetek (`MATCH` és `FREE_ROAM`) rögzítése, megjegyzéssel való ellátása és feltöltése a központi Flask backendre, SQLite adatbázisba.
* Valós idejű **Cold Path** és **Hot Path** naplóbejegyzések követése egy 10 elemes gördülő ablakban, teljes történeti visszakereshetőséggel.
* Natív Jetpack Compose Canvas alapú többcsatornás grafikonrenderelés és interaktív **Dohyo Arena** Sumo minijáték futtatása.

### 1.2. Alkalmazott technológiai verem

| Réteg / Terület | Alkalmazott technológia | Verzió / Konfiguráció |
| :--- | :--- | :--- |
| **Célplatform** | Android SDK | `minSdk = 26` (Android 8.0) – `targetSdk = 37` |
| **Programozási nyelv** | Kotlin | `2.2.10` (Java 11 bytecode kompatibilitás) |
| **UI keretrendszer** | Jetpack Compose + Material 3 | Compose BOM `2026.02.01`, 100% deklaratív UI |
| **Architektúra** | MVVM + Unidirectional Data Flow | `AndroidViewModel`, `StateFlow`, `SharedFlow` |
| **Aszinkronitás** | Kotlin Coroutines | `Dispatchers.IO`, `Dispatchers.Default`, `Dispatchers.Main` |
| **Hálózati kommunikáció** | Retrofit 2 + OkHttp 3 + Gson | `retrofit:2.11.0`, `logging-interceptor:4.12.0` |
| **Vezeték nélküli kapcsolat** | Android Bluetooth Classic | RFCOMM / Serial Port Profile |
| **Építőrendszer** | Gradle Kotlin DSL | AGP `9.4.1` |

---

### 1.3. A technológiai verem választásának szerepe

Fontos részleteznünk, hogy az alkalmazás felépítésénél miért az adott technológiákra esett a választás, és konkrétan melyik részrendszer megvalósításáért felelnek.

#### 1. Kotlin
* **Miért erre esett a választás:** A Kotlin az Android platform elsődleges, hivatalosan támogatott nyelve. A nullbiztonság (`nullable` vs. `non-null` típusok), az adat-osztályok (`data class`), a zárt interfészek (`sealed interface`), valamint a beépített korutinok jelentősen csökkentik a futásidejű hibák (`NullPointerException`) esélyét és a felesleges sablonkód mennyiségét a Java-hoz képest.
* **Mit valósít meg a rendszerben:** Az alkalmazás teljes forráskódja (41 `.kt` fájl) Kotlinban íródott. Típusbiztos modelleket ad a telemetriához (`TelemetryData`, `BatteryState`, `SessionModels`), állapotleírást a Bluetooth kapcsolathoz (`BluetoothConnectionState`), valamint tiszta függvényeket a soros csomagok feldolgozásához (`ProtocolParser`).

#### 2. Android SDK
* **Miért erre esett a választás:** A 26-os minimum API szint (Android 8.0 Oreo) lefedi az aktív eszközök túlnyomó többségét, miközben natívan támogatja a modern `java.time` időkezelést (`Instant`, `ZoneId`), a megbízható háttér-erőforrás-kezelést és az adaptív alkalmazásikonokat (`mipmap-anydpi-v26`). A `targetSdk = 37` biztosítja a megfelelést a legújabb rendszer- és Bluetooth-jogosultsági előírásoknak.
* **Mit valósít meg a rendszerben:** Biztosítja az `enableEdgeToEdge()` teljes képernyős megjelenítést, az Android 12+ (`API 31+`) helymeghatározástól független `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` jogosultságkezelést, valamint a `java.time` alapú helyi időzónás időbélyeg-formázást a `TelemetryScreen` listájában.

#### 3. Jetpack Compose és Material 3
* **Miért erre esett a választás:** A deklaratív UI megközelítés kiváltja a nehézkes XML layout fájlokat és `ViewBinding` rétegeket. A felület automatikusan reagál az állapotváltozásokra, beépítetten támogatja a dinamikus sötét/világos témaváltást (`MaterialTheme`), és a `Canvas` API segítségével külső diagram- vagy játékmotor-könyvtárak nélkül enged egyedi grafikát rajzolni.
* **Mit valósít meg a rendszerben:**
  * A teljes felhasználói felületet (`SplashScreen`, a 4 lépéses `ConnectionScreen`, `TopSumoAppBar`, `TelemetryScreen`, `DohyoScreen`, `SettingsScreen`).
  * A `TelemetryLineChart` natív GPU-gyorsított grafikonmotort és az érintéses értékkiolvasást.
  * A `SumoMiniGame` Canvas játékmotort.
  * A `ConnectionIllustrations` lebegő logó, pulzáló Bluetooth radar és 3D felkiáltójeles hibaábra vektorrajzait.

#### 4. MVVM architektúra és Reaktív adatfolyam (`StateFlow`, `SharedFlow`)
* **Miért erre esett a választás:** Az *Unidirectional Data Flow* (egyirányú adatáramlás) tisztán szétválasztja a megjelenítést az üzleti logikától. Az `AndroidViewModel` túléli a képernyőelforgatást és a konfigurációváltásokat, míg a `StateFlow` gondoskodik arról, hogy a UI csak a ténylegesen megváltozott adatok esetén rajzolódjon újra.
* **Mit valósít meg a rendszerben:** A `MainViewModel` központosítja az állapotkezelést (`appFlowState`, `telemetry`, `batteryState`, `historyUiState`, `serverHealth`), míg a `BluetoothManager` `SharedFlow`-n keresztül továbbítja a folyamatos telemetriamintákat anélkül, hogy a UI réteg bármilyen hálózati vagy hardveres kódot tartalmazna.

#### 5. Kotlin Coroutines
* **Miért erre esett a választás:** A Bluetooth socket olvasása, a hálózati REST kérések és a fizikai/harci szimulációs ciklusok blokkoló műveletek, amelyeket szigorúan le kell választani a fő UI szálról, különben az alkalmazás megakadna vagy lefagyna (ANR). A korutinok pehelysúlyúak, strukturált életciklusuk (`viewModelScope`) pedig automatikusan leállítja a háttérfeladatokat az alkalmazás bezárásakor.
* **Mit valósít meg a rendszerben:**
  * `Dispatchers.IO`: RFCOMM Bluetooth socket csatlakozás és soronkénti olvasás (`startReaderLoop`), 40 Hz-es parancsküldő ciklus (`startMotorTicker`), Retrofit HTTP kérések (`uploadSession`, `fetchHistory`, `checkHealth`).
  * `Dispatchers.Default`: Az 5 Hz-es telefonos harci adatgenerátor (`toggleInAppTelemetryGenerator`) és a 25 Hz-es virtuális robot szimuláció (`startSimulationLoop`).
  * `Dispatchers.Main`: Biztonságos UI állapot-visszajelzések a feltöltések lezárása után.

#### 6. Retrofit 2, OkHttp 3 és Gson Converter
* **Miért erre esett a választás:** A Retrofit az iparági szabvány deklaratív REST kliens Androidon: egy egyszerű Kotlin interfészből generálja a hálózati hívásokat, natívan támogatja a `suspend` korutin függvényeket, az OkHttp pedig pontos időkorlát-kezelést (`connectTimeout`, `readTimeout`) és hibakeresési naplózást ad hozzá. A Gson automatikusan képezi le a backend JSON válaszait Kotlin `data class` objektumokra.
* **Mit valósít meg a rendszerben:** A `NetworkClient` és a `SumoApiService` valósítja meg a teljes kommunikációt a Flask backenddel: futamok feltöltése (`POST /api/sessions`), a 10 elemes vagy keresett előzmények lekérése (`GET /api/history`), munkamenet-listák és görbepontok betöltése (`GET /api/sessions`, `GET /api/sessions/{id}/points`), az adatbázis törlése (`DELETE /api/database/clear`), valamint a szerver elérhetőségének tesztelése (`GET /api/health`).

#### 7. Android Bluetooth Classic (RFCOMM / SPP)
* **Miért erre esett a választás:** A Mini Sumo robotokban jellemzően használt HC-05 modulok nem BLE-t, hanem klasszikus Bluetooth *Serial Port Profile* (SPP) szabványt használnak. Ez közvetlen, soros UART-szerű szöveges adatfolyamot biztosít külső protokoll-keretrendszer nélkül, és egyszerűen illeszthető a robot mikrovezérlőjéhez.
* **Mit valósít meg a rendszerben:** A `BluetoothManager` kezeli a közeli eszközök felderítését (`BroadcastReceiver`), az SPP socket megnyitását, a parancsok küldését és a telemetria soronkénti olvasását, kiegészítve a beépített Virtuális Sumo Robot móddal.

#### 8. SharedPreferences (`AppSettingsManager`)
* **Miért erre esett a választás:** Egyszerű kulcs–érték párok (téma, kiemelőszín, robotnév, alapértelmezett nézetek) tárolására a `SharedPreferences` gyors, szinkron/aszinkron betöltést ad teljes adatbázis-réteg kiépítése nélkül.
* **Mit valósít meg a rendszerben:** Az `AppSettingsManager` tartósan megőrzi a felhasználó testreszabásait (`AppThemeMode`, `AppAccentColor`, robotnév, alapértelmezett grafikon metrika és menetmód), és biztosítja ezek egykattintásos gyári visszaállítását (`resetToDefaults()`).

#### 9. Gradle Kotlin DSL és Version Catalog
* **Miért erre esett a választás:** A típusbiztos Kotlin alapú build szkriptek és a központi `libs.versions.toml` fájl egységesen, átláthatóan kezelik a függőségek és fordítóbővítmények verzióit az egész projektben.
* **Mit valósít meg a rendszerben:** A teljes fordítási, erőforrás-csomagolási, unit-tesztelési (`testDebugUnitTest`) és APK-generálási folyamat automatizálását (`assembleDebug`).

---

## 2. Projekt Inicializálás és Építési Rendszer

### 2.1. Gradle konfiguráció és függőségkezelés
A projekt a szabványos Gradle Kotlin DSL (`build.gradle.kts`) és központosított `gradle/libs.versions.toml` verziókatalógus felépítést használja az `Application/` gyökérmappában:

* **Projekt szintű `build.gradle.kts`:** Regisztrálja az `android.application` (`9.4.1`) és a `kotlin.compose` (`2.2.10`) fordítóbővítményeket.
* **Modul szintű `app/build.gradle.kts`:**
  * `namespace`: `com.example.sumoroboto`
  * `compileSdk`: `37`, `minSdk`: `26`, `targetSdk`: `37`
  * `buildFeatures { compose = true }`: Engedélyezi a Compose fordítót XML layoutok helyett.
* **Fő függőségek és szerepük:**
  * **`androidx-compose-bom` (`2026.02.01`):** A Compose könyvtárak közös verziómátrixát (*Bill of Materials*) adja meg, így garantálja, hogy az összes UI, grafikai és Material csomag egymással kompatibilis verzióban kerüljön be a projektbe.
  * **`androidx-compose-material3`:** A Material You (Material 3) dizájnrendszer komponenseit (`Scaffold`, `NavigationBar`, `TopAppBar`, `Card`, `Button`, `FilterChip`, `OutlinedTextField`, `ModalBottomSheet`) és a dinamikus világos/sötét színsémákat (`darkColorScheme`, `lightColorScheme`) biztosítja.
  * **`androidx-compose-material-icons-extended`:** A kibővített Material vektorikon-készletet adja (pl. `BluetoothSearching`, `BatteryChargingFull`, `SportsKabaddi`, `DeleteSweep`, `CloudDone`), külső képfájlok nélkül.
  * **`androidx-lifecycle-viewmodel-compose`:** Összeköti az `AndroidViewModel` életciklusát a Jetpack Compose komponensfával (`viewModel()`), biztosítva, hogy a `MainViewModel` és annak `StateFlow` állapotai túléljék a képernyőelforgatást és a konfigurációváltásokat.
  * **`androidx-activity-compose`:** Lehetővé teszi a deklaratív Compose felület közvetlen csatolását a `ComponentActivity`-hez (`setContent`), az `enableEdgeToEdge()` teljes képernyős kezelést, valamint a modern jogosultságkérőt (`rememberLauncherForActivityResult`) és a `BackHandler`-t.
  * **`com.squareup.retrofit2:retrofit:2.11.0`:** Deklaratív HTTP REST kliens, amely a `SumoApiService` interfész annotált metódusait (`@GET`, `@POST`, `@DELETE`) közvetlenül aszinkron `suspend` hálózati hívásokká fordítja.
  * **`com.squareup.retrofit2:converter-gson:2.11.0`:** A Retrofit JSON konvertere, amely a Kotlin DTO objektumokat (`SessionUploadDto`, `TelemetryPointDto`) automatikusan JSON-ra szerializálja, a backend válaszait (`HistoryResponse`, `SessionSummaryDto`, `UploadResponse`) pedig visszatérési objektumokká alakítja.
  * **`com.squareup.okhttp3:logging-interceptor:4.12.0`:** A `NetworkClient`-be épített HTTP forgalomfigyelő (`Level.BODY`), amely fejlesztés közben naplózza a kimenő és bejövő REST kérések fejlécét és JSON törzsét, emellett az OkHttp kliens biztosítja a szigorú hálózati időkorlátokat (4 mp csatlakozási, 6 mp olvasási/írási timeout).
  * **`junit`, `androidx-junit` és `espresso-core`:** Az egység- (`testDebugUnitTest`, pl. `ProtocolParserTest`, `SessionModelsTest`) és műszeres Android UI tesztek futtatásához szükséges keretrendszerek.

> [!note] Kódbázis mérete és tisztasága
> Az alkalmazás Kotlin forráskódja 41 `.kt` fájlból (8 072 sor) és 3 Gradle `.kts` konfigurációs fájlból (94 sor) áll. A felület teljes egészében Compose alapú, külső diagram- vagy játékmotor-könyvtárak nélkül.

### 2.2. Android Manifest és Jogosultságkezelés
Az `AndroidManifest.xml` gondosan szétválasztja a hálózati hozzáférést, a régi és modern Android Bluetooth-jogosultságokat, valamint a fájlmegosztási konfigurációt:

1. **Hálózati jogosultságok:**
   * `INTERNET` és `ACCESS_NETWORK_STATE`: A Flask REST API végpontok eléréséhez.
   * `android:usesCleartextTraffic="true"`: Engedélyezi a titkosítatlan helyi `http://` hálózati kéréseket (`127.0.0.1:8000`, `10.0.2.2:8000` vagy helyi Wi-Fi IP).
2. **Bluetooth Classic jogosultságok (Android 11 és régebbi rendszerekhez, `maxSdkVersion="30"`):**
   * `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`.
3. **Modern Bluetooth jogosultságok (Android 12+ / API 31+):**
   * `BLUETOOTH_SCAN` (`android:usesPermissionFlags="neverForLocation"` attribútummal, így nem igényel helymeghatározási engedélyt).
   * `BLUETOOTH_CONNECT` a párosított eszközök lekérdezéséhez és az RFCOMM socketek megnyitásához.
4. **Hardver deklaráció és ablakkezelés:**
   * `<uses-feature android:name="android.hardware.bluetooth" android:required="false" />` — biztosítja, hogy az alkalmazás Bluetooth hardver nélküli emulátorokra is telepíthető maradjon.
   * `android:windowSoftInputMode="adjustResize"` — a megjegyzés- és keresőmezők használatakor automatikusan átméretezi a nézetet a billentyűzet fölé.
   * Az alkalmazás indítási hátterét (`values/themes.xml`) a `@color/ic_launcher_background` (`#2D3B4B`) szín adja meg, így a rendszerbetöltő és a `SplashScreen` között nincs fehér felvillanás.

---

## 3. Mappa- és Csomagstruktúra

A forráskód a `com.example.sumoroboto` névtéren belül szigorúan felelősségi körök szerint tagolódik megjelenítési (`ui`) és adatkezelési (`data`) alcsomagokra.

```mermaid
flowchart LR
    ROOT["com.example.sumoroboto"] --> MA["MainActivity.kt"]
    ROOT --> UI["ui/"]
    ROOT --> DATA["data/"]

    UI --> VM["MainViewModel.kt & MainScreen.kt"]
    UI --> NAV["navigation/\nAppFlowState, ScreenDestination"]
    UI --> SCR["screens/\nSplash, Connection, Telemetry, Dohyo, SumoMiniGame, Settings"]
    UI --> CMP["components/\nConnectionIllustrations, TelemetryLineChart, TopSumoAppBar, BatteryWidget"]
    UI --> THM["theme/\nTheme, Color, Type"]

    DATA --> BT["bluetooth/\nBluetoothManager, ProtocolParser, BluetoothConnectionState, BluetoothDeviceModel"]
    DATA --> NET["network/\nNetworkClient, SumoApiService"]
    DATA --> LOG["logging/\nSessionRecorder, TelemetryCsvLogger"]
    DATA --> MOD["model/\nTelemetryData, BatteryState, SessionModels, RobotMode"]
    DATA --> SET["settings/\nAppSettings, AppSettingsManager"]
```

**3.1 ábra:** A SumoRoboto alkalmazás modul- és csomagszerkezete (`ui/` és `data/` szeparáció).

> [!tip] Megjegyzés a háttérben megőrzött komponensekről
> A kódbázisban megőrzésre került a `ControlScreen.kt`, a `VirtualJoystick.kt`, a `SensorBar.kt` és a `TelemetryCsvLogger.kt` is, azonban a jelenlegi felhasználói felület az egyszerűsített, 3-füles elrendezésre (`Telemetry`, `Arena`, `Settings`) koncentrál.

| Csomag | Fő fájlok | Szerepkör |
| :--- | :--- | :--- |
| Gyökér | `MainActivity.kt` | Edge-to-edge belépési pont, `AppFlowState` átmenetvezérlés |
| `ui` | `MainViewModel.kt`, `MainScreen.kt` | Központi állapotkezelés, Scaffold és alsó navigáció |
| `ui.navigation` | `AppFlowState.kt`, `ScreenDestination.kt` | Alkalmazásszintű folyamatállapotok és a 3 fő fül definíciója |
| `ui.screens` | `SplashScreen.kt`, `ConnectionScreen.kt`, `TelemetryScreen.kt`, `DohyoScreen.kt`, `SumoMiniGame.kt`, `SettingsScreen.kt` | A felhasználó által látott összes deklaratív képernyő |
| `ui.components` | `ConnectionIllustrations.kt`, `TelemetryLineChart.kt`, `TopSumoAppBar.kt`, `BatteryWidget.kt`, `DeviceSelectionSheet.kt`, `RobotNameDialog.kt` | Újrafelhasználható UI elemek, radar/hiba illusztrációk és natív Canvas diagram |
| `ui.theme` | `Theme.kt`, `Color.kt`, `Type.kt` | Dinamikus sötét/világos Material 3 színsémák |
| `data.bluetooth` | `BluetoothManager.kt`, `ProtocolParser.kt`, `BluetoothConnectionState.kt`, `BluetoothDeviceModel.kt` | RFCOMM SPP kommunikáció, eszközkeresés és virtuális szimulációs motor |
| `data.network` | `NetworkClient.kt`, `SumoApiService.kt` | Retrofit kliens és REST végpontok |
| `data.logging` | `SessionRecorder.kt` | Futamok memóriapufferelése és JSON feltöltése |
| `data.model` | `TelemetryData.kt`, `BatteryState.kt`, `SessionModels.kt`, `RobotMode.kt` | Domain modellek és REST DTO osztályok |
| `data.settings` | `AppSettings.kt`, `AppSettingsManager.kt` | `SharedPreferences` alapú felhasználói beállítások |

---

## 4. UML Osztálydiagramok és Részletes Osztályismertetés

Az alábbi fejezet a rendszer statikus objektumorientált szerkezetét mutatja be UML osztálydiagramokkal és az egyes osztályok felelősségi köreinek részletes elemzésével.

### 4.1. Központi vezérlés és ViewModel réteg

```mermaid
classDiagram
    direction TB

    class MainActivity {
        +onCreate(savedInstanceState: Bundle)
    }

    class MainViewModel {
        +settingsManager: AppSettingsManager
        +bluetoothManager: BluetoothManager
        +sessionRecorder: SessionRecorder
        +appFlowState: StateFlow~AppFlowState~
        +connectionState: StateFlow~BluetoothConnectionState~
        +telemetry: StateFlow~TelemetryData~
        +batteryState: StateFlow~BatteryState~
        +historyUiState: StateFlow~HistoryUiState~
        +serverHealth: StateFlow~ServerHealthState~
        +connectDevice(device: BluetoothDeviceModel)
        +enterSidedoor()
        +startCloudSession(sessionType: String)
        +stopAndUploadCloudSession(notes: String)
        +toggleInAppTelemetryGenerator(sessionType: String, notes: String)
        +fetchHistory(silent: Boolean)
        +rechargeVirtualBattery()
        +checkServerHealth()
        +resetAllSettingsToDefaults()
    }

    class HistoryUiState {
        +isLoading: Boolean
        +searchQuery: String
        +filterType: HistoryFilterType
        +historyItems: List~HistoryItemDto~
        +liveHistoryItems: List~HistoryItemDto~
        +sessions: List~SessionSummaryDto~
        +selectedSessionPoints: List~TelemetryPointDto~
        +livePoints: List~TelemetryPointDto~
        +selectedSessionId: Int
        +activeMetric: GraphMetric
        +isAppGenerating: Boolean
    }

    class ServerHealthState {
        +isChecking: Boolean
        +isOnline: Boolean
        +latencyMs: Long
        +statusText: String
    }

    MainActivity --> MainViewModel : observes
    MainViewModel --> HistoryUiState : publishes
    MainViewModel --> ServerHealthState : publishes
```

**4.1 ábra:** A fő belépési pont (`MainActivity`) és a központi üzleti logika (`MainViewModel` + állapotmodelljei) UML osztálydiagramja.

#### Mit csinálnak az egyes elemek?
* **`MainActivity`:** Az alkalmazás egyetlen Android Activity belépési pontja. Bekapcsolja az `enableEdgeToEdge()` megjelenítést, példányosítja a `MainViewModel`-t, alkalmazza a `SumoRobotoTheme` témát, majd az `appFlowState` alapján `Crossfade` animációval vált a `SplashScreen`, a `ConnectionScreen` és a `MainScreen` között.
* **`MainViewModel`:** A rendszer központi agya (`AndroidViewModel`). Példányosítja és összeköti a `BluetoothManager`, a `SessionRecorder` és az `AppSettingsManager` komponenseket. Feliratkozik a beérkező telemetriára, 2,5 másodpercenként csendes háttérszinkronizációt végez a `Telemetry` fülön (`fetchHistory(silent = true)`), futtatja az 5 Hz-es telefonos harci szimulátort (`toggleInAppTelemetryGenerator`), kezeli a helyi `liveHistoryBuffer` riasztás-előnézetét, és kiszolgálja a Beállítások diagnosztikai parancsait (`checkServerHealth`, `rechargeVirtualBattery`, `resetAllSettingsToDefaults`).
* **`HistoryUiState`:** Megváltoztathatatlan adatstruktúra, amely egyetlen állapotban tartja a szűrőt (`ALL`, `COLD`, `HOT`, `SESSIONS`), a keresőszót, a távoli és élő naplólistát (`historyItems`, `liveHistoryItems`), a futamlistát (`sessions`), a grafikon pontjait (`livePoints`, `selectedSessionPoints`) és az aktív metrikát (`GraphMetric`).
* **`ServerHealthState`:** A Beállításokban megjelenő szerverkapcsolat-teszt állapotát tárolja (`isChecking`, `isOnline`, mért `latencyMs` válaszidő és magyar szöveges `statusText`).

---

### 4.2. Bluetooth alrendszer és telemetria adatmodellek

```mermaid
classDiagram
    direction TB

    class BluetoothManager {
        +connectionState: StateFlow~BluetoothConnectionState~
        +telemetryFlow: SharedFlow~TelemetryData~
        +discoveredDevices: StateFlow~List~BluetoothDeviceModel~~
        +isScanning: StateFlow~Boolean~
        +getBondedDevices() List~BluetoothDeviceModel~
        +startDiscovery()
        +connect(device: BluetoothDeviceModel)
        +connectVirtual()
        +syncSimulatedBatteryVoltage(voltage: Float)
        +disconnect()
    }

    class ProtocolParser {
        <<object>>
        +createMotorCommand(pwmL: Int, pwmR: Int) String
        +createModeCommand(mode: RobotMode) String
        +createStopCommand() String
        +parseTelemetry(line: String) TelemetryData
    }

    class BluetoothConnectionState {
        <<sealed interface>>
        Disconnected
        Connecting
        Connected
        Error
    }

    class BluetoothDeviceModel {
        +name: String
        +address: String
        +isBonded: Boolean
        +isVirtual: Boolean
    }

    class TelemetryData {
        +distL: Int
        +distR: Int
        +lineL: Boolean
        +lineR: Boolean
        +vBat: Float
        +battery: BatteryState
        +timestamp: Long
    }

    class BatteryState {
        +voltage: Float
        +percentage: Int
        +isCritical: Boolean
        +fromVoltage(vBat: Float) BatteryState
    }

    BluetoothManager --> ProtocolParser : parses / encodes
    BluetoothManager --> BluetoothConnectionState : emits
    BluetoothManager --> BluetoothDeviceModel : discovers
    BluetoothManager ..> TelemetryData : streams
    TelemetryData *-- BatteryState : contains
```

**4.2 ábra:** A Bluetooth Classic adatátvitel, a szöveges soros protokoll és a telemetria adatmodellek UML osztálydiagramja.

#### Mit csinálnak az egyes elemek?
* **`BluetoothManager`:** Kezeli az Android `BluetoothAdapter`-t és a `BroadcastReceiver` alapú eszközfelderítést (`ACTION_FOUND`, `ACTION_DISCOVERY_STARTED`, `ACTION_DISCOVERY_FINISHED`). Valódi hardverhez a standard SPP UUID (`00001101-0000-1000-8000-00805F9B34FB`) segítségével RFCOMM socketen csatlakozik, háttérszálon olvassa a soros adatokat (`startReaderLoop`), és egy 40 Hz-es parancsküldő ciklust (`startMotorTicker`) tart fenn. Virtuális módban (`connectVirtual()`) ~25 Hz-es szimulációs hurkot indít. A `syncSimulatedBatteryVoltage()` metódus garantálja, hogy a telefonos generátor által lemerített akkumulátorszint a meccs végeztével ne ugorjon vissza az eredeti értékre.
* **`ProtocolParser`:** Állapotmentes szingleton (`object`). A kimenő motor, mód- (`MODE,AUTO\n`) és vészleállító (`STOP\n`) parancsokat formázza, valamint hibatűrően feldolgozza a bejövő `TEL,<distL>,<distR>,<lineL>,<lineR>,<vBat>` sorokat.
* **`BluetoothConnectionState`:** Négyállapotú `sealed interface` (`Disconnected`, `Connecting`, `Connected`, `Error`), amellyel a UI típusbiztosan reagál a kapcsolódási eseményekre.
* **`BluetoothDeviceModel`:** Egy Bluetooth eszköz leíró modellje (`name`, `address`, `isBonded`, `isVirtual`).
* **`TelemetryData` és `BatteryState`:** Egy pillanatnyi mérési állapotot reprezentálnak. A `BatteryState.fromVoltage()` kétlépcsős görbével számolja a töltöttséget `6.0 V` (`0%`), `7.4 V` (`50%`) és `8.4 V` (`100%`) között, és `6.8 V` alatt jelzi a kritikus állapotot (`isCritical = true`).

---

### 4.3. Munkamenet-rögzítés, hálózati réteg és beállítások

```mermaid
classDiagram
    direction TB

    class SessionRecorder {
        +state: StateFlow~SessionRecorderState~
        +startSession(sessionType: String, startVbat: Float)
        +recordPoint(vbat, distL, distR, lineL, lineR, pwmL, pwmR)
        +stopAndUploadSession(endVbat: Float, notes: String, onResult)
        +cancelSession()
    }

    class AppSettingsManager {
        +themeMode: StateFlow~AppThemeMode~
        +accentColor: StateFlow~AppAccentColor~
        +robotName: StateFlow~String~
        +defaultGraphMetric: StateFlow~GraphMetric~
        +defaultSessionType: StateFlow~String~
        +resetToDefaults()
    }

    class NetworkClient {
        <<object>>
        +baseUrlFlow: StateFlow~String~
        +api: SumoApiService
        +updateBaseUrl(newUrl: String)
    }

    class SumoApiService {
        <<interface>>
        +checkHealth()
        +uploadSession(sessionData: SessionUploadDto)
        +getHistory(type: String, query: String, limit: Int)
        +getSessions()
        +getSessionPoints(sessionId: Int)
        +clearDatabase()
    }

    class SessionUploadDto {
        +sessionType: String
        +createdAt: String
        +durationMs: Long
        +startVbat: Float
        +endVbat: Float
        +notes: String
        +points: List~TelemetryPointDto~
    }

    SessionRecorder --> NetworkClient : uploads via
    SessionRecorder ..> SessionUploadDto : builds
    NetworkClient *-- SumoApiService : provides
    SumoApiService ..> SessionUploadDto : POST /api/sessions
```

**4.3 ábra:** A futamrögzítés, a REST API kliens, az adatcsomagok és a perzisztens beállítások UML osztálydiagramja.

#### Mit csinálnak az egyes elemek?
* **`SessionRecorder`:** Szinkronizált memóriapufferben (`pointsBuffer`) gyűjti a futam közbeni mérési pontokat a menet kezdetétől számított relatív ezredmásodperccel (`relTimeMs`), másodpercenként frissíti az eltelt időt, majd leállításkor összeállítja a `SessionUploadDto` csomagot és meghívja a backend feltöltést.
* **`NetworkClient`:** Szingleton HTTP kliens (`OkHttpClient` 4 mp csatlakozási és 6 mp olvasási/írási timeouttal, `HttpLoggingInterceptor`-ral és `GsonConverterFactory`-val). Automatikusan felismeri az Android emulátort (`127.0.0.1:8000`) vagy a fizikai eszköz alapcímét (`192.168.1.150:8000`).
* **`SumoApiService`:** Retrofit interfész, amely a backend REST végpontjait képezi le (`GET api/health`, `POST api/sessions`, `GET api/history` `limit` és `q` paraméterekkel, `GET api/sessions`, `GET api/sessions/{id}/points`, `DELETE api/database/clear`).
* **`SessionUploadDto`:** JSON-ra szerializált adatküldő modell (`session_type`, `created_at` ISO-8601 formátumban, `duration_ms`, `start_vbat`, `end_vbat`, `notes`, valamint a `TelemetryPointDto` pontlista).
* **`AppSettingsManager`:** `SharedPreferences` (`sumo_roboto_prefs`) alapú tartós tároló. Elmenti a téma módot (`DARK`, `LIGHT`, `AUTO`), a 8 választható kiemelőszín egyikét (`AppAccentColor`), a robot egyedi nevét, az alapértelmezett grafikonmetrikát és menetmódot, valamint egyetlen hívással visszaállítja az alapértelmezett értékeket (`resetToDefaults()`).

---

### 4.4. Felhasználói felület és navigációs hierarchia

```mermaid
flowchart TD
    MA["MainActivity"] --> THEME["SumoRobotoTheme"]
    THEME --> FLOW{"AppFlowState"}

    FLOW -->|SPLASH| SPLASH["SplashScreen"]
    FLOW -->|CONNECTION| CONN["ConnectionScreen"]
    FLOW -->|MAIN| MAIN["MainScreen"]

    CONN --> ILLUS["ConnectionIllustrations"]
    ILLUS --> HERO["FloatingSumoLogoHero"]
    ILLUS --> RADAR["BluetoothRadarView"]
    ILLUS --> ERR["ExclamationTriangleIllustration"]

    MAIN --> TOP["TopSumoAppBar + BatteryWidget"]
    MAIN --> SHEET["DeviceSelectionSheet + RobotNameDialog"]
    MAIN --> NAV{"ScreenDestination"}

    NAV -->|Telemetry| TEL["TelemetryScreen"]
    NAV -->|Arena| DOHYO["DohyoScreen"]
    NAV -->|Settings| SET["SettingsScreen"]

    TEL --> CHART["TelemetryLineChart"]
    DOHYO --> GAME["SumoMiniGame"]
    SET --> SWATCH["ColorSwatchItem"]
```

**4.4 ábra:** A képernyők, navigációs állapotok és egyedi UI komponensek hierarchikus felépítése.

* **Globális állapotgép (`AppFlowState`):** Három egymást követő nézetet vezérel (`SPLASH` → `CONNECTION` → `MAIN`). Amint a `BluetoothManager` kapcsolati állapota `Connected`-re vált (vagy a felhasználó belép a virtuális robot módba), a `MainViewModel` automatikusan átlépteti az alkalmazást `MAIN` állapotba, és az első csatlakozáskor felkínálja a `RobotNameDialog` ablakot.
* **Fő navigáció (`ScreenDestination`):** Az alsó navigációs sáv 3 letisztult fülből áll: **Telemetry**, **Arena**, **Settings**. A korábban különálló `Adatok` (`HistoryScreen`) fül egyesítve lett a `TelemetryScreen`-nel, így minden mérés, grafikon és adatbázis-kezelés egy helyen érhető el.

---

## 5. Képernyők és Vezérlők Részletes Működése

### 5.1. Betöltőképernyő (`SplashScreen`)
Az alkalmazás indításakor megjelenő márkaarculati képernyő:
* A teljes háttér az alkalmazásikon sötétkék árnyalatát (`#2D3B4B`) követi, így nem jelenik meg eltérő színű keret vagy fehér háttér az újragenerált, keretmentes `ic_sumo_logo` logó körül.
* Középen a lekerekített logó, a `MINI SUMO ROBOT` és a `TELEMETRY & LOGGING` felirat jelenik meg.
* Alul egy 2000 ms időtartamú `Animatable` töltőcsík fut végig `0%`-ról `100%`-ra (`FastOutSlowInEasing`), majd automatikusan átvált a csatlakozási képernyőre (Skip gomb nélkül).

### 5.2. Négy lépéses Csatlakozási Felület (`ConnectionScreen`)
A csatlakozási felület modern, vezetett négy-lépéses folyamatot (`PairingStep`) valósít meg a rendszer vissza-gombjának (`BackHandler`) és a sötét/világos témáknak a teljes támogatásával:

```mermaid
flowchart LR
    W["1. WELCOME\nLet's connect with\nthe Sumo Robot!"] -->|Start Pairing| P["2. PREPARE\nMake sure your\nrobot is on"]
    P -->|Continue + Jogosultságok| S["3. SCANNING\nLooking for\nnearby devices"]
    S -->|Nincs eszköz vagy hiba| E["4. NOT_FOUND\nCouldn't find any\ndevice, try again?"]
    E -->|Try Again| S
    W -.->|Use Virtual Sumo Robot| M["MAIN Dashboard"]
    S -.->|Eszköz kiválasztása| M
    E -.->|Continue with Virtual| M
```

**5.1 ábra:** A 4 lépéses vezetett Bluetooth párosítási folyamat és a Virtuális Robot gyorsindító útvonalak.

1. **Üdvözlő képernyő (`WELCOME`):** Lágy átmenetes háttérfény előtt lebegő app logó (`FloatingSumoLogoHero`), vastag címsor, kapszula alakú **„Start Pairing”** főgomb és alatta a **„Use Virtual Sumo Robot (Demo)”** gyorsindító.
2. **Előkészítő képernyő (`PREPARE`):** Emlékezteti a felhasználót a robot bekapcsolására, miközben a logó körül pulzáló Bluetooth-hullám fut. Ha hiányoznak az operációs rendszer engedélyei, itt kérhető meg a `BLUETOOTH_SCAN` és `BLUETOOTH_CONNECT` jogosultság.
3. **Radaros kereső (`SCANNING`):** A `BluetoothRadarView` koncentrikus, pulzáló radar-gyűrűket rajzol, amelyeken felugró buborékként jelennek meg a közeli vagy párosított fizikai eszközök, alatta pedig kattintható `DevicePillRow` lista segíti a választást. Minimum 2,6 másodperces animáció után, ha nincs fizikai eszköz vagy sikertelen a socket-csatlakozás (`BluetoothConnectionState.Error`), automatikusan a hibaállapotra vált.
4. **Hiba és újrapróbálás (`NOT_FOUND`):** Egyedi, 3D hatású lekerekített felkiáltójeles háromszög (`ExclamationTriangleIllustration`) jelzi a sikertelen keresést vagy kapcsolódási hibát, **„Try Again”** újrapróbálkozó gombbal és virtuális robot opcióval.

---

### 5.3. Felső Állapotsor (`TopSumoAppBar`) és `MainScreen`
A fő felület tetején folyamatosan látható vezérlősáv elemei:
* **Bal oldal:** A robot neve és alatta a `ConnectionStatusChip` (zöld pont: csatlakozva, sárga: kapcsolódás, piros: nincs kapcsolat). Megérintve megnyílik a `DeviceSelectionSheet` eszközváltó alsó lap.
* **Jobb oldal:** Az élő `BatteryWidget` animált akkumulátor-ikonnal, töltöttségi százalékkal és két tizedesjegyű feszültséggel (`pl. 7.97V`), valamint egy gyors Bluetooth bontó/csatlakoztató ikon.

### 5.4. Egységes Telemetria és Adatkezelő (`TelemetryScreen`)
A korábbi különálló felvevő és előzményképernyő összevonásával minden adatművelet egyetlen görgethető `LazyColumn` nézetbe került:

* **Egységes Munkamenet-kezelő (`UnifiedSessionControlCard`):**
  * Valós idejű státuszjelző (`MUNKAMENET KÉSZENLÉT`, `RÖGZÍTÉS`, `GENERÁLÁS`, `FELTÖLTÉS`), pontszámláló és eltelt idő (`MM:SS`).
  * **Mód (`MATCH` / `FREE ROAM`)** és **Megjegyzés** mező, amely mind a kézi felvételre, mind a telefonos generálásra érvényes.
  * **Kölcsönösen kizáró gombok:**
    * **„Felvétel”:** Elindítja a `SessionRecorder`-t a Bluetoothon vagy virtuális robottól érkező élő adatok rögzítéséhez, majd a **„Mentés és feltöltés”** gombbal `POST /api/sessions` hívással menti a menetet.
    * **„Generál”:** Beépített 5 Hz-es telefonos szimulátort futtat (váltakozó kereső és közeli harci ciklusok, terhelésarányos monoton akkumerülés), leállításkor automatikusan feltölti új futamként, és frissíti az adatlistát.
    * **Adatbázis törlése ikon:** Meghívja a `DELETE /api/database/clear` végpontot, és kiüríti a helyi élő előnézetet is.
* **Élő és Visszajátszó Grafikon:** Felette az aktív forrás jelzése (`Élő Puffer`, `Élő Felvétel`, `Élő Generálás` vagy `Session #ID` bezáró gombbal) és a 3 metrika választó (`Akku`, `Távolság`, `PWM`).
* **Gördülő Napló- és Futamlista:**
  * Szűrő chipek: `Összes`, `Cold Path`, `Hot Path`, `Menetek`, valamint lenyitható keresősáv és kézi frissítés gomb.
  * **10 elemes gördülő ablak:** Keresés nélkül alapértelmezetten legfeljebb a **10 legfrissebb** bejegyzést vagy futamot mutatja (`limit=10`), így az új rekordok folyamatosan kiszorítják a régieket. Keresés közben (`limit=500`) az összes korábbi adat visszakereshető — a `Menetek` fülön pedig azonosító, mód, megjegyzés, dátum és feszültség alapján azonnal szűr a felület.
  * **Helyi időformátum:** A `formatTimestampTime` és `formatTimestampFull` függvények az UTC (`Z`) időbélyegeket a telefon helyi időzónájára alakítva `HH:mm:ss` és `yyyy-MM-dd HH:mm:ss` formában jelenítik meg.

---

### 5.5. Aréna Minijáték (`DohyoScreen` és `SumoMiniGame`)
A második fül egy interaktív Mini Sumo küzdőtér-szimulációt biztosít:
* **Valós arányú pálya:** `38.5 cm` külső sugár, `36.0 cm` fekete belső küzdőfelület, `10x10 cm`-es alvázak `6.0 cm`-es ütközési sugárral és elülső tolópengével.
* **Magas FPS renderelés:** A `withFrameNanos` hurok közvetlenül frissíti a `MiniGameEngine`-t és kizárólag a `Canvas` rajzolását triggereli, így a Compose HUD elemei (`Forduló`, `Te : AI` pontszám, hátralévő idő) csak tényleges értékváltozáskor rekomponálódnak.
* **Fizika és AI:** Gyorsulás, súrlódás, exponenciális oldalirányú tapadás, szembőli tolóerő-összehasonlítás, valamint 3 AI nehézségi szint (`Könnyű`, `Normál`, `Nehéz`) automatikus pálya-szél korrekcióval.
* **Irányítás:** Közvetlenül a pályán történő ujjhúzás (*„Húzd az ujjad a pályán”*). A meccsek `2` nyert pontig és körönként max. `45` másodpercig tartanak.

### 5.6. Beállítások Felület (`SettingsScreen`)
Teljesen magyar nyelvű, letisztult konfigurációs központ 5 egységes kártyacsoportban:
1. **Robot Profil:** A robot nevének megjelenítése és szerkesztése (`RobotNameDialog`), valamint az aktuális Bluetooth kapcsolat szöveges jelzése.
2. **Megjelenés és Téma:**
   * Téma mód választó: `Sötét`, `Világos`, `Auto` (rendszerkövető).
   * **Minimalista Kiemelő Színválasztó:** 8 db szöveges név nélküli, külső gyűrűs kör alakú színminta (`AppAccentColor`), amely dinamikusan átszínezi az egész alkalmazást.
3. **Telemetria és Szimuláció:**
   * **Virtuális akkumulátor feltöltése:** Mutatja az aktuális feszültséget és százalékot, és a **„Feltöltés 100%-ra”** gombbal azonnal `8.40 V`-ra tölti vissza a szimulált telepet.
   * **Alapértelmezett nézetek:** Tartósan elmenti az induláskor használt grafikont (`Akku`, `Távolság`, `PWM`) és menetmódot (`MATCH`, `FREE ROAM`).
   * **Szerver kapcsolat ellenőrzése:** A **„Kapcsolat tesztelése”** gomb meghívja a `GET /api/health` végpontot, és zöld/piros jelzéssel, valamint milliszekundumos válaszidővel (`ms`) visszajelez a backend elérhetőségéről.
4. **Bluetooth Kapcsolat:** Állapotkijelzés és visszatérés a csatlakozási képernyőre (`Robot váltása vagy újracsatlakozás`).
5. **Alaphelyzetbe állítás:** Egyetlen gombbal visszaállítja a gyári értékeket (`Mini Sumo`, `Sötét` téma, ciánkék kiemelés, `Akku` grafikon, `MATCH` mód).

---

## 6. Natív Canvas Grafikonmotor (`TelemetryLineChart`)

Az alkalmazás külső diagramkönyvtárak helyett közvetlenül a Jetpack Compose `DrawScope`-ra épülő, GPU-gyorsított `TelemetryLineChart` komponenst használja.

```mermaid
flowchart TB
    L1["1. Réteg: Háttérrács\n4 vízszintes osztóvonal és dinamikus Y skálaértékek"] --> L2["2. Réteg: Kritikus küszöb\nSzaggatott piros figyelmeztető vonal 6.8V szintnél"]
    L2 --> L3["3. Réteg: Színátmenetes kitöltés\nBrush.verticalGradient a görbe alatti területen"]
    L3 --> L4["4. Réteg: Fő vonalgörbék\n1 csatorna Akkunál, 2 csatorna Bal/Jobb Távolságnál és PWM-nél"]
    L4 --> L5["5. Réteg: Érintésvizsgálat\npointerInput húzással megjelenő szaggatott kurzor és pontos érték"]
```

**6.1 ábra:** A `TelemetryLineChart` Canvas diagram rétegfelépítése és renderelési sorrendje.

### Matematikai koordináta-leképezés
A beérkező $N$ darab pont $i$-edik elemének képernyőbeli $(X_i, Y_i)$ pixelpozícióját a motor az alábbi képletekkel számítja:

$$X_i = \text{Margó}_{\text{Bal}} + \frac{i}{\max(1, N - 1)} \times \text{RajzterületSzélessége}$$

$$Y_i = \text{RajzterületAlja} - \left(\frac{\text{Érték}_i - \text{MinÉrték}}{\text{MaxÉrték} - \text{MinÉrték}}\right) \times \text{RajzterületMagassága}$$

A függőleges tengely skálája metrikától függően alkalmazkodik (pl. `Akku`: feszültségtartomány `6.0 V .. 8.4 V`, `Távolság`: `0 .. 80 cm`, `PWM`: `-255 .. +255` vagy `0 .. 255`), a felhasználó pedig az ujját végighúzva a diagramon pontosan leolvashatja bármely mérési pont numerikus értékét és az adott mintavétel relatív idejét.

---

## 7. Adatfolyam, Szimuláció és Backend Integráció

Az alkalmazás egyik legfontosabb mérnöki eleme a folyamatos, hibatűrő adatút a forrástól egészen az SQLite adatbázisig és a valós idejű visszajelzésig.

```mermaid
sequenceDiagram
    participant SRC as "Robot / Telefonos Generátor"
    participant VM as "MainViewModel"
    participant REC as "SessionRecorder"
    participant API as "Flask Backend (mock_server.py)"
    participant DB as "SQLite (telemetry.db)"

    SRC->>VM: "Minta (vBat, distL, distR, line, pwm)"
    VM->>VM: "Élő grafikon és helyi Hot/Cold előnézet frissítése"
    VM->>REC: "recordPoint() -> pointsBuffer"
    Note over VM,REC: "Menet lezárása (Mentés és feltöltés / STOP)"
    REC->>API: "POST /api/sessions (SessionUploadDto JSON)"
    API->>DB: "INSERT INTO sessions & telemetry_points"
    API->>DB: "Rule Engine -> HOT (safety_events) / COLD (telemetry_logs)"
    API-->>REC: "201 Created (session_id, saved_points)"
    REC-->>VM: "fetchHistory() -> Legfrissebb 10 rekord frissítése"
```

**7.1 ábra:** End-to-End telemetria szekvenciadiagram a mintavételezéstől a szerveroldali SQLite szabálymotor-feldolgozásig.

### 7.1. Monoton akkumulátormerülés szimulációja
Mind a `BluetoothManager` virtuális robotja, mind a `MainViewModel` telefonos generátora terhelésarányos, **szigorúan monoton csökkenő** feszültségmodellt használ:
* A korábbi terheléses feszültségesés-visszaugrás helyett a rendszer közvetlenül a robot állapotából (`isHeavyCombat`, `isCombat`, nyugodt haladás vagy állás) számolja a `drainPerTick` merülést, így a feszültség sosem pattan felfelé a harci szakaszok végén.
* A szimulált feszültség a `syncSimulatedBatteryVoltage()` híváson keresztül a futam befejezése után is megmarad a felső állapotsorban és a következő generált futamban is, egészen addig, amíg `6.55 V` alá nem csökken vagy a felhasználó a Beállításokban fel nem tölti 100%-ra (`8.40 V`).

### 7.2. Szabálymotor (Cold Path vs. Hot Path) és élő előnézet
A mobilalkalmazás és a backend egyaránt ugyanazon határértékek mentén választja szét a normál és kritikus eseményeket:
* **Hot Path (`safety_events`):**
  * `CRITICAL_BATTERY`: ha $V_{\text{Bat}} < 6.8\text{ V}$
  * `LINE_EDGE_CROSSING`: ha valamelyik vonalérzékelő aktív
  * `OBSTACLE_COLLISION`: ha valamelyik távolságérzékelő $1\text{ cm} \le d \le 15\text{ cm}$ tartományban jelez
* **Cold Path (`telemetry_logs`):** minden egyéb normál működési minta (`OK`).

Aktív felvétel vagy generálás közben a `MainViewModel.appendLiveHistorySample()` helyben is kiértékeli a mintákat (ütközésvédelemmel és minimum időközzel szabályozva), így a **Telemetry** képernyő listája valóban valós időben frissül még a végső `POST /api/sessions` feltöltés előtt is.

---

## 8. Hibatűrés és Stabilitási Mechanizmusok

* **Hálózati kiesések kezelése:** A Retrofit hívások `IOException` és timeout kivételei mindenhol kezelve vannak. Kézi frissítéskor vagy feltöltéskor a rendszer egyértelmű magyar tájékoztatást ad a szerver állapotáról, míg a 2,5 másodpercenként futó csendes háttérfrissítés offline szerver esetén nem zavarja hibaüzenetekkel a felhasználót.
* **Kölcsönös kizárás a rögzítésben:** A kézi `Felvétel` és a telefonos `Generál` nem indítható el egymással párhuzamosan, megelőzve a `SessionRecorder.pointsBuffer` pufferek összekeveredését.
* **Bluetooth szakadás elleni védelem:** Váratlan hardveres kapcsolatvesztésnél a `startReaderLoop` `finally` ága lezárja a socketet, nullázza a kimenő motorparancsokat, és `Disconnected` állapotra állítja az alkalmazást.
* **Emulátor és fizikai telefon kompatibilitás:** A `NetworkClient` automatikusan detektálja az emulátoros környezetet, és `127.0.0.1:8000` (ADB reverse) címre áll be, míg fizikai készüléken a helyi hálózati alapértelmezést használja.

<div class="page-break" style="page-break-before: always;"></div>

# Telemetria Backend Alrendszer (Flask + SQLite3)

A rendszer következő pillére a központi szerveroldali alrendszer (`TelemetryPlatform/backend/mock_server.py`), amely a REST API adatgyűjtést, az adatbázis-alapú **Rule Engine** (**Hot/Cold Path**) kiértékelést, a háromállapotú fizikai szimulátort, a perzisztens SQLite3 tárolást és az ADB porttovábbítási infrastruktúrát valósítja meg.

## 1. Bevezetés és Rendszer-áttekintés

### 1.1. A backend alrendszer célja és szerepe
A **Telemetria Backend** a teljes Mini Sumo Robot szoftverökoszisztéma központi adatgyűjtő, kiértékelő és perzisztens tároló komponense. Feladata, hogy egységes HTTP/JSON alapú REST felületen fogadja a natív Android alkalmazás által rögzített vagy generált futamokat, valós idejű szimulált robotadatokat állítson elő fizikai hardver hiányában is, továbbá valamennyi mérési pontot automatizált szabályrendszer alapján osztályozzon és tartósan rögzítsen.

A backend alrendszer fő feladatai:
* Központi adattárolás biztosítása strukturált **SQLite3** adatbázisban (`telemetry.db`), különválasztva a futamok metaadatait, az egyes mérési pontokat, a normál telemetriai naplókat és a biztonsági eseményeket.
* Adatvezérelt **Rule Engine** (`evaluate_and_route()`) futtatása, amely az adatbázis `system_config` táblájából kiolvasott küszöbértékek alapján választja szét a bejövő adatokat **Cold Path** (`telemetry_logs`) és **Hot Path** (`safety_events`) útvonalakra.
* Hibrid, háromállapotú harci szimulátor üzemeltetése (**COMBAT_PUSH**, **ROAMING**, **IDLE_SCAN**), amely élethű feszültségeséssel (Voltage Sag) és egymással összehangolt szenzor-motor viselkedéssel támogatja a tesztelést.
* Platformfüggetlen elérés biztosítása Android emulátorok (`10.0.2.2:8000`), USB-n csatlakoztatott fizikai telefonok (`adb reverse tcp:8000 tcp:8000`) és böngészős kliensek számára.

### 1.2. Kapcsolat a rendszer többi komponensével

| Alrendszer / Fájl | Felelősségi kör | Kapcsolat a backenddel |
| :--- | :--- | :--- |
| **`TelemetryPlatform/backend/mock_server.py`** | Központi Flask alkalmazás, API végpontok, hibrid szimulátor, `evaluate_and_route()` szabálymotor és DB-kezelés. | A dokumentált központi szerverkomponens (`0.0.0.0:8000`). |
| **`TelemetryPlatform/backend/telemetry.db`** | Perzisztens SQLite3 relációs adatbázis WAL móddal és integrált indexekkel. | A szerver háttértára; 5 táblában rögzíti a konfigurációt, naplókat, riasztásokat és futamokat. |
| **`TelemetryPlatform/web/index.html`** | Böngészőben futó vizuális műszerfal 3 Chart.js diagrammal és előzményszűrővel. | $500\text{ ms}$-onként hívja a `/api/telemetry`-t, $2000\text{ ms}$-onként a `/api/history` és `/api/sessions` végpontokat. |
| **`TelemetryPlatform/web/test.html`** | Fejlesztői konzolos tesztoldal valós idejű színezett folyammal és SQLite keresővel. | A REST végpontok, valamint a Cold/Hot Path működés 1:1 diagnosztikai ellenőrzésére szolgál. |
| **`Application/` (Android App)** | Natív Kotlin / Compose mobil kliens (`SessionRecorder`, `NetworkClient`, `SumoApiService`). | Futamok feltöltése (`POST /api/sessions`), korábbi menetek és naplók lekérése, szimulátor távvezérlés. |
| **`scripts/start_server.sh` & `Start_Sumo_Server.command`** | Indítószkript és macOS parancsikon a szerver, a virtuális környezet és az ADB loop elindításához. | Automatikusan aktiválja a környezetet, elindítja a Flasket, és $5\text{ mp}$-enként frissíti az `adb reverse` csatornát. |

### 1.3. Alkalmazott technológiai verem és könyvtárak

A backend tudatosan könnyűsúlyú, determinisztikus és külső adatbázis-szerver nélküli technológiákra épül:

* **Futási környezet:** Python 3.x standard könyvtárakkal (`sqlite3`, `threading`, `json`, `datetime`, `subprocess`).
* **Web és REST keretrendszer:** **Flask `3.1.3`** és **Flask-CORS `6.0.5`** a kereszt-tartományi (Cross-Origin) HTTP JSON kérések akadálytalan kiszolgálására.
* **Relációs adatbázis:** Beágyazott **SQLite3**, egyedi `get_db_connection()` factory mintával (WAL naplózási mód, $5\text{ s}$ `busy_timeout` és `PRAGMA foreign_keys = ON`).
* **Kompatibilitási csomagjegyzék (`Backend/requirements.txt`):** Korábbi fejlesztési körből örökölt kompatibilitási bejegyzésként tartalmazza a `fastapi==0.162.0`, `uvicorn==0.54.0`, `pydantic==2.14.1` csomagokat is, miközben az aktív termelési szerver tisztán a Flask alapú `mock_server.py`-ból fut.
* **Automatizált tesztelés:** **pytest** keretrendszer (`TelemetryPlatform/backend/tests/test_mock_server.py`).

---

## 2. Követelményelemzés és Specifikáció (SRS)

### 2.1. Funkcionális követelmények

* **`REQ-BE-01` – REST API végpontok kiszolgálása:** A szervernek HTTP JSON végpontokat kell nyújtania az élő telemetriához, parancskezeléshez, szimulátorhoz, előzményekhez, futamfeltöltéshez, adatbázis-ürítéshez, állapotellenőrzéshez és távoli leállításhoz.
* **`REQ-BE-02` – Hot/Cold Path útválasztás (Rule Engine):** Minden beérkező vagy szimulált telemetria mintát a `system_config` táblában rögzített határértékekhez kell hasonlítani. Határérték-átlépés esetén **Hot Path** (`safety_events`), normál állapotban **Cold Path** (`telemetry_logs`) táblába történjen a mentés.
* **`REQ-BE-03` – Mobil futamok (Session) tárolása és visszakeresése:** Az Android kliens által küldött teljes futamokat (`MATCH`, `FREE_ROAM`, kezdő/záró feszültség, jegyzet, mérési pontok tömbje) egyetlen adatbázis-tranzakcióban kell elmenteni a `sessions` és `telemetry_points` táblákba, majd származtatni belőlük a történeti naplóbejegyzéseket is.
* **`REQ-BE-04` – Szabályozható 3 állapotú robot szimulátor:** A backendnek képesnek kell lennie külön szálon és kliens pollinghoz kötötten élethű szimulált robotadatokat generálni (`COMBAT_PUSH`, `ROAMING`, `IDLE_SCAN`), akkumulátor-terhelési eséssel és fokozatos merüléssel.
* **`REQ-BE-05` – Távoli vezérlőparancsok és E-STOP:** A szervernek fogadnia kell a `MANUAL`/`AUTO` üzemmódváltást és az `S` (Stop / E-STOP) vészparancsot, azonnal $0$ PWM-re állítva a motorkimeneteket.
* **`REQ-BE-06` – Adatbázis teljes tisztítása:** A kliensek kérésére törölnie kell az operatív táblákat és nulláznia az `sqlite_sequence` számlálókat, a `system_config` konfigurációs rekordok megőrzése mellett.
* **`REQ-BE-07` – Automatikus ADB Reverse felügyelet:** USB-s mobilfejlesztéshez az indítókörnyezetnek automatikusan és ismétlődően létre kell hoznia az `adb reverse tcp:8000 tcp:8000` porttovábbítást.

### 2.2. Nem-funkcionális követelmények

* **`REQ-NBE-01` – Szálbiztonság és párhuzamosság:** A közös memóriabeli robotállapot (`robot_state`) módosítását kölcsönös kizárással (`threading.Lock` – `sim_lock`) kell védeni a polling szál, a fallback szál és a HTTP kérések közötti versenyhelyzetek (race condition) elkerülésére.
* **`REQ-NBE-02` – Adatbázis konzisztencia és zárkezelés:** Az SQLite kapcsolatoknak `WAL` módban és $5000\text{ ms}$ várakozási idővel (`timeout=5.0`) kell futniuk, kiküszöbölve a párhuzamos írásból eredő `database is locked` hibákat.
* **`REQ-NBE-03` – Integritás és kaszkád törlés:** A mérési pontok nem létezhetnek szülő futam nélkül (`FOREIGN KEY (session_id) REFERENCES sessions(id) ON DELETE CASCADE`), és a szimulátor/CLI kivételek ne okozhassák a fő Flask szerver leállását.
* **`REQ-NBE-04` – Egységes JSON hibakezelés:** Nem létező végpontok vagy hibás bemenetek esetén Flask globális hibakezelő (`404`, `400`, `500`) adjon vissza jól formázott JSON választ HTML hibaoldal helyett.
* **`REQ-NBE-05` – Kereszt-platform időbélyeg-kezelés:** A mobil kliensektől érkező ISO 8601 (`2026-...Z`) és a lokális szerveridő (`YYYY-MM-DD HH:MM:SS`) rekordokat egységes kulcson kell időrendbe rendezni az előzmények lekérdezésekor.

### 2.3. Rendszerszereplők és Használati Esetek (Use-Case)

A backend alrendszerrel négy jól elkülönített szereplő lép interakcióba:
1. **Android Mobil App:** Futamok rögzítése és feltöltése (`POST /api/sessions`), korábbi menetek és grafikonpontok lekérdezése, valamint szimulátor/szerver elérés.
2. **Web Dashboard / `test.html`:** Valós idejű $500\text{ ms}$-os vagy $1000\text{ ms}$-os telemetria polling, üzemmód- és vészparancs-küldés, előzményszűrés.
3. **Fejlesztő / Operátor:** Szerver indítása, szimulátor vezérlése, adatbázis tisztítása és rendszerállapot-ellenőrzés (`Health Check`).
4. **ADB Környezet:** Automatikus USB porttovábbítás fenntartása a fizikai Android eszköz felé.

| Azonosító | Használati eset | Elsődleges szereplő(k) | Kapcsolódó megjegyzés |
| :--- | :--- | :--- | :--- |
| **UC-01** | Futam feltöltése (`POST /api/sessions`) | Android Mobil App | Tartalmazza az **«include» UC-09 Rule Engine kiértékelést**. |
| **UC-02** | Futamok és grafikonpontok lekérése | Android App, Web Dashboard | Listázza a lezárt `sessions` sorokat és a részletes pontlistát. |
| **UC-03** | Élő telemetria polling (`GET /api/telemetry`) | Web Dashboard, `test.html` | Tartalmazza az **«include» UC-09 Rule Engine kiértékelést**. |
| **UC-04** | Robot parancs és módváltás | Web Dashboard | Üzemmódváltás (`MANUAL`/`AUTO`) és E-STOP végrehajtása. |
| **UC-05** | Hot/Cold előzmények szűrése | Android App, Web, Operátor | Szűrt lekérdezés `all`, `hot`, `cold` típusok és kereső alapján. |
| **UC-06** | Szimulátor indítása / leállítása | Android App, Web, Operátor | Létrehozza vagy lezárja a szimulált mérési munkamenetet. |
| **UC-07** | Adatbázis ürítése | Android App, Web, Operátor | Törli a dinamikus táblákat a konfiguráció érintése nélkül. |
| **UC-08** | Health Check és távoli leállítás | Android App, Operátor | `/api/health` ping és `/api/server/shutdown` leállítás. |
| **UC-09** | Rule Engine kiértékelés (Hot/Cold Path) | Rendszer (belső) | Belső kötelező kiértékelési lépés minden új mérésnél. |
| **UC-10** | ADB Reverse porttovábbítás | ADB Környezet | A háttérben futó `setup_adb_reverse_loop()` által kezelve. |

![[assets/backend_usecase.png]]

**2.1 ábra:** A Sumo Robot Telemetria Backend (Flask + SQLite) használati eset (Use-Case) diagramja.

---

## 3. Rendszer-architektúra és Tervezés

### 3.1. Négyrétegű szerver-architektúra és hálózati topológiák
A `TelemetryPlatform/backend/mock_server.py` belső felépítése négy függőleges rétegre tagolódik:

1. **Kliens Réteg:** Android alkalmazás (`Retrofit 2`), Webes műszerfal (`index.html`, $500\text{ ms}$ polling) és Fejlesztői tesztkonzol (`test.html`, $1000\text{ ms}$ polling).
2. **Hálózati és Indítási Réteg:** `0.0.0.0:8000` porton hallgató Flask-CORS HTTP/JSON felület, kiegészítve az USB-s mobileszközökhöz szükséges $5\text{ másodperces}$ `ADB Reverse Watchdog` szálhoz.
   * *Emulátor kapcsolat:* `http://10.0.2.2:8000` (az Android emulátor alapértelmezett host hurokcíme).
   * *USB kábel (Fizikai telefon):* `http://127.0.0.1:8000` az automatikus `adb reverse tcp:8000 tcp:8000` alagúton keresztül.
   * *Helyi Wi-Fi hálózat:* `http://<gazdagép_IP>:8000` közvetlen LAN eléréssel.
3. **Flask Backend Mag (`mock_server.py`):** REST Végpont Router (`/api/*`), Szálbiztos Hibrid Szimulátor (`sim_lock`), Memóriabeli Robot Állapot (`robot_state` dict) és az Adatvezérelt Rule Engine (`evaluate_and_route()`).
4. **SQLite3 Adatbázis Réteg (`telemetry.db`):** Öt perzisztens tábla az állapotok, riasztások és futampontok tárolására.

![[assets/backend_arch.png]]

**3.1 ábra:** A backend négyrétegű szoftverarchitektúrája és adatfolyama a kliensektől az SQLite3 adatbázisig.

### 3.2. SQLite3 Adatbázis Séma és Optimalizáció

A `telemetry.db` adatbázis indításkor az `init_db()` függvényen keresztül jön létre vagy migrálódik. Valamennyi kapcsolat a központosított `get_db_connection()` segédfüggvényen halad át, amely bekapcsolja a **Write-Ahead Logging (`WAL`)** módot, a `FOREIGN KEY` kényszereket és $5.0\text{ mp}$-es zárolási időkorlátot állít be.

#### Az 5 adatbázis-tábla szerkezete

| Tábla neve | Szerepkör | Fő oszlopok és megszorítások |
| :--- | :--- | :--- |
| **`system_config`** | Rule Engine dinamikus küszöbértékek | `key` (PK, TEXT), `value` (REAL). Alaprekordok: `BATTERY_CRITICAL_MIN = 6.4`, `BATTERY_WARNING_MIN = 6.8`, `OBSTACLE_CRITICAL_CM = 5.0`, `MOTOR_PWM_MAX = 255.0`. |
| **`telemetry_logs`** | **Cold Path** – normál működési naplók | `id` (PK AUTOINCREMENT), `timestamp` (TEXT), `raw_measurement` (JSON string), `status` (`"OK"`). |
| **`safety_events`** | **Hot Path** – kritikus riasztások | `id` (PK AUTOINCREMENT), `timestamp` (TEXT), `rule_triggered` (`BATTERY_CRITICAL` / `OBSTACLE_COLLISION`), `message` (TEXT), `raw_measurement` (JSON string). |
| **`sessions`** | Mobil és szimulátor futamok fejlécei | `id` (PK AUTOINCREMENT), `session_type` (`MATCH` / `FREE_ROAM`), `created_at` (TEXT), `duration_ms` (INTEGER), `start_vbat` (REAL), `end_vbat` (REAL), `notes` (TEXT). |
| **`telemetry_points`** | Futamok másodperc/ms alapú pontsorozatai | `id` (PK AUTOINCREMENT), `session_id` (FK $\rightarrow$ `sessions.id` `ON DELETE CASCADE`), `rel_time_ms` (INTEGER), `vbat`, `dist_l`, `dist_r`, `line_l`, `line_r`, `pwm_l`, `pwm_r`. |

#### Teljesítmény-indexek
A lekérdezések gyorsításához három dedikált index kerül létrehozásra indításkor:
* `idx_telemetry_logs_ts` a `telemetry_logs(timestamp)` oszlopon.
* `idx_safety_events_ts` a `safety_events(timestamp)` oszlopon.
* `idx_telemetry_points_session` a `telemetry_points(session_id, rel_time_ms)` összetett kulcson a villámgyors grafikon-betöltés érdekében.

### 3.3. Adatvezérelt Rule Engine (`evaluate_and_route`) működése

A backend egyik kulcsfontosságú tervezési mintája, hogy a riasztási logikát nem keménykódolt konstansok vezérlik, hanem a futási környezetből dinamikusan lekérdezett adatbázis-paraméterek (`system_config`). A `evaluate_and_route()` függvény minden új mérési ponton lefuttatja a következő kiértékelési sorrendet:

1. **Küszöbértékek betöltése:** Kiolvassa a `system_config` táblából a `BATTERY_CRITICAL_MIN` ($6.4\text{ V}$) és az `OBSTACLE_CRITICAL_CM` ($5.0\text{ cm}$) határértékeket.
2. **1. Szabály – Kritikus Akkumulátorfeszültség (`BATTERY_CRITICAL`):**
   Ha $\text{bat} \le \text{BATTERY\_CRITICAL\_MIN}$ ($6.4\text{ V}$):
   * A mérés a **Hot Path** ágra irányul: rekord szúródik be a `safety_events` táblába (`Kritikus akkufeszültség (<val>V)!`).
3. **2. Szabály – Ütközésközeli Akadály (`OBSTACLE_COLLISION`):**
   Ha az akku rendben van, de $\min(S_1, S_2) \le \text{OBSTACLE\_CRITICAL\_CM}$ ($5.0\text{ cm}$):
   * A mérés szintén a **Hot Path** ágra (`safety_events`) kerül (`Ütközésveszély! Túl közeli akadály (<val>cm).`).
4. **3. Alapértelmezett Útvonal – Normál Működés (`Cold Path`):**
   Amennyiben egyik kritikus küszöb sem sérül:
   * A mérés a **Cold Path** ágra (`telemetry_logs`) íródik `"OK"` státusszal, a nyers JSON mérési csomaggal együtt.

![[assets/backend_rule_engine.png]]

**3.2 ábra:** Az adatvezérelt Rule Engine (`evaluate_and_route`) Hot Path és Cold Path döntési folyamata.

### 3.4. Hibrid Szimulátor és Fizikai Feszültségmodellezés

Hardver hiányában a `mock_server.py` egy élethű, háromállapotú állapotgépen alapuló virtuális robotot működtet, amelyet a `sim_lock` szálzár véd:

* **Háromállapotú harci logika:**
  * `COMBAT_PUSH`: Közeli ellenfél észlelésekor aktiválódik; maximális PWM ($210\text{–}255$), kis szenzortávolságok ($1\text{–}15\text{ cm}$) és nagy áramfelvétel jellemzi.
  * `ROAMING` ($80\%$ esély normál kereséskor): Folyamatos pásztázó mozgás közepes PWM teljesítménnyel ($80\text{–}160$) és közepes akadálytávolságokkal ($15\text{–}65\text{ cm}$).
  * `IDLE_SCAN` ($20\%$ esély): Megtorpanás / helyben tájékozódás ($0$ PWM).
* **Valósághű Voltage Sag (Terhelés alatti feszültségesés):**
  A szimulátor az üresjárati feszültséget (`sim_battery_ocv`) fokozatosan meríti $8.35\text{ V}$-ról $6.5\text{ V}$ felé. Amikor a robot `COMBAT_PUSH` állapotba lép, $35\%$ valószínűséggel hirtelen $6.10\text{–}6.40\text{ V}$-os terhelési feszültségesést generál, amely determinisztikusan kiváltja a Rule Engine `BATTERY_CRITICAL` eseményét is tesztelési célból.
* **Hibrid időzítés (1:1 Polling + Fallback Szál):**
  Minden webes `GET /api/telemetry` kérés közvetlenül léptet egy mintát a `sim_lock` védelme alatt, biztosítva az 1:1 adatfrissítést. Ha a webes kliens lecsatlakozik (több mint $1.3\text{ mp}$-ig nem érkezik kérés), egy háttérben futó `simulator_fallback_worker` démon szál veszi át a generálást $1.0\text{ mp}$-es ütemben mindaddig, amíg a szimulátor fut.

### 3.5. REST API Végpont Katalógus és Mobil-Backend Adatfolyam

| HTTP Metódus | Végpont | Fő feladat |
| :--- | :--- | :--- |
| `GET` | `/api/health`, `/` | Szerver elérhetőség (`status: "ok"`) és élő webes kapcsolat ellenőrzése. |
| `GET` | `/api/telemetry` | Aktuális `robot_state` JSON visszaadása; futó szimulátor esetén új minta generálása és Rule Engine futtatása. |
| `POST` | `/api/simulator/start` | Szimulátor indítása, új szimulációs munkamenet nyitása a `sessions` táblában. |
| `POST` | `/api/simulator/stop` | Szimulátor leállítása és az aktuális munkamenet lezárása/összesítése. |
| `POST` | `/api/command` | Robot módváltás (`MANUAL`/`AUTO`) vagy azonnali `S` (STOP / E-STOP) vészparancs feldolgozása. |
| `GET` | `/api/history` | Összevont Cold Path + Hot Path előzmények lekérdezése `type` (`all`/`hot`/`cold`), `q` keresőszó és `limit` paraméterekkel. |
| `POST` | `/api/sessions` | Teljes Android mobil futam (`SessionUploadDto` + `telemetry_points` tömb) atomi mentése és pontonkénti Rule Engine kiértékelése. |
| `GET` | `/api/sessions` | A rögzített futamok listázása pontszámmal és időtartammal (`point_count`). |
| `GET` | `/api/sessions/<id>/points` | Egy adott futam időrendbe állított pontlistájának lekérése grafikonrajzoláshoz. |
| `DELETE` | `/api/database/clear` | Operatív táblák kiürítése és `sqlite_sequence` számlálók nullázása (`system_config` megtartásával). |
| `POST` | `/api/server/shutdown` | Kliensből indítható kontrollált szerverleállítási végpont. |

![[assets/backend_sequence.png]]

**3.3 ábra:** Az Android alkalmazás, a Flask Backend és az SQLite adatbázis közötti végpont-szintű szekvenciadiagram (`POST /api/sessions` és `GET /api/sessions/{id}/points`).

---

## 4. Minőségbiztosítás, Tesztelés és Kódellenőrzés

### 4.1. Interaktív Diagnosztika (`test.html`) és SQLite 1:1 Verifikáció

A backend fejlesztése során egy külön diagnosztikai konzol (`TelemetryPlatform/web/test.html`) szolgált az API válaszok és a Rule Engine azonnali vizsgálatára. Az alábbi két ábra igazolja az adatkonzisztenciát a kliensoldali naplózás és a fizikai SQLite állomány sorai között:

![[assets/backend_test_console.png]]

**4.1 ábra:** A fejlesztői tesztkonzol (`test.html`), amely párhuzamosan mutatja az élő polling során érkező Cold Path / Hot Path csomagokat és az adatbázis-kereső találatait.

![[assets/backend_sqlite_db.png]]

**4.2 ábra:** A `telemetry.db` állomány `telemetry_logs` táblájának közvetlen adatbázis-nézete, amely 1:1 egyezést mutat a konzolban megjelent rekordokkal.

### 4.2. Automatizált Pytest Egység- és Integrációs Tesztelés

A funkcionális és regressziós stabilitást a `TelemetryPlatform/backend/tests/test_mock_server.py` tesztcsomag garantálja, amely elkülönített ideiglenes adatbázis-példányokon ellenőrzi valamennyi végpontot, határérték-szabályt és hibakezelő ágat:

| Tesztelt terület | Lefedett ellenőrzések | Státusz |
| :--- | :--- | :--- |
| **Rule Engine (`evaluate_and_route`)** | Kritikus akkumulátor ($\le 6.4\text{ V}$), akadályközelség ($\le 5.0\text{ cm}$) és normál Cold Path útválasztás ellenőrzése. | **PASS** |
| **Session API (`/api/sessions`)** | Atomi feltöltés, külső kulcsok, pontlekérés (`/points`), `ON DELETE CASCADE` viselkedés és rossz típusok (`400 Bad Request`) kezelése. | **PASS** |
| **Szimulátor & Parancsok** | Start/Stop életciklus, `MANUAL`/`AUTO` módváltás, `E-STOP` ($0$ PWM) nullázás, párhuzamos állapot-szálbiztonság. | **PASS** |
| **History & Vegyes Időbélyegek** | `all`/`hot`/`cold` szűrés, szöveges keresés (`q`) és az ISO 8601 + lokális formátumú időbélyegek hibamentes rendezése. | **PASS** |
| **Adatbázis Ürítés & JSON Hibák** | `/api/database/clear` táblatörlés `system_config` megőrzéssel, valamint a `404`/`500` JSON válaszformátum ellenőrzése. | **PASS** |

> [!tip] Tesztfutási összegzés
> A `TelemetryPlatform/backend/tests/test_mock_server.py` teljes, **$34\text{ tesztesetből}$** álló automatizált `pytest` csomagja **$0.14\text{ másodperc}$** alatt, **$100\%$-os sikeraránnyal (`34/34 PASS`)** lefutott, igazolva a szerveroldali logika determinisztikus működését.

### 4.3. Code Review és Architekturális Finomhangolási Ciklusok

1. **1. Review ciklus – FastAPI $\rightarrow$ Flask konszolidáció (`89682e3`):**
   * *Változás:* Eltávolításra került a párhuzamos, redundáns FastAPI kódág (`-3192` sornyi kód törlése); a rendszer teljes szerveroldali logikája egyetlen letisztult, könnyen indítható Flask magba (`mock_server.py`) koncentrálódott.
2. **2. Review ciklus – Mobil integrációs és mező-inkonzisztencia javítások (`cdfff8e`, `166d6f9`):**
   * *Változás:* Szinkronizálásra kerültek az Android `SessionUploadDto` és `TelemetryPointDto` mezőnevei a backend SQLite sémájával (`rel_time_ms`, `vbat`, `dist_l`, `dist_r`, `line_l`, `line_r`, `pwm_l`, `pwm_r`), megszüntetve a mobil feltöltések sorosítási hibáit.
3. **3. Review ciklus – Pre-release QA szigorítás:**
   * *Változás:* Bevezetésre került a közös `get_db_connection()` factory `WAL` móddal és `FOREIGN KEY` kényszerrel, a 3 új teljesítmény-index, a vegyes időbélyegeket normalizáló rendezési segédfüggvény, az egységes JSON hibakezelő, valamint a `scripts/start_server.sh` automatikus `.venv` felismerése.

---

## 5. Összegzés és Továbbfejlesztési Lehetőségek

### 5.1. Összegzés
A **Sumo Robot Telemetria Backend** stabil, gyors és könnyen üzemeltethető alapot biztosít mind a webes műszerfal, mind a natív Android kliens számára. A `WAL`-móddal támogatott SQLite3 adatbázis, az adatbázisból vezérelt `evaluate_and_route()` **Rule Engine**, a terheléses feszültségesést modellező 3 állapotú szimulátor és az automatikus `ADB Reverse` watchdog együttesen egy hibamentes, egyetlen paranccsal indítható fejlesztői és bemutató platformot hoznak létre, amelyet a $34$ darabos `pytest` tesztcsomag is alátámaszt.

### 5.2. Továbbfejlesztési irányok
* **Többszintű riasztási rendszer (`WARNING` + `CRITICAL`):** A `system_config` táblában már jelen lévő `BATTERY_WARNING_MIN = 6.8` küszöbérték teljes bevonása a Rule Engine-be, külön sárga `WARNING` szintű naplóállapottal a kritikus `6.4 V` előtti korai figyelmeztetéshez.
* **Legacy függőségek és útvonalak tisztítása:** A `Backend/requirements.txt` fájlban hagyott használaton kívüli `fastapi`/`uvicorn` csomagbejegyzések és a régi webes kódrészletek végleges kivezetése.
* **Kétirányú WebSocket vagy SSE Push támogatás:** A jelenlegi kliensoldali polling helyett eseményvezérelt valós idejű adatküldés bevezetése a nagyfrekvenciás ($40\text{ Hz}$) robot-telemetria veszteségmentes közvetítéséhez.

<div class="page-break" style="page-break-before: always;"></div>

# Webes Telemetria Dashboard Alrendszer (HTML5 + Chart.js)

A backenddel közvetlenül együttműködő böngészős megfigyelő- és vezérlőfelület (`TelemetryPlatform/web/index.html`) biztosítja a valós idejű grafikonos telemetria-megjelenítést, a **Rule Engine** (**Hot/Cold Path**) előzményeinek szűrését, a távoli **E-STOP** vészleállítást és a mentett mobil futamok profil-alapú elemzését.

## 1. Bevezetés és Rendszer-áttekintés

### 1.1. A webes alrendszer célja és rendeltetése
A webes felület a Mini Sumo Robot telemetria ökoszisztéma központi böngészőből elérhető irányító- és megfigyelőközpontja (Dashboard). Elsődleges feladata a Flask alapú backend szerveren futó szimulátor, valamint a fizikai és mobil kliens által feltöltött adatok valós idejű megjelenítése, naplózása, szabályalapú elemzése és távoli vezérlése külön telepítendő kliensalkalmazás nélkül.

A webes alrendszer fő feladatai:
* Folyamatos, $500\text{ ms}$-os HTTP lekérdezésen (polling) alapuló élő telemetria adatfolyam megjelenítése (`GET /api/telemetry`).
* Az **Akkumulátor** feszültség- és töltöttségi szintjének, a három távolságszenzor (**S1**, **S2**, **S3**) értékeinek és a bal/jobb motorok PWM teljesítményének valós idejű, három diagramon történő ábrázolása.
* Kritikus **Hot Path** biztonsági riasztások (alacsony feszültség, ütközésveszély, vészleállítás) azonnali, kiemelt bannerrel történő jelzése és nyugtázható feloldása.
* Távoli vezérlési műveletek indítása a böngészőből: szimulátor indítása/leállítása, üzemmódváltás (`MANUAL` / `AUTO`), vészleállítás (**E-STOP**) és az adatbázis teljes ürítése megerősítő dialógusablakon keresztül.
* Múltbéli **Cold Path** és **Hot Path** naplók, valamint az Android mobilalkalmazás által rögzített futamok (`Session`) böngészése, szűrése és profil alapú grafikonos visszajátszása.

### 1.2. A webes felület helye és szerepe a teljes projektben

| Alrendszer / Komponens | Fő felelősség | Kapcsolat a webes felülettel |
| :--- | :--- | :--- |
| **Webes Műszerfal (`TelemetryPlatform/web/index.html`)** | Felhasználói interakció, valós idejű adatvizualizáció, előzményszűrés és vészvezérlés. | Fő kliens: aszinkron HTTP REST kéréseket küld a backend felé (`fetch`), és `localStorage`-ban tárolja a végpont beállítást. |
| **Telemetry Backend (`TelemetryPlatform/backend/mock_server.py` + `telemetry.db`)** | Szimulátor futtatása, Rule Engine adatminősítés (Hot/Cold Path), adatok SQLite tárolása és REST API kiszolgálás. | Kiszolgálja a webes polling kéréseket (`/api/telemetry`, `/api/history`, `/api/sessions`), valamint végrehajtja a webes parancsokat. |
| **Android Mobil Alkalmazás (`Application/`)** | Hordozható robotvezérlő, adatgenerátor és futamrögítő (Session feltöltés a szerverre). | Közvetett kapcsolat az adatbázison keresztül: a mobil által feltöltött futamok (pl. `MATCH`, `FREE_ROAM`) a webes felületen azonnal elemezhetők. |
| **Fejlesztői Tesztkonzol (`TelemetryPlatform/web/test.html`)** | Minimalista, nyers szöveges diagnosztikai naplókonzol a nyers API válaszok ellenőrzéséhez. | Fejlesztési és hibakeresési társeszköz: a szimulátor és az adatbázis-válaszok párhuzamos, konzolos ellenőrzésére szolgál. |

### 1.3. Alkalmazott technológiai verem

A webes alrendszer tudatosan **build-lépés nélküli (zero-build)**, egyfájlos architektúrára épül, ami garantálja a hordozhatóságot, a gyors betöltést és azt, hogy bármilyen webszerverről vagy közvetlenül a `mock_server.py` statikus kiszolgálójáról azonnali üzembe helyezéssel működjön:

* **Strukturális réteg – HTML5:** Szemantikus felépítés három elkülönített nézetlappal (`#tab-dashboard`, `#tab-history`, `#tab-settings`) és megerősítő modális ablakkal (`#confirm-clear-modal`).
* **Stílus és dizájnrendszer – Tailwind CSS (CDN):** Használatra kész utility-first keretrendszer (`https://cdn.tailwindcss.com`), amelyet egyéni sötét paletta (`#0E1117` háttér, `#161B22` kártyák, `#30363D` keretek, ciánkék `#22D3EE`, smaragd `#2DA44E` és piros `#F85149` kiemelések) egészít ki.
* **Adatvizualizációs réteg – Chart.js (CDN):** Hardveresen gyorsított `<canvas>` alapú diagramkönyvtár (`https://cdn.jsdelivr.net/npm/chart.js`) két-tengelyes valós idejű görbék és vegyes (oszlop + vonal) historikus elemző diagramok rajzolásához.
* **Viselkedési réteg – Natív ES6+ JavaScript (Vanilla JS):** Külső állapotkezelő keretrendszer nélküli, aszinkron `async/await` + `Fetch API` alapú adatfolyam, `Promise.all` párhuzamos lekérdezésekkel, `localStorage` beállítás-perzisztenciával és XSS elleni `escapeHtml()` szanitizálással.

---

## 2. Követelményelemzés és Specifikáció (SRS)

### 2.1. Funkcionális követelmények

#### 1. Valós idejű telemetria megjelenítés és küszöbérték-kiértékelés (`REQ-FUNC-01`)
A rendszernek $500\text{ ms}$-onként le kell kérdeznie a robot állapotát, és négy központi KPI kártyán meg kell jelenítenie:
* **Akkumulátor kártya:** feszültség (V), százalékos töltöttség és állapotjelző jelvény:
  * `NOMINAL` (zöld),
  * `LOW BAT` (sárga, ha $\text{vbat} \le 6.8\text{ V}$),
  * `CRITICAL` (piros, ha $\text{vbat} \le 6.4\text{ V}$).
* **Mozgás & Mód kártya:** aktuális robotállapot (`ROAMING`, `COMBAT_PUSH`, `IDLE_SCAN`, `EMERGENCY_STOP`), pontos időbélyeg és `MANUAL` / `AUTO` üzemmód jelvény.
* **Szenzorok kártya:** az **S1** (bal), **S2** (közép) és **S3** (jobb) ultrahangos/távolságszenzorok cm-értékei dinamikus veszélyszínezéssel:
  * `CLEAR` (szabad),
  * `TRACK` ($16\text{–}35\text{ cm}$),
  * `THREAT` ($6\text{–}15\text{ cm}$),
  * `CRITICAL` ($1\text{–}5\text{ cm}$).
* **Motor PWM kártya:** a bal (`pwmA`) és jobb (`pwmB`) motorvezérlők pillanatnyi $0\text{–}255$ kitöltési tényező értékei animált teljesítménysávval.

#### 2. Három független adatvizualizációs diagram (`REQ-FUNC-02`)
* **1. Diagram (`batteryChart`):** $30\text{ pontos}$ gördülő élő ablak a feszültség (V, $5.8\text{–}8.6\text{ V}$) és a töltöttség (%, $0\text{–}100\%$) két Y-tengelyes megjelenítésére.
* **2. Diagram (`sensorPwmChart`):** $30\text{ pontos}$ gördülő élő ablak, amely párhuzamosan ábrázolja a két motor PWM terhelését (folytonos cián és borostyán görbék) és a három távolságszenzort (**S1** zöld, **S2** lila, **S3** piros szaggatott vonal).
* **3. Diagram (`sessionSummaryChart`):** Történeti összegző kombinált diagram (oszlopdiagram az átlagos PWM terhelésre + két vonalgörbe a minimális akadálytávolságra és akkumulátorfeszültségre). A felhasználó választhat a legutóbbi $25$ naplóbejegyzés vagy az adatbázisban tárolt konkrét futam (`Session`) legfeljebb $60$ mérési pontja között.

#### 3. Szimulátor vezérlés (`REQ-FUNC-03`)
A kezelősávról elindítható és leállítható a backend szimulációs motorja (`Start` és `Stop` gombok). A felületnek szinkronizálnia kell a gombok aktív/inaktív állapotát a szervertől kapott `is_simulating` jelzőbit alapján.

#### 4. Üzemmódváltás és Vészleállítás (`REQ-FUNC-04`)
A felhasználó válthat a `MANUAL` és `AUTO` üzemmódok között. Kritikus helyzetben a fejléc alatt található piros **E-STOP** gombbal azonnal leállítható a szimulátor és kiküldhető a `command: "S"` vészleállító parancs, amely mindkét motort $0$ PWM-re nullázza.

#### 5. Kritikus Hot Path riasztási banner és nyugtázás (`REQ-FUNC-05`)
Ha a backend `last_alert` vagy `last_status = "CRITICAL"` értékkel válaszol, egy piros riasztási bannernek kell megjelennie a pontos üzenettel. A felhasználó a **Vészállapot Feloldása** gombbal nyugtázhatja a riasztást, amellyel aláírást rögzít a kliensben (`dismissedAlertSignature`), és reset parancsot küld a szervernek.

#### 6. Adatbázis ürítése biztonsági megerősítéssel (`REQ-FUNC-06`)
Az **Adatbázis Törlése** gomb nem törölhet közvetlenül, hanem egy modális megerősítő ablakot nyit meg (`#confirm-clear-modal`), amely felsorolja az érintett táblákat (`telemetry_logs`, `safety_events`, `sessions`, `telemetry_points`), és csak jóváhagyás után hajtja végre a `DELETE /api/database/clear` kérést, majd nullázza a diagramokat.

#### 7. Történeti előzmények, szűrők és KPI összegző (`REQ-FUNC-07`)
Az *Előzmények & Rule Engine* fülön meg kell jeleníteni a lekérdezett bejegyzések KPI mutatóit (összes, Cold Path, Hot Path, csúcs PWM), szabad szavas keresőmezőt, valamint öt gyorsgombos szűrőt: `Összes legutóbbi`, `Kiugró Motor`, `Csak Vészleállítások`, `Alacsony Akku`, és `Mobil Futamok`.

#### 8. Rule Engine riasztási hírfolyam (`REQ-FUNC-08`)
Az előzmények jobb oldali paneljén dedikált, görgethető biztonsági naplónak kell listáznia kizárólag a **Hot Path** (`safety_events`) rekordokat, vizuálisan kiemelve a szabály nevét (pl. `OBSTACLE_COLLISION`, `BATTERY_CRITICAL`) és a kiváltó okot.

#### 9. Hálózati beállítások és kapcsolat tesztelés (`REQ-FUNC-09`)
A *Beállítások* fülön módosítható az `API_BASE_URL` (alapértelmezetten `http://127.0.0.1:8000` vagy a böngésző `window.location.origin`-je), és a **Kapcsolat Tesztelése** gombbal mérhető a válaszidő (`GET /api/health`) milliszekundumban.

---

### 2.2. Nem-funkcionális követelmények

* **Alacsony késleltetés és rajzolási teljesítmény (`REQ-NFUNC-01`):** A nagy gyakoriságú ($2\text{ Hz}$ / $500\text{ ms}$) adatok miatt a Chart.js diagramokban kötelező az animációk kikapcsolása (`animation: false`), így elkerülhető a böngésző főszálának (UI thread) túlterhelése és a görbék „úszása”.
* **Párhuzamossági zárolás (`REQ-NFUNC-02`):** A háttérben futó `fetchTelemetry()` és `loadHistoryAndEvents()` műveleteknek futási zárakkal (`isFetching`, `isLoadingHistory`, `isClearingDb`) kell rendelkezniük, hogy lassú hálózat esetén ne halmozódjanak fel az átfedő HTTP kérések.
* **Hibatűrés és offline indikáció (`REQ-NFUNC-03`):** Szerverkimaradás esetén az alkalmazás nem omolhat össze; a felső fejléc státuszának `OFFLINE`-ra kell váltania, és nem-blokkoló toast értesítésben kell tájékoztatnia a felhasználót.
* **Biztonság (`REQ-NFUNC-04`):** A szerverről származó valamennyi dinamikus szöveget (`message`, `rule`, `notes`) a kliens oldalon az `escapeHtml()` függvénnyel kell tisztítani HTML DOM-ba történő beillesztés előtt az XSS (Cross-Site Scripting) sebezhetőségek megelőzésére.
* **Reszponzivitás (`REQ-NFUNC-05`):** A felületnek Tailwind grid rendszer segítségével alkalmazkodnia kell mind széles asztali monitorokhoz (`xl:grid-cols-12`, `lg:grid-cols-3`), mind kisebb laptop vagy tablet kijelzőkhöz.

### 2.3. Használati Esetek (Use-Case modell)

A webes alrendszer használati esetei egyetlen központi szereplő – az **Operátor / Mérnök** – interakcióira épülnek, és közvetlenül a Python backend REST végpontjaira támaszkodnak:

```mermaid
flowchart LR
    Operator(["Operátor / Mérnök"])

    subgraph WebDashboard["Sumo Robot Webes Telemetria Dashboard"]
        UC1(("UC-01: Élő telemetria figyelése\n(500 ms polling)"))
        UC2(("UC-02: Szimulátor indítása és leállítása"))
        UC3(("UC-03: Üzemmód váltása (MANUAL / AUTO)"))
        UC4(("UC-04: Vészleállítás (E-STOP) és nyugtázás"))
        UC5(("UC-05: Történeti naplók szűrése és keresése"))
        UC6(("UC-06: Tárolt mobil futam grafikonos elemzése"))
        UC7(("UC-07: Adatbázis ürítése megerősítéssel"))
        UC8(("UC-08: API végpont beállítása és ping teszt"))
    end

    Backend[("Telemetry Backend (mock_server.py)")]

    Operator --> UC1
    Operator --> UC2
    Operator --> UC3
    Operator --> UC4
    Operator --> UC5
    Operator --> UC6
    Operator --> UC7
    Operator --> UC8

    UC1 -.->|GET /api/telemetry| Backend
    UC2 -.->|POST /api/simulator/*| Backend
    UC3 -.->|POST /api/command| Backend
    UC4 -.->|POST /api/command| Backend
    UC5 -.->|GET /api/history| Backend
    UC6 -.->|GET /api/sessions/*/points| Backend
    UC7 -.->|DELETE /api/database/clear| Backend
    UC8 -.->|GET /api/health| Backend
```

**2.1 ábra:** A webes dashboard használati esetei és backend kapcsolatai.

| Használati eset azonosító | Megnevezés | Elsődleges végpont | Rendszerreakció |
| :--- | :--- | :--- | :--- |
| **UC-01** | Élő telemetria figyelése | `GET /api/telemetry` | $500\text{ ms}$-onként frissíti a 4 KPI kártyát és az 1–2. Chart.js görbéket. |
| **UC-02** | Szimulátor indítása / leállítása | `POST /api/simulator/start\|stop` | Elindítja vagy leállítja a háttérben futó 3 állapotú robot szimulátort. |
| **UC-03** | Üzemmód váltása | `POST /api/command` | Átállítja a robotot `MANUAL` és `AUTO` vezérlési mód között. |
| **UC-04** | Vészleállítás és nyugtázás | `POST /api/command` (`S`) | Leállítja a motorokat ($0$ PWM), megállítja a szimulátort, és feloldja a bannert. |
| **UC-05** | Történeti naplók szűrése | `GET /api/history` | Szűri a Cold/Hot Path sorokat kategória gombok és szöveges kereső alapján. |
| **UC-06** | Mobil futam elemzése | `GET /api/sessions/{id}/points` | A 3. diagramra betölti a kiválasztott futam legfeljebb $60$ mérési pontját. |
| **UC-07** | Adatbázis ürítése | `DELETE /api/database/clear` | Modális jóváhagyás után törli az összes táblát és alaphelyzetbe állítja a UI-t. |
| **UC-08** | API végpont konfigurálása | `GET /api/health` | Menti az URL-t `localStorage`-ba, és ellenőrzi az elérhetőséget valamint a késleltetést. |

---

## 3. Rendszer-architektúra és Tervezés

### 3.1. Ügyféloldali rétegzett felépítés
Bár a teljes webes kliens a `TelemetryPlatform/web/index.html` fájlban él, belső JavaScript architektúrája négy, tisztán elválasztott logikai rétegre tagolódik:

1. **Konfigurációs és Állapot Réteg:** Globális állapotváltozók (`API_BASE_URL`, `activeTab`, `simulatorRunning`, `dismissedAlertSignature`), cache tömbök (`cachedAllHistory`, `cachedHotHistory`, `cachedSessions`) és Chart.js gördülő adatpuffer tömbök (`liveLabels`, `liveBatVolt`, `livePwmA`, stb.).
2. **Időzítő és Hálózati Réteg:** Két fő aszinkron ciklus irányítja az adatok áramlását:
   * **Gyors ciklus ($500\text{ ms}$):** `fetchTelemetry()` – élő KPI-k és 1–2. grafikon frissítése, kapcsolat késleltetés (`performance.now()`) mérése.
   * **Lassú ciklus ($2000\text{ ms}$):** `loadHistoryAndEvents()` – `Promise.all` segítségével párhuzamosan tölti le az összes naplót (`limit=500`), a Hot Path eseményeket (`limit=200`) és a futamokat (`/api/sessions`).
3. **Adatfeldolgozó és Transzformációs Réteg:** Segédfüggvények, amelyek normalizálják a backend adatait:
   * `mapRawHistoryItem(r)`: Egységesíti az SQLite-ból érkező `raw_measurement` JSON mezőket (pl. feszültség, $S_1\text{–}S_3$ szenzorok, átlagolt motor PWM számítása: $\frac{|\text{pwmA}| + |\text{pwmB}|}{2}$).
   * `calculateBatteryPercentage(vbat)`: A robot akkumulátorának feszültségtartományát ($6.0\text{ V} \rightarrow 0\%$, $8.4\text{ V} \rightarrow 100\%$) lineárisan skálázza.
4. **Megjelenítő (DOM + Chart.js) Réteg:** Felelős a kártyák színkódolásáért, a `badge` jelvények színezéséért, a táblázatsorok generálásáért, a `syncSessionChartSelector()` futamválasztó szinkronizálásáért, valamint a felhasználói `showToast()` visszajelzésekért.

### 3.2. Komponens és Adatfolyam Architektúra Diagram

```mermaid
flowchart TB
    subgraph Browser["Webes Felület (index.html)"]
        subgraph Timers["Aszinkron Időzítők"]
            T1["500 ms Polling Loop\nfetchTelemetry()"]
            T2["2000 ms History Loop\nloadHistoryAndEvents()"]
        end

        subgraph State["Memóriabeli Állapot & Cache"]
            Buffers["Gördülő Grafikon Pufferek\n(maxLivePoints = 30)"]
            Cache["History & Session Cache\ncachedAllHistory / cachedSessions"]
            Config["localStorage\n(sumo_api_base_url)"]
        end

        subgraph UI["UI & Vizualizációs Réteg"]
            KPI["4 KPI Kártya +\nHot Path Banner"]
            Charts["3 Chart.js Grafikon\n(Bat, Sensors+PWM, Session)"]
            HistoryTable["Szűrhető Táblázat +\nRule Engine Hírfolyam"]
            Modals["Megerősítő Modal +\nBeállítások"]
        end
    end

    subgraph Backend["Flask REST API (mock_server.py)"]
        API["REST Végpontok\n/api/*"]
        SQLite[("telemetry.db\nSQLite3")]
    end

    T1 -->|GET /api/telemetry| API
    T2 -->|Promise.all GET /history, /sessions| API
    API -->|JSON válasz| T1
    API -->|JSON válasz| T2

    T1 --> Buffers --> KPI
    Buffers --> Charts
    T2 --> Cache --> HistoryTable
    Cache --> Charts

    Modals -->|POST /command, /simulator/*, DELETE /database/clear| API
    Modals <--> Config
    API <--> SQLite
```

**3.1 ábra:** A webes kliens belső adatfolyama és időzítő alapú szinkronizációs architektúrája.

### 3.3. A DOM felépítése és a UI komponensek tervezése

#### Fejléc, Navigáció és Vezérlősáv
A képernyő tetején rögzített navigációs fejléc biztosítja az azonnali tájékozódást:
* **Bal oldalon:** robot ikon, eszközazonosító (`Mini Sumo`), az aktuálisan konfigurált szervercím jelvény (`127.0.0.1:8000`) és a polling mód (`Connected · HTTP Telemetry (500 ms)`).
* **Jobb oldalon:** két dinamikus státuszkapszula mutatja a motorok aktivitását (`ACTIVE` / `STOPPED`), a szerver elérhetőségét (`ONLINE` / `OFFLINE`), a mért HTTP válaszidőt (ms) és a kompakt akkumulátor töltöttségi indikátort.
* **Fülválasztó sáv:** három egyértelműen elkülönített munkaterület: *Telemetria & 3 Grafikon*, *Előzmények & Rule Engine* és *Beállítások*.

![[assets/web_header_kpis.png]]

**3.2 ábra:** A webes dashboard fejléce, a szimulátor vezérlősávja és a 4 élő KPI kártya működés közben.

A navigáció alatt helyezkedik el a központi vezérlősáv, amely a szimulátor aktuális státuszát (`FUT` vagy `LEÁLLÍTVA`) mutatja egy pulzáló zöld/szürke LED ponttal, továbbá közvetlen hozzáférést ad a `Start`, `Stop`, a vörös **E-STOP** és a borostyánsárga **Adatbázis Törlése** gombokhoz.

#### Kritikus Hot Path Banner és Biztonsági Modál
Amikor a szerver vagy a szimulátor veszélyhelyzetet jelez (pl. akkumulátorfeszültség $\le 6.4\text{ V}$ vagy ütközésközeli objektum $\le 5\text{ cm}$), a felső részben azonnal megjelenik a vörös figyelmeztető sáv a kiváltó szabály nevével és a zöld **Vészállapot Feloldása** gombbal.

![[assets/web_hotpath_banner.png]]

**3.3 ábra:** Aktív Hot Path kritikus riasztási banner (`BATTERY_CRITICAL`) nyugtázási lehetőséggel.

A destruktív művelethez (`Adatbázis Törlése`) egy sötétített hátterű (`backdrop-blur-sm`) modális megerősítő ablak (`#confirm-clear-modal`) tartozik, amely a gombokat letiltva (`isClearingDb = true`) hajtja végre a törlést, majd visszaállítja a kliens oldali cache-eket (`resetLiveCharts()`, `dismissedAlertSignature = null`).

### 3.4. Három Chart.js adatvizualizációs grafikon tervezése

#### 1. Diagram: Akkumulátor Szint & Feszültség (`batteryChart`)
Két független Y-tengellyel (`yVolt`: $5.8\text{–}8.6\text{ V}$ bal oldalon, `yPct`: $0\text{–}100\%$ jobb oldalon) rajzolja ki a 30 pontos idősort. A smaragdzöld vonal alatti területet finom áttetsző kitöltés (`rgba(45, 164, 78, 0.14)`) emeli ki, míg a töltöttségi százalékot ciánkék szaggatott vonal (`borderDash: [4, 4]`) jelzi.

![[assets/web_chart1_battery.png]]

**3.4 ábra:** Az `1. Akkumulátor Szint & Feszültség` két-tengelyes Chart.js grafikon interaktív tooltip megjelenítéssel.

#### 2. Diagram: Távolságszenzorok & Bal/Jobb PWM (`sensorPwmChart`)
A robot harci viselkedésének legfontosabb elemző eszköze. A bal tengely a motorok PWM teljesítményét ($0\text{–}280$ skála), a jobb tengely a három érzékelő akadálytávolságát ($0\text{–}100\text{ cm}$) ábrázolja. Így vizuálisan azonnal látható az ok-okozati összefüggés: amikor a szaggatott szenzorgörbék beesnek $15\text{ cm}$ alá, a cián (`Bal PWM`) és narancs (`Jobb PWM`) vonalak felugranak a támadási tartományba ($220\text{–}255$ PWM).

![[assets/web_chart2_sensors_pwm.png]]

**3.5 ábra:** A `2. Távolságszenzorok (S1–S3) & Bal/Jobb PWM` ötcsatornás valós idejű diagram.

#### 3. Diagram: Futam / Session Profil & Teljesítmény Elemzés (`sessionSummaryChart`)
Vegyes típusú (bar + line) diagram, amely a legördülő menü (`#session-chart-source`) választása alapján két módban képes működni:
1. **Legutóbbi Naplók (History):** A legutolsó $25$ adatbázis-bejegyzést jeleníti meg időrendben.
2. **Konkrét Session (Mobil vagy Szimulátor Futam):** A `/api/sessions/{id}/points` végpontról letölti az adott futam legfeljebb $60$ mérési pontját, így visszanézhető a teljes lefutás átlagos PWM terhelése (kék oszlopok), a minimális akadálytávolság (piros vonal) és a feszültség esése (zöld vonal).

![[assets/web_chart3_session_profile.png]]

**3.6 ábra:** A `3. Futam / Session Profil & Teljesítmény Elemzés` kombinált oszlop- és vonaldiagram.

### 3.5. REST API kommunikációs mátrix

A webes kliens az alábbi REST végpontokon keresztül tartja a kapcsolatot a Flask backenddel:

| Metódus | Végpont | Küldött Payload / Paraméter | Webes funkció és DOM hatás |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/telemetry` | `—` | Frissíti a 4 KPI kártyát, az E-STOP riasztási bannert és az 1–2. grafikon gördülő adatait ($500\text{ ms}$-onként). |
| `POST` | `/api/simulator/start` | `—` | Elindítja a szerveroldali szimulátort, és átállítja a vezérlősávot `FUT` állapotba. |
| `POST` | `/api/simulator/stop` | `—` | Leállítja a szimulátort és menti az aktuális munkamenetet az adatbázisba. |
| `POST` | `/api/command` | `{"mode": "MANUAL" \| "AUTO"}` | Üzemmód váltás; azonnali visszajelzés toast üzenetben és `robot_state` szinkronizálás. |
| `POST` | `/api/command` | `{"command": "S"}` | E-STOP vagy riasztás nyugtázás: szimulátor stop + motorok nullázása $0$ PWM-re. |
| `GET` | `/api/history` | `?type=all\|hot\|cold&limit=N` | Betölti a történeti táblázat ($500$) és a Rule Engine hírfolyam ($200$) adatait, újraszámolva a 4 darab History KPI kártyát. |
| `GET` | `/api/sessions` | `—` | Feltölti a 3. grafikon legördülő futamválasztóját (`syncSessionChartSelector`), és táplálja a `Mobil Futamok` szűrőt. |
| `GET` | `/api/sessions/{id}/points` | `sessionId` (URL path) | Lekéri egy kiválasztott futam másodpercre/milliszekundumra bontott pontjait a 3. diagramhoz (`max 60 pont`). |
| `DELETE` | `/api/database/clear` | `—` | Modális megerősítés után kiüríti az összes SQLite táblát és alaphelyzetbe állítja a diagramokat (`resetLiveCharts()`). |
| `GET` | `/api/health` | `—` | A Beállítások fülön ellenőrzi a szerver elérhetőségét és méri a kérés késleltetését (ms). |

> [!tip] Hálózati és adatbázis-védelmi kialakítás
> A kliens párhuzamossági zárakkal (`isFetching`, `isLoadingHistory`, `isClearingDb`) akadályozza meg a hálózati kérések feltorlódását, a lekérdezett `raw_measurement` JSON objektumokat egységesítő rétegen (`mapRawHistoryItem()`) futtatja át, és minden DOM-ba kerülő adatot az `escapeHtml()` segédfüggvénnyel véd az XSS támadások ellen.

---

## 4. Minőségbiztosítás, Tesztelés és Kódellenőrzés

### 4.1. Funkcionális és Integrációs Tesztelési Eredmények

A webes alrendszer működése a futó Python backenddel (`mock_server.py` – `127.0.0.1:8000`) és az Android alkalmazással együtt lett validálva teljes körű manuális és böngészőkonzolos ellenőrzés keretében:

| Teszt ID | Teszteset leírása | Elvárt viselkedés | Eredmény |
| :--- | :--- | :--- | :--- |
| **TC-01** | Szimulátor indítása és 500 ms élő grafikonok ellenőrzése | A `Start` gomb megnyomására mindkét felső grafikon elindul animációs akadás nélkül, a KPI értékek folyamatosan frissülnek. | **PASS** |
| **TC-02** | Hot Path riasztás és banner megjelenés ellenőrzése | Akadály ($\le 5\text{ cm}$) vagy alacsony akku ($\le 6.4\text{ V}$) esetén azonnal megjelenik a vörös banner, a feloldó gomb pedig nyugtázza az állapotot. | **PASS** |
| **TC-03** | E-STOP végrehajtása | A piros **E-STOP** gomb leállítja a szimulátort, $0$ PWM-re nullázza a motorokat és vörös toast értesítést jelenít meg. | **PASS** |
| **TC-04** | Előzmények szűrése és keresés | Az 5 szűrőgomb (`Összes`, `Kiugró Motor`, `Csak Vészleállítások`, `Alacsony Akku`, `Mobil Futamok`) és a szöveges kereső valós időben szűri a táblázatot. | **PASS** |
| **TC-05** | Mobil futam (Session) megjelenítése a 3. grafikonon | A legördülő listából Android futamot választva a 3. diagram sikeresen betölti az adott menet pontjait. | **PASS** |
| **TC-06** | Adatbázis ürítés modállal | A megerősítő ablak elfogadása után az SQLite táblák törlődnek, a grafikonok és táblázatok kiürülnek, és nem maradnak elárvult sorok. | **PASS** |

![[assets/web_history_rule_engine.png]]

**4.1 ábra:** Az *Előzmények & Rule Engine* fül működés közben, több száz aktív Cold/Hot Path rekorddal és valós idejű riasztási hírfolyammal.

### 4.2. Code Review és Refaktorálási Ciklusok

A fejlesztés során három nagy átvizsgálási és javítási ciklus történt, amelyek biztosították a webes kliens hibamentes integrációját:

1. **1. Review ciklus (Elavult komponensek eltávolítása és 3 grafikon bevezetése):**
   * *Hiba:* A korábbi felület csak szöveges sávokat és alapértelmezett HTML CSV letöltő sávot tartalmazott, ami elavulttá vált az adatbázis-alapú központosítással.
   * *Javítás:* A felesleges CSV export eltávolításra került; helyette a 3 szinkronizált Chart.js görbe és a dedikált Rule Engine hírfolyam épült be.
2. **2. Review ciklus (Vészleállítási banner és XSS/JSON kezelés):**
   * *Hiba:* Ha a felhasználó feloldott egy Hot Path figyelmeztetést, a következő 500 ms-os polling ugyanazzal a szerver állapottal újra felugrasztotta a bannert. Emellett egyes korai rekordok eltérő JSON kulcsnevekkel érkeztek.
   * *Javítás:* Bevezetésre került a kliens oldali aláírás-összehasonlítás (`dismissedAlertSignature`), amely megjegyzi a nyugtázott riasztást mindaddig, amíg nem érkezik új hiba. A `mapRawHistoryItem()` normalizáló függvény pedig egységesen feldolgozza a `telemetry_logs` és `safety_events` táblák minden eltérő mezőnevét.
3. **3. Review ciklus (Fájlkonszolidáció a projekt gyökerében):**
   * *Hiba:* A korai fejlesztés alatt több duplikált HTML fájl létezett a `src/web/` mappában.
   * *Javítás:* A duplikációk felszámolásra kerültek; a végleges, egységes webes belépési pont a `TelemetryPlatform/web/index.html` lett, amelyhez a `mock_server.py` gyökér (`/`) és `/web/` útvonalai közvetlenül kapcsolódnak.

---

## 5. Összegzés és Továbbfejlesztési Lehetőségek

### 5.1. Összegzés
A **Sumo Robot Webes Telemetria Dashboard** hatékonyan teljesíti a tervezett követelményeket: zéró külső build-függőséggel, nagy teljesítményű Chart.js grafikonokkal és letisztult sötét felülettel teszi átláthatóvá a mini szumó robot működését. A rendszer kétfázisú időzítéssel ($500\text{ ms}$ élő polling + $2000\text{ ms}$ történeti szinkron) egyszerre képes biztosítani a szinte azonnali reakcióidőt és a több száz soros adatbázis-előzmények kényelmes elemezhetőségét. A **Hot Path** és **Cold Path** események szétválasztása, valamint az Android klienssel való zökkenőmentes együttműködés egyetlen koherens diagnosztikai platformmá fogja össze a projektet.

### 5.2. Jövőbeli fejlesztési irányok
* **Webes D-Pad kézi vezérlő:** A jelenlegi `MANUAL`/`AUTO` és `E-STOP` parancsok kibővítése virtuális iránygombokkal (`F`, `B`, `L`, `R`), hogy böngészőből is közvetlenül vezethető legyen a robot.
* **WebSocket alapú push adatfolyam:** A $500\text{ ms}$-os HTTP polling kiváltása WebSocket (`ws://`) protokollra, ami lehetővé tenné a $20\text{–}50\text{ Hz}$-es ultragyors telemetria rajzolást minimális hálózati terhelés mellett.
* **Két futam összehasonlítása (Overlay Mode):** A `3. Futam Profil` diagram továbbfejlesztése úgy, hogy két különböző Android `Session` feszültséggörbéje vagy PWM profilja egymásra fektetve legyen összehasonlítható.

<div class="page-break" style="page-break-before: always;"></div>

# Átfogó Rendszerszintű Befejezés és Összegzés

Az alábbi zárófejezet foglalja össze a teljes **Mini Sumo Robot** ökoszisztéma – a beágyazott vezérlőfirmware (**Gravitas**), a központi szerver és szabálymotor (**Flask + SQLite3 Backend**), a valós idejű böngészős műszerfal (**Web Dashboard**), valamint a natív mobilkliens (**SumoRoboto Android App**) – közös architektúráját, verifikációs eredményeit és továbbfejlesztési perspektíváit.

## 1. A Teljes Ökoszisztéma Szintézise

A projekt során egy olyan többrétegű, egymásra épülő hardveres és szoftveres ökoszisztéma jött létre, amely a fizikai Mini Sumo Robot autonóm küzdelmétől egészen a felhős/helyi adatbázis-alapú telemetria-elemzésig lefedi a rendszer teljes életciklusát. A fejlesztés egyik legfőbb mérnöki eredménye a **szétcsatolt, mégis koherens alrendszer-architektúra**, amely lehetővé teszi, hogy az egyes komponensek fizikailag csatlakoztatott robot nélkül is egymást támogatva, teljes értékű tesztkörnyezetként működjenek.

```mermaid
flowchart LR
    subgraph Hardware["1. Beágyazott Réteg (Gravitas)"]
        MCU["Arduino Nano (ATmega328P)\nPlatformIO C++ Firmware"]
        Sensors["S1–S3 Analóg Szenzorok\n+ H-Hidas Motor PWM"]
        Sensors <--> MCU
    end

    subgraph Mobile["2. Mobil Réteg (Application / SumoRoboto)"]
        BT["Bluetooth Classic RFCOMM\n& Virtuális Sumo Robot"]
        MobileUI["Jetpack Compose UI\nTelemetryScreen + 60 FPS Arena"]
        Recorder["SessionRecorder\n& 5 Hz Telefonos Generátor"]
        BT --> MobileUI
        Recorder --> MobileUI
    end

    subgraph Backend["3. Központi Backend (TelemetryPlatform/backend)"]
        Flask["Flask 3.1.3 REST API\n(0.0.0.0:8000) + Hibrid Szimulátor"]
        RuleEngine["Adatvezérelt Rule Engine\nevaluate_and_route()"]
        DB[("SQLite3 telemetry.db\nWAL · 5 Tábla · 3 Index")]
        Flask --> RuleEngine --> DB
    end

    subgraph Web["4. Webes Megfigyelőközpont (TelemetryPlatform/web)"]
        Dash["index.html\n500 ms Polling · 3 Chart.js Grafikon"]
        Console["test.html\nFejlesztői Konzol (1000 ms)"]
    end

    MCU -.->|SPP UART| BT
    Recorder -->|POST /api/sessions| Flask
    MobileUI <-->|GET /api/history, /sessions, /health| Flask
    Dash <-->|HTTP / JSON REST| Flask
    Console <-->|HTTP / JSON REST| Flask
```

**1.1 ábra:** A teljes Mini Sumo Robot ökoszisztéma végponttól végpontig tartó felépítése és alrendszerek közötti kapcsolata.

---

## 2. Alrendszerek Összehasonlító Áttekintése

Az alábbi összefoglaló mátrix bemutatja a négy megvalósított réteg fő technológiai választásait, felelősségi körét és a közös rendszerbe illesztett értékeit:

| Alrendszer | Hely a repóban | Technológiai verem | Fő megvalósított képességek |
| :--- | :--- | :--- | :--- |
| **Beágyazott Firmware** | `Gravitas/` | C++ (Arduino Framework), PlatformIO (`nanoatmega328`), `ATmega328P` | Többszörös mintavételezéses digitális szűrés (`SZURES_MERESEK = 5`), 4 állapotú harci állapotgép (`KERESES`, `TAMADAS_ELORE`, `FORDUL_BALRA`, `FORDUL_JOBBRA`), differenciális kétoldali H-hidas PWM vezérlés (`PWMA_PIN`, `PWMB_PIN`). |
| **Telemetria Backend** | `TelemetryPlatform/backend/` | Python 3, Flask `3.1.3`, Flask-CORS `6.0.5`, SQLite3 (`WAL`), `pytest` | 10+ REST API végpont, 5 táblás relációs adatbázis kaszkádolt külső kulcsokkal (`ON DELETE CASCADE`), `system_config`-ból vezérelt **Hot/Cold Path Rule Engine**, 3 állapotú terheléses szimulátor, `ADB Reverse` automata alagút (`scripts/start_server.sh`). |
| **Webes Dashboard** | `TelemetryPlatform/web/` | HTML5, Tailwind CSS (CDN), Chart.js (CDN), ES6+ Vanilla JS | Zero-build egyfájlos műszerfal (`index.html`), $500\text{ ms}$ élő polling + $2000\text{ ms}$ történeti szinkron, 4 KPI kártya, 3 valós idejű/visszajátszó Chart.js diagram, Hot Path riasztási banner nyugtázással, **E-STOP** és diagnosztikai konzol (`test.html`). |
| **Android Alkalmazás** | `Application/` (`Assets/SumoRobot.apk`) | Kotlin `2.2.10`, Jetpack Compose + Material 3, Coroutines, Retrofit 2 + OkHttp 3 | MVVM + UDF architektúra, 4 lépéses Bluetooth/szimulátor csatlakozás, egységes `TelemetryScreen` (10 elemes gördülő naplóablak, helyi időzóna-konverzió, `Felvétel` / `Generál`), natív Canvas többgörbős diagram, 60 FPS `DohyoScreen` minijáték és testreszabható `SettingsScreen`. |

---

## 3. Kulcsfontosságú Mérnöki Eredmények és Szinergiák

A szoftvertervezési folyamat során több olyan rendszerszintű döntés született, amelyek közvetlenül hozzájárultak a végtermék stabilitásához, bemutathatóságához és karbantarthatóságához:

1. **Kettős feldolgozási útvonal (Hot Path vs. Cold Path Architecture):**
   A backend `evaluate_and_route()` szabálymotorja minden beérkező vagy szimulált mérési pontot dinamikusan az SQLite `system_config` táblában tárolt küszöbértékekhez mér. Ez a tiszta felelősségi szétválasztás lehetővé teszi, hogy mind a webes műszerfal (`Rule Engine Biztonsági Napló` + felső vörös banner), mind az Android alkalmazás (`Hot Path` és `Cold Path` szűrő chipek) ugyanazon egyértelmű adatbázis-szerződés alapján kezelje a normál naplókat és a kritikus beavatkozást igénylő riasztásokat.

2. **Fizikai hardver nélküli, többszintű szimulációs lefedettség:**
   * A **Backend oldalon** a `mock_server.py` szálbiztos, háromállapotú szimulátora (`COMBAT_PUSH`, `ROAMING`, `IDLE_SCAN`) terhelési feszültségeséssel (Voltage Sag) táplálja a webes és diagnosztikai nézeteket.
   * A **Mobil oldalon** a `BluetoothManager` virtuális robotja és a `MainViewModel` 5 Hz-es beépített generátora biztosítja, hogy a felhasználó akár egy teljesen önálló Android telefonon is képes legyen `MATCH` és `FREE_ROAM` futamokat előállítani, valós idejű monoton akkumulátor-merüléssel.
   * Az interaktív `DohyoScreen` aréna minijáték `withFrameNanos` alapú 60 FPS-es Canvas fizikával egészíti ki a mobilélményt.

3. **Kereszt-platform adatkonzisztencia és egységes adatátvitel:**
   A fejlesztési és code review ciklusok során az Android DTO osztályok (`SessionUploadDto`, `TelemetryPointDto`), a Flask REST végpontok, az SQLite oszlopok és a webes normalizáló függvény (`mapRawHistoryItem()`) szigorúan összehangolásra kerültek. Ennek eredményeként az Androidról feltöltött futamok azonnali, 1:1 grafikonos visszajátszást kapnak mind a telefon natív Canvas diagramján, mind a böngésző Chart.js elemzőjében (`3. Futam Profil`).

4. **Zéró-súrlódású indítás és hibabiztos hálózatkezelés:**
   A `scripts/start_server.sh` és a `Start_Sumo_Server.command` automatizálja a Python `.venv` környezet aktiválását, a Flask szerver indítását és az $5\text{ másodpercenkénti}$ `adb reverse tcp:8000 tcp:8000` porttovábbítást. Emellett sem a webes kliens (`OFFLINE` állapot + toast + `isFetching` zárak), sem az Android alkalmazás ($4\text{ mp}$-es Retrofit timeout + érthető magyar hibaüzenetek) nem omlik össze szerverkimaradás esetén.

---

## 4. Tervezési Kompromisszumok és Mérnöki Tapasztalatok

A fejlesztési ciklusok és refaktorálások során több tudatos technológiai kompromisszum született a megbízhatóság és az egyszerű üzemeltethetőség érdekében:

* **FastAPI helyett egyszálú-szinkronbarát Flask mag (`mock_server.py`):** A projekt korábbi szakaszában létező FastAPI réteg helyett a rendszer egyetlen, könnyen indítható Flask `3.1.3` szerverben egyesült (`89682e3` konszolidáció). Ez csökkentette a függőségi komplexitást, és megszüntette a párhuzamos backend kódágak közötti eltéréseket.
* **BLE helyett Bluetooth Classic (RFCOMM / SPP):** A Mini Sumo robotokban használt HC-05/HC-06 modulok soros UART interfészét a klasszikus SPP profil közvetlenül, alacsony protokoll-költséggel tudja kiszolgálni, így mind az Android `ProtocolParser`, mind a mikrovezérlő egyszerű szöveges sorokkal kommunikálhat.
* **Hibrid helyi és szerveroldali szimuláció:** Az emulátoros és hálózati korlátok (pl. a telefon virtuális környezetből nem tudja elindítani a gazdagép terminálfolyamatait) miatt az Android alkalmazás önálló, beépített **5 Hz-es telefonos generátort** és **Virtuális Sumo Robotot** kapott, míg a PC-s szerveren futó háromállapotú szimulátor kifejezetten a webes és asztali tesztelést szolgálja.
* **Natív rajzolómotorok harmadik féltől származó nehéz könyvtárak helyett:** Mobilon a 100% Jetpack Compose `Canvas` (`TelemetryLineChart` és a 60 FPS-es `SumoMiniGame`), weben pedig a build-lépés nélküli CDN-es Tailwind + Chart.js biztosította a gyors iterációt és a zökkenőmentes grafikus teljesítményt.

---

## 5. Verifikációs Összesítés és Záró Megállapítások

### 5.1. Alrendszerek ellenőrzési állapota

| Ellenőrzött réteg | Alkalmazott validációs módszer | Megfigyelt eredmény |
| :--- | :--- | :--- |
| **Telemetria Backend** | Automatizált egység- és integrációs tesztcsomag (`TelemetryPlatform/backend/tests/test_mock_server.py` – `pytest`) | **$34/34\text{ teszteset}$ sikeres (`PASS`)** $0.14\text{ mp}$ alatt; ellenőrizve a Rule Engine, `ON DELETE CASCADE`, vegyes időbélyegek és JSON hibakezelés. |
| **Webes Műszerfal & Konzol** | Végponttól végpontig tartó böngészős integrációs tesztek (`TC-01`–`TC-06`) és `test.html` $\leftrightarrow$ `telemetry.db` 1:1 sorösszevetés | Mind a 6 manuális és konzolos teszteset **PASS**; az élő grafikonok, Hot Path banner és modális DB törlés hibamentesen igazolt. |
| **Android Mobil Kliens** | Funkcionális ellenőrzés, Compose teljesítmény-profilozás (60 FPS játék, 10 elemes gördülő napló) és `.apk` csomagolás | Teljes magyar nyelvű felület, működőképes `Assets/SumoRobot.apk` build és validált REST futamfeltöltés/letöltés. |
| **Beágyazott Firmware** | PlatformIO fordítási környezet (`nanoatmega328`) és harci állapotgép-tervezés (`Gravitas/src/main.cpp`) | Fordítható C++ állapotgép, kalibrálható küszöbértékek és H-hidas PWM motorvezérlés. |

### 5.2. Projekt-záró összefoglalás és jövőbeli kilátások

A **Mini Sumo Robot** szoftverprojekt maradéktalanul teljesítette a kitűzött szoftverarchitekturális és funkcionális célokat: egy autonóm harci robot köré egy teljes értékű, ipari tervezési mintákat (MVVM, UDF, Hot/Cold Path adatfeldolgozás, adatvezérelt Rule Engine, WAL-alapú relációs tárolás, natív Canvas és Chart.js vizualizáció) követő diagnosztikai és vezérlő ökoszisztéma épült.

A rendszer moduláris felépítésének köszönhetően a jövőbeli bővítési irányok világosan kijelölhetők a meglévő rétegek áttervezése nélkül:
1. **Fizikai Bluetooth SPP adatkapcsolat végleges bekötése a `Gravitas` firmware és az Android `ProtocolParser` közé:** A `BluetoothManager` oldali text-protokoll (`TEL,...\n`, `M,pwmL,pwmR\n`, `STOP\n`) közvetlen aktiválása egy HC-05/HC-06 UART modullal a fizikai roboton.
2. **Valós idejű WebSocket csatorna bevezetése:** A jelenlegi HTTP polling kiváltása vagy kiegészítése push alapú `ws://` adatfolyammal a nagyobb ($20\text{–}50\text{ Hz}$) grafikonfrissítési frekvencia eléréséhez.
3. **Többszintű `WARNING` riasztások és futam-összehasonlító nézet:** A `system_config` táblában előkészített `BATTERY_WARNING_MIN` ($6.8\text{ V}$) bevonása a Rule Engine döntési fájába, valamint több mentett futam együttes összevetése a webes és mobil grafikonokon.

> [!success] Záró megállapítás
> A **Gravitas**, a **TelemetryPlatform (Backend & Web)** és a **SumoRoboto Android Alkalmazás** együttese egy dokumentált, tesztekkel igazolt, azonnal demonstrálható és továbbfejleszthető mérnöki rendszert alkot, amely biztos alapot nyújt mind a versenyszintű robotépítéshez, mind a további telemetriai kutatómunkához.
