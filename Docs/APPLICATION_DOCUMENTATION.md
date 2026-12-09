# SumoRoboto Android Alkalmazás – Rendszertervezési és Működési Dokumentáció

Jelen dokumentáció a **SumoRoboto** mobilalkalmazás teljes körű, mélyreható szoftver-architekturális, funkcionális és technikai leírását tartalmazza a projekt jelenlegi állapotában. A leírás célja a rendszer indulásától a mobil-backend kommunikációig terjedő teljes folyamat részletes bemutatása, sallangmentes mérnöki megközelítésben.

---

## 1. Bevezetés és Rendszer-áttekintés

### 1.1. A projekt célja és rendeltetése
A **SumoRoboto** alkalmazás egy autonóm és távvezérelhető Mini Sumo Robot dedikált mobil vezérlő, telemetria-megjelenítő és adatelemző kliense. A rendszer feladata:
* Alacsony késleltetésű, valós idejű vezeték nélküli motorvezérlés (Bluetooth SPP alapon).
* A robot érzékelőinek (távolságszenzorok, vonalérzékelők, akkumulátorfeszültség) folyamatos monitorozása.
* A telemetriai adatok munkamenetekbe (Session) rendezése, mentése és feltöltése a központi telemetria backendre (SQLite adatbázisba).
* Az adatok visszakeresése, szűrése (Hot Path riasztások vs. Cold Path naplók) és egyedi fejlesztésű Canvas grafikonokon való ábrázolása.
* Helyi szimulációs tesztkörnyezet biztosítása fizikai robot hiányában.

### 1.2. Főbb technológiai sarokkövek
* **Célplatform:** Android (Minimum SDK: 26 / Android 8.0 Oreo, Target SDK: 37 / Android 15/16).
* **Programozási nyelv:** Kotlin (2.2.x).
* **Felhasználói felület:** 100% Jetpack Compose (Material 3), deklaratív állapotvezérelt UI (XML layoutok nélkül).
* **Architektúra:** MVVM (Model-View-ViewModel) + Unidirectional Data Flow (UDF).
* **Aszinkronitás és állapotkezelés:** Kotlin Coroutines (`Dispatchers.IO`, `Dispatchers.Default`, `Dispatchers.Main`) és reaktív adatfolyamok (`StateFlow`, `SharedFlow`).
* **Hálózati réteg:** Retrofit 2 + Gson Converter + OkHttp 3 Logging Interceptor.
* **Bluetooth keretrendszer:** Android Bluetooth Classic (RFCOMM / SPP), standard Serial Port Profile (UUID: `00001101-0000-1000-8000-00805F9B34FB`).

---

## 2. Projekt Inicializálás és Építési Rendszer (Build System)

### 2.1. Gradle konfiguráció és függőségek
A projekt a modern Gradle Kotlin DSL (`build.gradle.kts`) struktúrát használja Version Catalogs (`libs.versions.toml`) támogatással:

* **Top-level `build.gradle.kts`:**
  * Deklarálja az Android Application Plugint és a Compose Compiler plugint.
* **Modul-szintű `app/build.gradle.kts`:**
  * `namespace`: `com.example.sumoroboto`.
  * `compileSdk`: 37.
  * `defaultConfig`: `minSdk = 26`, `targetSdk = 37`, verziószám: 1.0.
  * `compileOptions`: Java 11 nyelvi kompatibilitás.
  * `buildFeatures { compose = true }`: Natív Jetpack Compose támogatás bekapcsolása.
  * **Alkalmazott könyvtárak:**
    * `androidx.compose.bom`: Verzió-harmonizált Compose függőségkezelés.
    * `androidx.compose.material3`: Material You komponensek, felületek, kártyák és színsémák.
    * `androidx.compose.material.icons.extended`: Teljes vektorikon-készlet.
    * `androidx.lifecycle.viewmodel.compose`: ViewModel életciklus-illesztés Compose fákhoz.
    * `com.squareup.retrofit2:retrofit:2.11.0` & `converter-gson`: REST kliens és JSON szerializáció.
    * `com.squareup.okhttp3:logging-interceptor:4.12.0`: HTTP kérések/válaszok mélyreható naplózása.

### 2.2. Android Manifest és Jogosultságkezelés
Az `AndroidManifest.xml` fájlban szigorúan elkülönülnek a hálózati és a Bluetooth-os jogosultságok:

* **Hálózati jogosultságok (Adatbázis szerver kommunikációhoz):**
  * `android.permission.INTERNET`: HTTP REST végpontok elérése.
  * `android.permission.ACCESS_NETWORK_STATE`: Hálózati elérhetőség ellenőrzése.
  * `android:usesCleartextTraffic="true"`: Lehetővé teszi a fejlesztői környezetben futó, titkosítatlan helyi HTTP végpontok (`http://10.0.2.2:8000`, `http://127.0.0.1:8000`, helyi Wi-Fi) közvetlen elérését.
* **Bluetooth Classic jogosultságok (Örökségi támogatás: Android 11 és régebbi rendszerekhez):**
  * `android.permission.BLUETOOTH` (maxSdkVersion: 30)
  * `android.permission.BLUETOOTH_ADMIN` (maxSdkVersion: 30)
  * `android.permission.ACCESS_FINE_LOCATION` (maxSdkVersion: 30) – régebbi Androidokon kötelező volt a Bluetooth kereséshez.
* **Modern Bluetooth jogosultságok (Android 12+, API 31+):**
  * `android.permission.BLUETOOTH_SCAN`: Eszközök dinamikus felderítéséhez. Beállítva az `android:usesPermissionFlags="neverForLocation"` attribútum, jelezve, hogy az app nem gyűjt fizikai földrajzi pozíciót a keresés során.
  * `android.permission.BLUETOOTH_CONNECT`: SPP socketek megnyitásához és adatfolyamok küldéséhez/fogadásához.
* **Biztonságos fájlmegosztás (`FileProvider`):**
  * `androidx.core.content.FileProvider`: A helyi CSV naplófájlok biztonságos megosztását teszi lehetővé külső alkalmazásokkal (Gmail, Drive) anélkül, hogy veszélyes közvetlen fájl URI-kat kellene exportálni.

---

## 3. Mappa- és Fájlstruktúra Részletes Elemzése

A forráskód a `com.example.sumoroboto` csomagon belül, felelősségi körök szerint szigorúan szeparált csomagokban helyezkedik el:

```text
com.example.sumoroboto
├── MainActivity.kt                      # Egyetlen Activity belépési pont
├── ui/
│   ├── MainViewModel.kt                 # Központi üzleti logika és állapot-orchesztráció
│   ├── MainScreen.kt                    # Fő navigációs váz (TopAppBar, BottomBar, képernyőváltó)
│   ├── navigation/
│   │   ├── AppFlowState.kt              # Fő alkalmazás-folyamat állapotgép (Splash -> Connect -> Main)
│   │   └── ScreenDestination.kt         # Alsó menü képernyő-célállomásai (Controls, Telemetry, Data, Settings)
│   ├── screens/
│   │   ├── SplashScreen.kt              # Indító képernyő animált logóval
│   │   ├── ConnectionScreen.kt          # Bluetooth csatlakozási felület és virtuális robot indító
│   │   ├── ControlScreen.kt             # Kézi távvezérlés (Joystick, PWM skálázás, Vészleállító)
│   │   ├── TelemetryScreen.kt           # Élő akkumulátor és munkamenet-rögzítő felület
│   │   ├── HistoryScreen.kt             # Menetadatok, keresés, Hot/Cold Path szűrés, generálás
│   │   └── SettingsScreen.kt            # Témakezelő, kiemelő szín választó, szerver URL beállítás
│   ├── components/
│   │   ├── VirtualJoystick.kt           # Egyedi Canvas 2D joystick rugó-fizikával
│   │   ├── TopSumoAppBar.kt             # Perzisztens felső állapotsor akkumulátor-kijelzővel
│   │   ├── BatteryWidget.kt             # Akku feszültség- és százalék-megjelenítő widget
│   │   ├── TelemetryLineChart.kt        # 100% Canvas alapú többgörbős telemetria diagram
│   │   ├── DeviceSelectionSheet.kt      # Modális alsó lap az eszközök gyorsváltásához
│   │   ├── RobotNameDialog.kt           # Dialógusablak az első csatlakozáskori névadáshoz
│   │   └── SensorBar.kt                 # Szenzoros távolság sávindikátor
│   └── theme/
│       ├── Color.kt                     # Színkonstansok és 8 db egyedi kiemelő szín
│       ├── Theme.kt                     # Sötét és világos MaterialTheme sémadefiníciók
│       └── Type.kt                      # Tipográfiai stílusok
└── data/
    ├── bluetooth/
    │   ├── BluetoothManager.kt          # Bluetooth Classic hardveres I/O és szimulációs motor
    │   ├── BluetoothConnectionState.kt  # Csatlakozási állapot leíró sealed interface
    │   ├── BluetoothDeviceModel.kt      # Bluetooth eszköz adatmodell (név, MAC, jelerősség)
    │   └── ProtocolParser.kt            # Soros UART szöveges protokoll parszoló és csomagoló
    ├── logging/
    │   ├── SessionRecorder.kt           # Menetrögzítő memóriapuffer és felhő-feltöltő
    │   └── TelemetryCsvLogger.kt        # Helyi RFC-4180 szabványú CSV naplózó
    ├── model/
    │   ├── BatteryState.kt              # Akku állapot, OCV feszültséggörbe és százalékszámítás
    │   ├── RobotMode.kt                 # Működési mód enum (MANUAL, AUTO)
    │   ├── TelemetryData.kt             # Pillanatnyi robot telemetria állapot
    │   └── SessionModels.kt             # DTO modellek a REST API adatcseréhez
    ├── network/
    │   ├── NetworkClient.kt             # OkHttp és Retrofit szinglton kliens URL-váltóval
    │   └── SumoApiService.kt            # Retrofit interfész a backend API hívásokhoz
    └── settings/
        ├── AppSettings.kt               # Beállítások adatmodelljei és konstansai
        └── AppSettingsManager.kt        # SharedPreferences perzisztencia-kezelő
```

---

## 4. Komponensek és Függvények Közötti Kapcsolatok (Architecture & Data Flow)

A rendszer az **Unidirectional Data Flow (UDF)** alapelvet követi: az állapotok lefelé áramlanak a felületek felé, míg az események (felhasználói kattintások, mozdulatok) felfelé haladnak a ViewModel felé.

### 4.1. Rétegek és Felelősségek
1. **Adatforrás Réteg (`data/`):**
   * `BluetoothManager`: Kezeli az Android operációs rendszer Bluetooth rádióját, a háttérszálon futó RFCOMM socket I/O-t, valamint a szimulált robot állapotgépét.
   * `ProtocolParser`: Tiszta függvényekből álló segédosztály. Szöveggé alakítja a motorparancsokat (`M,120,-120\n`), és objektummá alakítja a beérkező telemetriát (`TEL,50,45,0,0,8.2\n`).
   * `SessionRecorder`: Gyűjti az egymást követő mérési pontokat, méri az eltelt időt, majd a leállítás pillanatában egyetlen strukturált `SessionUploadDto` csomagba rendezi őket.
   * `NetworkClient` & `SumoApiService`: Hálózati hívások aszinkron végrehajtása `Dispatchers.IO` környezetben.
   * `AppSettingsManager`: SharedPreferences-be menti és onnan olvassa be az alkalmazás témáját, az egyedi kiemelő színt és a robot nevét.

2. **Üzleti Logika Réteg (`MainViewModel`):**
   * A rendszer központi vezérlője. AndroidViewModel-ként túléli a képernyőelforgatást és a konfigurációs változásokat.
   * Reaktív `StateFlow` objektumok formájában publikálja a teljes UI állapotot.
   * Összeköti a beérkező Bluetooth telemetriai folytonos adatfolyamot a képernyőkkel, a helyi CSV naplózóval és a felhő alapú `SessionRecorder`-rel.
   * Számítja ki a differenciális motorvezérlés PWM értékeit a joystick koordinátái és a beállított sebességkorlát alapján.
   * Vezérli a beépített generátort és szinkronizál a REST szerverrel.

3. **Megjelenítési Réteg (`ui/`):**
   * Csak deklaratív Compose függvényekből áll. Nem tartalmaz sem hálózati, sem Bluetooth logikát.
   * A ViewModel `StateFlow` változóit figyelik (`collectAsState()`), és kizárólag az állapot változásakor rajzolják újra a szükséges komponenseket.

---

## 5. Képernyők, Vezérlők és Felhasználói Felület Részletes Működése

### 5.1. Alkalmazás-szintű Állapotgép (`AppFlowState`)
Az alkalmazás indulásakor egy háromállapotú globális állapotgép határozza meg a látható felületet a `MainActivity`-ben egy `Crossfade` animáción keresztül:
1. `AppFlowState.SPLASH`: Rövid indítóképernyő az alkalmazás logójával és nevével.
2. `AppFlowState.CONNECTION`: Csatlakozási oldal. Ha nincs aktív Bluetooth kapcsolat, ez fogadja a felhasználót.
3. `AppFlowState.MAIN`: A fő alkalmazásfelület a navigációs sávval és a funkcionális lapokkal.

---

### 5.2. Csatlakozási Felület (`ConnectionScreen`)
A robot felderítéséért és a kapcsolódásért felelős.
* **Jogosultság-ellenőrző rendszer:** Induláskor ellenőrzi az operációs rendszer verziójának megfelelő Bluetooth jogosultságokat. Ha hiányoznak, az `ActivityResultContracts.RequestMultiplePermissions()` segítségével felugró ablakban kéri be őket.
* **Eszközlista:**
  * **Virtuális Sumo Robot:** Mindig a lista legelső elemeként jelenik meg egyedi lila/türkiz chip jelöléssel (`00:00:00:00:SUMO`). Erre kattintva a telefon azonnal, fizikai hardver nélkül szimulációs módba lép, lehetővé téve a teljes app funkcióinak tesztelését.
  * **Párosított eszközök (`bondedDevices`):** A telefon rendszerében korábban párosított Bluetooth eszközök listája.
  * **Felfedezett eszközök (`discoveredDevices`):** A levegőben épp sugárzó, aktív eszközök, valós idejű jelerősséggel (RSSI).
* **Gombok és interakciók:**
  * **„Keresés” gomb:** Elindítja a Bluetooth BroadcastReceiver-en alapuló 12 másodperces pásztázási ciklust. A gomb mellett forgó `CircularProgressIndicator` jelzi a folyamatot.
  * **„Connect” gomb:** Megkísérli a csatlakozást az adott MAC című modulhoz. Csatlakozás közben folyamatjelző látható; siker esetén az app automatikusan átvált az `AppFlowState.MAIN` állapotba.

---

### 5.3. Felső Állapotsor (`TopSumoAppBar`)
A főképernyő tetején folyamatosan jelen lévő információs panel:
* **Bal oldal (Robot profil és kapcsolat):**
  * Megjeleníti a robot nevét (amely a beállításokban vagy az első kapcsolódáskor adható meg).
  * Kapcsolati státuszjelző:
    * Piros pulzáló pont: Nincs kapcsolat.
    * Sárga villogó pont: Csatlakozás folyamatban.
    * Zöld stabil pont: Sikeres Bluetooth SPP kapcsolat.
  * A kapcsolati chipre koppintva azonnal felugrik a `DeviceSelectionSheet`, ahol menet közben is lecsatlakozhatunk vagy másik robotra válthatunk.
* **Jobb oldal (Akkumulátor állapot és Vészleállítás):**
  * **Élő Akkumulátor Widget (`BatteryWidget`):** Kijelzi a robot pillanatnyi feszültségét (pl. `8.24V`) és a becsült százalékot (pl. `92%`). Dinamikus akkumulátor ikon jeleníti meg a töltöttséget, amely alacsony feszültség (< 6.8V) esetén azonnal vörösre vált és figyelmeztető feliratot ad.
  * **Vészleállító ikon:** Gyorsleállító gomb a fejlécben.

---

### 5.4. Kézi Távvezérlés (`ControlScreen`)
A robot direkt, emberi irányítására szolgáló felület.
* **Üzemmód-választó chipek:**
  * `MANUAL RC`: Kézi vezérlés. A joystick mozgása közvetlenül hajtja a motorokat.
  * `AUTONOMOUS`: A robot saját belső mikrovezérlős harci logikájára vált (önálló keresés és támadás). Ekkor a joystick parancsok küldése felfüggesztésre kerül.
* **Sebességkorlátozó csúszka (Speed Limiter Slider):**
  * 10% és 100% között állítható csúszka.
  * Feladata, hogy teszteléskor vagy szűk helyen korlátozza a robot maximális kimeneti erejét, megelőzve az ütközéses károkat.
* **Egyedi Virtuális Joystick (`VirtualJoystick`):**
  * Egy 2D-s érintőképernyős vezérlő, amely közvetlenül Canvas-ra van rajzolva.
  * **Fizika:** Rugó-animáció (Spring physics) húzza vissza a kart a középpontba, amint a felhasználó felengedi az ujját.
  * **Holttér (Deadzone):** A középpont körül egy 8%-os holttér van beállítva, így az ujj apró remegése nem okoz motorrángást.
  * **Differenciál-hajtás matematikai leképezése:** A joystick $X$ (vízszintes kanyarodás: $-1.0 .. +1.0$) és $Y$ (függőleges gázadás: $-1.0 .. +1.0$) koordinátáit a ViewModel az alábbi képlettel alakítja át a két független motor PWM jelére:
    $$\text{MaxPWM} = 255 \times \text{SebességLimit}$$
    $$\text{PWM}_{\text{Bal}} = \text{korlát}\left((Y + X) \times \text{MaxPWM}, -255, +255\right)$$
    $$\text{PWM}_{\text{Jobb}} = \text{korlát}\left((Y - X) \times \text{MaxPWM}, -255, +255\right)$$
  * Ez lehetővé teszi az előre-hátra haladást, a helyben megfordulást (ellentétes motorirányok), valamint az ívmenetet.
* **Élő Motor Státuszkártyák:**
  * Külön kártyán mutatja a bal és jobb motor aktuális PWM értékét, a forgás irányát (`FWD` előre, `REV` hátra, `STOP` áll), valamint egy progress bar-on a leadott teljesítményt.
* **Ergonómikus Vészleállító Gomb (Emergency Stop):**
  * Egy feltűnő, nagy méretű vörös gomb a felület alján.
  * Megnyomásakor a joystick azonnal középre ugrik, a belső PWM értékek nullázódnak, és a rendszer kiküldi a hardveres `STOP\n` parancsot a Bluetooth vonalon.

---

### 5.5. Élő Telemetria és Menetrögzítés (`TelemetryScreen`)
A robot érzékelőinek figyelésére és tesztfutamok rögzítésére szolgáló letisztult felület.
* **Akkumulátor Részletező Kártya:**
  * Kijelzi a mért kapocsfeszültséget (`Mért feszültség: 8.24 V`) és a becsült töltöttséget (`Becsült töltöttség: 92%`).
  * Színkódolt töltöttségi sáv: Zöld (>70%), Sárga (30-70%), Vörös (<30%).
  * Explicit figyelmeztetés a kritikus határfeszültségről (6.8V kritikus lekapcsolási feszültség, amely alatt a cellák visszafordíthatatlanul károsodnának).
* **„Adatok” Munkamenet-rögzítő Panel:**
  * **Munkamenet típus választó chipek:**
    * `MATCH`: Versenymenet, harci körülményekkel.
    * `FREE ROAM`: Szabad mozgás, tesztelési körülményekkel.
  * **Jegyzet mező (`OutlinedTextField`):** Tetszőleges leírás adható a futamhoz (pl. „Tapadásteszt új gumikkal”).
  * **„Rögzítés Indítása” gomb:** Aktiválja a `SessionRecorder`-t.
  * **Rögzítés alatti nézet:**
    * Villogó vörös indikátor jelzi a folyamatban lévő adatgyűjtést.
    * Valós idejű mintaszámláló (`142 pont rögzítve`).
    * Eltelt idő kijelző másodperc pontossággal (`00:18`).
    * **„Mentés és Feltöltés” gomb:** Lezárja a futamot, kiszámítja az átlagos és záró feszültséget, majd egyetlen JSON tranzakcióban feltölti a szerverre.
    * **„Megszakítás” gomb:** Törli a felgyűlt puffert feltöltés nélkül.
  * **Visszajelző sáv:** Sikeres mentés esetén kiírja az adatbázis által generált egyedi azonosítót (`Session ID: #8`) és az elmentett pontok számát; hiba esetén érthető magyar instrukciót ad a szerver állapotáról.

---

### 5.6. Munkamenetek és Elemzések (`HistoryScreen`)
A rögzített futamok visszanézésére, szűrésére és mélyreható grafikonos elemzésére szolgáló felület.

* **1. Kategória Szűrő Chipek és Eszköztár:**
  * Vízszintesen görgethető (`horizontalScroll`) gombsor, amely garantálja, hogy kisebb képernyőkön se törjön el a szöveg:
    * `Összes`: Valamennyi esemény és napló időrendben.
    * `Cold Path`: Kizárólag a normál működési állapotok (feszültség, PWM, távolságok szabálysértés nélkül).
    * `Hot Path`: A szabálymotor által detektált kritikus riasztások (ütközésveszély, dohyo vonalátlépés, alacsony feszültség).
    * `Menetek`: Az adatbázisban tárolt lezárt munkamenetek (futamok) listája.
  * **Kereső ikon:** Egy érintésre animáltan lenyitja a keresősávot.
  * **Frissítés ikon:** Kényszerített szinkronizációt indít a szerver felé.

* **2. Lenyíló Keresősáv (`OutlinedTextField`):**
  * Alapértelmezetten rejtve van, hogy ne foglalja a függőleges helyet.
  * Beíráskor azonnal szűri a naplókat szabálynév, üzenet vagy időbélyeg alapján.

* **3. Szimulációs és Generálási Műveletek:**
  * **„Generál” / „STOP” gomb:**
    * A telefon saját belső processzorán futtatja a robot viselkedés-szimulációját (5 Hz-es mintavételezés).
    * Szimulálja a harci érintkezést, a motorok áramfelvételét, az akkumulátor belső ellenállás miatti feszültségesését (IR drop) és merülését.
    * A „STOP” megnyomásakor a telefon automatikusan lezárja a generált menetet, és közvetlenül elküldi a backend adatbázisba új Session-ként.
  * **„Szerver START” / „Szerver STOP” gomb:**
    * Távvezérli a Python backend saját szimulációs motorját (`/api/simulator/start` és `/api/simulator/stop`).
  * **Adatbázis törlése gomb (Szemeteskuka ikon):**
    * Törli a teljes távoli SQLite adatbázis tartalmát (`DELETE /api/database/clear`), lenullázva a számlálókat.

* **4. Visszajelző Státusz Banner:**
  * Színkódolt információs kártya.
  * Ha a szerver fut: kiírja a szinkronizált rekordok és futamok darabszámát (pl. `Szinkronizálva (100 napló, 9 munkamenet)`).
  * Ha a szerver nem elérhető: nem technikai hibaüzenetet (pl. socket timeout) ír ki, hanem felhasználóbarát instrukciót:
    > *„A szerver nem fut a gépen. Indítsd el a gépen a start_server.sh vagy a Start_Sumo_Server.command futtatásával!”*

* **5. Metrika Választó Chipek:**
  * A grafikon alatt közvetlenül kiválasztható, hogy melyik mért fizikai jellemzőt akarjuk megjeleníteni:
    * `Akku`: Akkumulátorfeszültség görbe (VBat).
    * `Távolság`: Bal és jobb oldali infravörös érzékelő távolsága cm-ben.
    * `PWM`: Bal és jobb motor hajtóereje (0..255).

* **6. Munkamenet Elemző Nézet:**
  * A `Menetek` fülön bármelyik korábbi futamra rákattintva az app lekéri az adott menet másodpercre lebontott mérési pontjait (`/api/sessions/{id}/points`), és a felső grafikon átvált az adott menet teljes lefutási görbéjére. Egy „Vissza az élő görbéhez” gombbal bármikor visszatérhetünk.

---

### 5.7. Beállítások Felület (`SettingsScreen`)
A személyre szabásért és rendszerparaméterekért felelős menüpont.
* **Robot Név szerkesztése:** Egyedi név adható a robotnak, amely a fejlécben és a naplókban is megjelenik.
* **Téma Mód Váltó:**
  * `Sötét (Dark)`: Kontrasztos sötétszürke és fekete háttér (#121418), kíméli a kijelzőt és a szemet.
  * `Világos (Light)`: Magas kontrasztú, letisztult világos téma explicit pala-szürke keretekkel a tökéletes olvashatóságért.
  * `Rendszer (Auto)`: Követi a telefon operációs rendszerének beállítását.
* **Kiemelő Színpaletta (Accent Color):**
  * 8 választható alapszín: Ciánkék, Borostyánsárga, Smaragdzöld, Ibolyalila, Rózsaszín, Égkék, Narancs, Lime.
  * A kiválasztott szín azonnal átszínezi a virtuális joystickot, a csúszkákat, a gombokat és az aktív füleket.
* **Telemetria Szerver URL Konfiguráció:**
  * Szabadon szerkeszthető szöveges beviteli mező az IP cím és port megadásához.
  * **Gyorsbeállító chipek egyetlen érintésre:**
    * `10.0.2.2:8000`: Android Emulátor alapértelmezett gazdagép-hurokcíme.
    * `127.0.0.1:8000`: Helyi hurokcím (ADB reverse alagút használata esetén).
    * Helyi hálózati IP címek fizikai telefonos teszteléshez.
* **Rendszer & Hardver Specifikáció Kártya:**
  * Részletes műszaki tájékoztató:
    * Akkumulátor: 8.4V max névleges, 6.8V kritikus lekapcsolás.
    * Bluetooth kommunikáció: SPP szabvány (HC-05 / HC-06).
    * UART sebesség: 115200 baud, 40 Hz vezérlési frekvencia.
    * Biztonsági időzítő (Watchdog): 200 ms (ha a robot 200 ms-ig nem kap parancsot, a motorok automatikusan leállnak).

---

## 6. A Telemetria Grafikon (Canvas Line Chart) Renderelési Motorja

Az alkalmazás nem használ semmilyen nehézkes harmadik féltől származó diagramkönyvtárat (mint az MPAndroidChart), hanem egy **100%-ban natív Jetpack Compose Canvas** renderelő motort valósít meg (`TelemetryLineChart.kt`).

### 6.1. A Canvas Megközelítés Előnyei
* **Hardveres gyorsítás:** Közvetlenül a GPU-n renderel natív Android `DrawScope` hívásokkal.
* **Zéró memóriaszemét (GC pressure):** Nem hoz létre felesleges nézet-objektumokat mintavételenként.
* **Teljes vizuális kontroll:** Egyedi rácsvonalak, színátmenetek és érintéses pontvizsgálat.

### 6.2. Matematikai Koordináta-Leképezés
A beérkező telemetriai pontok listájának $i$-edik eleméhez a motor kiszámítja a képernyő pixelkoordinátáit:

* **Vízszintes pozíció ($X$):**
  A mérési pontok egyenletesen oszlanak el a Canvas szélességében:
  $$X_i = \text{Margó}_{\text{Bal}} + \frac{i}{N - 1} \times \text{RajzterületSzélessége}$$
  ahol $N$ a pontok darabszáma.

* **Függőleges pozíció ($Y$):**
  Az aktuális metrika (pl. feszültség: $6.0\text{ V} .. 8.4\text{ V}$) minimum és maximum értékeihez skálázódik dinamikusan:
  $$Y_i = \text{RajzterületAlja} - \left(\frac{\text{Érték}_i - \text{MinÉrték}}{\text{MaxÉrték} - \text{MinÉrték}}\right) \times \text{RajzterületMagassága}$$
  *(A Canvas koordinátarendszerében a 0 pont a felső él, ezért a kivonás a skála megfordításához szükséges).*

### 6.3. Grafikai Rétegek és Renderelési Sorrend
A diagram kirajzolása több rétegben történik:
1. **Háttér és Rács:**
   * 4 darab vízszintes osztóvonal finom szürke színnel (`alpha = 0.15f`).
   * A vonalak jobb szélén a számértékek szöveges kiírása (pl. `8.4V`, `7.6V`, `6.8V`).
2. **Kritikus Küszöbvonal:**
   * Akkumulátorfeszültség esetén egy szaggatott vörös vonal rajzolódik ki pontosan a kritikus 6.4V-os / 6.8V-os szinten (`PathEffect.dashPathEffect`).
3. **Terület-kitöltő Színátmenet (Gradient Area):**
   * A görbe alatti területet egy függőleges színátmenettel (`Brush.verticalGradient`) tölti ki a rendszer, amely a vonal színéből felülről lefelé haladva teljesen áttetszővé válik.
4. **Fő Vonalgörbe (Line Path):**
   * A pontokat összekötő 2.5 dp vastagságú, simított vonallánc.
   * Távolság és PWM esetén két külön színnel (Bal: Türkiz, Jobb: Narancssárga) egyszerre mindkét csatorna kirajzolásra kerül.
5. **Interaktív Érintésvizsgálat (Touch Scrubbing):**
   * A Canvas figyeli a húzási gesztusokat (`pointerInput { detectDragGestures { ... } }`).
   * Ha a felhasználó végighúzza az ujját a grafikonon:
     * Egy függőleges szaggatott segédvonal jelenik meg az ujj x-pozíciójánál.
     * Az adott pontnál egy világító kör emeli ki a pontos értéket.
     * A fejlécben megjelenik a pontos numerikus érték, az eltelt idő milliszekundumban és a mintavétel sorszáma.

---

## 7. Adatfolyam és Adatbázis Integráció (End-to-End Pipeline)

Az alábbi fejezet bemutatja, hogyan jut el egyetlen fizikai mérési pont a robottól a telefonon át a perzisztens SQL adatbázisig.

### 7.1. 1. Fázis: Szenzoradatok beolvasása és Bluetooth küldés (Robot oldal)
1. Az Arduino Nano mikrovezérlő 25 ms-onként (40 Hz) mintavételezi az analóg feszültségosztót és az infravörös szenzorokat.
2. Összeállítja a tömör, sorvége-jeles szöveges csomagot:
   `TEL,45,48,0,0,8.25\n`
3. A HC-05 modul UART interfészen keresztül kiküldi a rádióhullámokon.

### 7.2. 2. Fázis: Vétel és feldolgozás a telefonon
1. A telefon operációs rendszere fogadja a bájtokat.
2. A `BluetoothManager` háttérszálon futó olvasó ciklusa (`BufferedReader.readLine()`) soronként olvassa be az adatokat, kiküszöbölve a hálózati csomagtöredezettséget.
3. A `ProtocolParser.parseTelemetry` feldolgozza a stringet:
   * Ellenőrzi a `TEL,` fejlécet és a mezők számát (hiba esetén eldobja, megelőzve az app összeomlását).
   * Létrehozza a típusbiztos `TelemetryData` objektumot.
4. A `MainViewModel` fogadja az adatot:
   * Frissíti a felső akku ikont és az élő telemetria kártyákat.
   * Ha aktív futamrögzítés zajlik, átadja a mintát a `SessionRecorder`-nek.

### 7.3. 3. Fázis: Munkamenet-rögzítés (`SessionRecorder`)
1. A mérési pontok bekerülnek a memóriában lévő szinkronizált listába (`pointsBuffer`).
2. Minden ponthoz rögzítésre kerül:
   * Relatív eltelt idő a menet kezdetétől milliszekundumban (`relTimeMs`).
   * Akkumulátorfeszültség (`vbat`).
   * Szenzortávolságok (`distL`, `distR`).
   * Vonalérzékelők bináris állapota (`lineL`, `lineR`).
   * Motorok pillanatnyi vezérlőjele (`pwmL`, `pwmR`).

### 7.4. 4. Fázis: Csomagolás és HTTP REST feltöltés
A felhasználó megnyomja a **„STOP”** vagy **„Mentés és Feltöltés”** gombot:
1. A rendszer összeállítja a `SessionUploadDto` JSON objektumot:
   * Munkamenet típusa (`MATCH` vagy `FREE_ROAM`).
   * Létrehozás ideje ISO 8601 formátumban (pl. `2026-11-22T15:30:00Z`).
   * Teljes futamidő milliszekundumban (`duration_ms`).
   * Kezdő és záró feszültség.
   * Felhasználói jegyzet.
   * A több száz vagy ezer darab egyedi pont tömbje (`points`).
2. A `NetworkClient.api.uploadSession(payload)` meghívja a backend `POST /api/sessions` végpontját.
3. A hálózati kapcsolat 4 másodperces szigorú timeouttal fut; ha a szerver nem érhető el, a telefon nem fagy le, hanem azonnal barátságos tájékoztató üzenetet küld.

### 7.5. 5. Fázis: Backend fogadás, Szabálymotor (Rule Engine) és SQLite mentés
A Python Flask/FastAPI szerver a `mock_server.py`-ban fogadja a HTTP POST kérést:
1. **Adatbázis tranzakció nyitása (`telemetry.db`):**
2. **Futam fejléc mentése:**
   Beszúr egy új sort a `sessions` táblába, amely generál egy egyedi `id`-t (pl. Session #9).
3. **Egyedi mérési pontok mentése:**
   A `telemetry_points` táblába kötegelten (`executemany`) beilleszti az összes pontot a hozzá tartozó `session_id`-val összekapcsolva.
4. **Szabálymotor kiértékelés (Rule Engine Routing):**
   A szerver minden egyes pontot átfuttat a szabálymotoron:
   * **Hot Path (Kritikus biztonsági esemény):**
     * Ha a távolság < 15 cm: `OBSTACLE_COLLISION` riasztás.
     * Ha a vonalszenzor aktív: `LINE_EDGE_CROSSING` riasztás.
     * Ha a feszültség < 6.8 V: `CRITICAL_BATTERY` riasztás.
     * A riasztás azonnal bekerül a `safety_events` táblába.
   * **Cold Path (Normál telemetriai állapotnapló):**
     * Ha nincs szabálysértés, a pont normál ellenőrző naplóként bekerül a `telemetry_logs` táblába.
5. **Válasz küldése a telefonnak:**
   A szerver visszaküldi a sikeres választ: `{"status": "ok", "session_id": 9, "saved_points": 168}`.
6. A telefonon a státuszjelző zöldre vált, és a `fetchHistory()` automatikusan frissíti a helyi listát, így az új futam azonnal megjelenik a `HistoryScreen` táblázatában és kiválaszthatóvá válik a grafikonon.

---

## 8. Hiba- és Szélsőérték-Kezelési Stratégiák

Az alkalmazás kiemelt figyelmet fordít az ipari stabilitásra és a hibatűrésre:
* **Hálózati Kimaradás:** Ha a telemetria szerver nem fut a gépen, az alkalmazás nem dob kezeletlen kivételt (unhandled exception / crash). A Retrofit `IOException` és `SocketTimeoutException` hibáit elkapja, és egyértelmű magyar utasítást ad a szerverindító szkript használatáról.
* **Bluetooth Szakadás:** Ha a robot hardvere kikapcsol vagy hatótávon kívülre kerül, a háttérszál azonnal észleli a socket bontását, leállítja a parancsküldő tickert, a UI-t `Disconnected` állapotba teszi, és nullázza a kimeneteket, megakadályozva, hogy a robot „megfutamodjon”.
* **Feszültség-esés Szűrés:** A beépített generátor és az élő feszültségmérő különbséget tesz a terheletlen feszültség (Open Circuit Voltage) és a motorok hirtelen indulásakor fellépő pillanatnyi terhelési feszültségesés (IR drop) között, elkerülve a téves kritikus akkuriasztásokat.

---

## 9. Összegzés

A SumoRoboto mobilalkalmazás a modern Android szoftverfejlesztési irányelveknek maradéktalanul megfelelő, robusztus és moduláris architektúrát képvisel. A tisztán deklaratív Jetpack Compose UI, a matematikai alapú vezérlési modellek, a natív grafikonrenderelés és a determinisztikus Hot/Cold Path adatbázis-szinkronizáció együttesen biztosítják, hogy a rendszer versenyszituációban és laboratóriumi teszteléskor is megbízható alapot nyújtson a Mini Sumo Robot irányításához és elemzéséhez.
