### 1.3. A technológiai verem választásának indoklása és szerepe

Az alábbi összefoglaló részletezi, hogy az alkalmazás felépítésénél miért az adott technológiákra esett a választás, és konkrétan melyik részrendszer megvalósításáért felelnek.

#### 1. Kotlin (2.2.10)
* **Miért erre esett a választás:** A Kotlin az Android platform elsődleges, hivatalosan támogatott nyelve. A nullbiztonság (`nullable` vs. `non-null` típusok), az adat-osztályok (`data class`), a zárt interfészek (`sealed interface`), valamint a beépített korutinok jelentősen csökkentik a futásidejű hibák (`NullPointerException`) esélyét és a felesleges sablonkód mennyiségét a Java-hoz képest.
* **Mit valósít meg a rendszerben:** Az alkalmazás teljes forráskódja (41 `.kt` fájl) Kotlinban íródott. Típusbiztos modelleket ad a telemetriához (`TelemetryData`, `BatteryState`, `SessionModels`), állapotleírást a Bluetooth kapcsolathoz (`BluetoothConnectionState`), valamint tiszta függvényeket a soros csomagok feldolgozásához (`ProtocolParser`).

#### 2. Android SDK (`minSdk = 26` – `targetSdk = 37`)
* **Miért erre esett a választás:** A 26-os minimum API szint (Android 8.0 Oreo) lefedi az aktív eszközök túlnyomó többségét, miközben natívan támogatja a modern `java.time` időkezelést (`Instant`, `ZoneId`), a megbízható háttér-erőforrás-kezelést és az adaptív alkalmazásikonokat (`mipmap-anydpi-v26`). A `targetSdk = 37` biztosítja a megfelelést a legújabb rendszer- és Bluetooth-jogosultsági előírásoknak.
* **Mit valósít meg a rendszerben:** Biztosítja az `enableEdgeToEdge()` teljes képernyős megjelenítést, az Android 12+ (`API 31+`) helymeghatározástól független `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` jogosultságkezelést, valamint a `java.time` alapú helyi időzónás időbélyeg-formázást a `TelemetryScreen` listájában.

#### 3. Jetpack Compose és Material 3 (Compose BOM `2026.02.01`)
* **Miért erre esett a választás:** A deklaratív UI megközelítés kiváltja a nehézkes XML layout fájlokat és `ViewBinding` rétegeket. A felület automatikusan reagál az állapotváltozásokra, beépítetten támogatja a dinamikus sötét/világos témaváltást (`MaterialTheme`), és a `Canvas` API segítségével külső diagram- vagy játékmotor-könyvtárak nélkül enged egyedi grafikát rajzolni.
* **Mit valósít meg a rendszerben:**
  * A teljes felhasználói felületet (`SplashScreen`, a 4 lépéses `ConnectionScreen`, `TopSumoAppBar`, `TelemetryScreen`, `DohyoScreen`, `SettingsScreen`).
  * A `TelemetryLineChart` natív GPU-gyorsított grafikonmotort és az érintéses értékkiolvasást.
  * A `SumoMiniGame` 60 FPS-es (`withFrameNanos`) Canvas játékmotort.
  * A `ConnectionIllustrations` lebegő logó, pulzáló Bluetooth radar és 3D felkiáltójeles hibaábra vektorrajzait.

#### 4. MVVM architektúra és Reaktív adatfolyam (`StateFlow`, `SharedFlow`)
* **Miért erre esett a választás:** Az *Unidirectional Data Flow* (egyirányú adatáramlás) tisztán szétválasztja a megjelenítést az üzleti logikától. Az `AndroidViewModel` túléli a képernyőelforgatást és a konfigurációváltásokat, míg a `StateFlow` gondoskodik arról, hogy a UI csak a ténylegesen megváltozott adatok esetén rajzolódjon újra.
* **Mit valósít meg a rendszerben:** A `MainViewModel` központosítja az állapotkezelést (`appFlowState`, `telemetry`, `batteryState`, `historyUiState`, `serverHealth`), míg a `BluetoothManager` `SharedFlow`-n keresztül továbbítja a folyamatos telemetriamintákat anélkül, hogy a UI réteg bármilyen hálózati vagy hardveres kódot tartalmazna.

#### 5. Kotlin Coroutines (`Dispatchers.IO`, `Dispatchers.Default`, `Dispatchers.Main`)
* **Miért erre esett a választás:** A Bluetooth socket olvasása, a hálózati REST kérések és a fizikai/harci szimulációs ciklusok blokkoló műveletek, amelyeket szigorúan le kell választani a fő UI szálról, különben az alkalmazás megakadna vagy lefagyna (ANR). A korutinok pehelysúlyúak, strukturált életciklusuk (`viewModelScope`) pedig automatikusan leállítja a háttérfeladatokat az alkalmazás bezárásakor.
* **Mit valósít meg a rendszerben:**
  * `Dispatchers.IO`: RFCOMM Bluetooth socket csatlakozás és soronkénti olvasás (`startReaderLoop`), 40 Hz-es parancsküldő ciklus (`startMotorTicker`), Retrofit HTTP kérések (`uploadSession`, `fetchHistory`, `checkHealth`).
  * `Dispatchers.Default`: Az 5 Hz-es telefonos harci adatgenerátor (`toggleInAppTelemetryGenerator`) és a 25 Hz-es virtuális robot szimuláció (`startSimulationLoop`).
  * `Dispatchers.Main`: Biztonságos UI állapot-visszajelzések a feltöltések lezárása után.

#### 6. Retrofit 2, OkHttp 3 és Gson Converter
* **Miért erre esett a választás:** A Retrofit az iparági szabvány deklaratív REST kliens Androidon: egy egyszerű Kotlin interfészből generálja a hálózati hívásokat, natívan támogatja a `suspend` korutin függvényeket, az OkHttp pedig pontos időkorlát-kezelést (`connectTimeout`, `readTimeout`) és hibakeresési naplózást ad hozzá. A Gson automatikusan képezi le a backend JSON válaszait Kotlin `data class` objektumokra.
* **Mit valósít meg a rendszerben:** A `NetworkClient` és a `SumoApiService` valósítja meg a teljes kommunikációt a Flask backenddel: futamok feltöltése (`POST /api/sessions`), a 10 elemes vagy keresett előzmények lekérése (`GET /api/history`), munkamenet-listák és görbepontok betöltése (`GET /api/sessions`, `GET /api/sessions/{id}/points`), az adatbázis törlése (`DELETE /api/database/clear`), valamint a szerver elérhetőségének tesztelése (`GET /api/health`).

#### 7. Android Bluetooth Classic (RFCOMM / SPP)
* **Miért erre esett a választás:** A Mini Sumo robotokban jellemzően használt HC-05 és HC-06 modulok nem BLE-t, hanem klasszikus Bluetooth *Serial Port Profile* (SPP) szabványt használnak. Ez közvetlen, soros UART-szerű szöveges adatfolyamot biztosít külső protokoll-keretrendszer nélkül, és egyszerűen illeszthető a robot mikrovezérlőjéhez.
* **Mit valósít meg a rendszerben:** A `BluetoothManager` kezeli a közeli eszközök felderítését (`BroadcastReceiver`), az SPP socket (`UUID: 00001101-0000-1000-8000-00805F9B34FB`) megnyitását, a parancsok küldését és a telemetria soronkénti olvasását, kiegészítve a beépített Virtuális Sumo Robot móddal.

#### 8. SharedPreferences (`AppSettingsManager`)
* **Miért erre esett a választás:** Egyszerű kulcs–érték párok (téma, kiemelőszín, robotnév, alapértelmezett nézetek) tárolására a `SharedPreferences` gyors, szinkron/aszinkron betöltést ad teljes adatbázis-réteg (pl. Room) kiépítése nélkül.
* **Mit valósít meg a rendszerben:** Az `AppSettingsManager` tartósan megőrzi a felhasználó testreszabásait (`AppThemeMode`, `AppAccentColor`, robotnév, alapértelmezett grafikon metrika és menetmód), és biztosítja ezek egykattintásos gyári visszaállítását (`resetToDefaults()`).

#### 9. Gradle Kotlin DSL és Version Catalog (`libs.versions.toml`)
* **Miért erre esett a választás:** A típusbiztos Kotlin alapú build szkriptek és a központi `libs.versions.toml` fájl egységesen, átláthatóan kezelik a függőségek és fordítóbővítmények verzióit az egész projektben.
* **Mit valósít meg a rendszerben:** A teljes fordítási, erőforrás-csomagolási, unit-tesztelési (`testDebugUnitTest`) és APK-generálási folyamat automatizálását (`assembleDebug`).
