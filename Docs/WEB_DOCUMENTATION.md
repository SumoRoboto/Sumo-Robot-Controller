---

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
