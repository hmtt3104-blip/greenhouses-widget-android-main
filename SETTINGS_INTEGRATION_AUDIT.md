# SETTINGS INTEGRATION AUDIT

Дата: 2026-09-12, Europe/Kyiv. READ-ONLY перевірка поточного Android source, запущеного Raspberry bridge, живих G1/G2 web UI та відповідних firmware sources.

**Висновок: підключати повний редактор G1 до поточного backend без виправлення контракту небезпечно.** Settings endpoints існують, але bridge використовує застарілу схему G1. З 20 запитаних параметрів G1 він коректно розпізнає лише 7. Повного каналу актуальних settings snapshots через Firebase до Android немає. G2 має іншу, сумісну з bridge схему запису, але також не має цього каналу читання.

Код, конфігурації, Firebase та контролери не змінювалися. Не виконувалися build/install, commit/push, POST налаштувань/команд, перезапуски чи прошивання. Єдиний створений файл — цей звіт. Наявні dirty changes залишені без змін.

## 1. Перевірений production chain

1. Android: `redesign/blue-cyan-ui`, HEAD `c60a5e12d518c44d8feacb891308988e4d075be6`, з наявними локальними UI-змінами. Аудит стосується поточного source, а не заново атестованого APK на телефоні.
2. `MainActivity.kt:1457`: команди цілей `g1*` / `g2*` ідуть виключно через `FirebaseG2CommandRepository`. Без Firebase вони завершуються локальною помилкою; LAN/Telegram fallback для цих цілей не застосовується.
3. RTDB: `https://greenhouse-2-cloud-fbf68-default-rtdb.europe-west1.firebasedatabase.app`.
   - Читання telemetry: `greenhouses/g1/state`, `greenhouses/g2/state`.
   - Черги: `greenhouses/{g1,g2}/commands/pending/{command_id}`; результати: `commands/history`.
4. Живі GET RTDB `state.json` дали `source=raspberry_greenhouse_bridge` та router URLs:
   - **G1: `http://192.168.0.109`**.
   - **G2: `http://192.168.0.23`**.
5. Raspberry `192.168.0.50`, host `Fenchakvv`: user service `greenhouse-bridge.service` active/running; `ExecStart=/home/fenchakvv/greenhouses-telegram-bridge/raspberry/run_bridge.sh`; робоча директорія `/home/fenchakvv/greenhouses-telegram-bridge/raspberry`; запускається `.venv/bin/python -m greenhouse_bridge`. Перевірено саме файли цього deployment, не стару локальну копію control-suite.
6. `controller_http.py:328` і `device_config_http.py:54` вибирають `state_store.g1/g2.router_url` перед fallback URL. Живі ESP GET `/` і `/status` підтверджують ці вузли та відповідні дані.

**Окремий ризик адресації:** у deployment `.env` залишилися fallback G1 `http://192.168.0.48`, G2 `http://192.168.0.20`. Зараз актуальні router URLs перекривають їх. До settings writes потрібно визначити безпечну поведінку при відсутньому/застарілому router URL, щоб не потрапити на інший ESP. `.env` не редагувався; застарілі вузли не опитувалися.

## 2. Production source і межі підтвердження

### G1 — Waveshare ESP32-S3 Relay-6CH

Визначена актуальна production-лінія:

`C:\Users\V\Documents\Codex\github\hmtt3104-blip\greenhouse-nova-dualzone-waveshare-s3-relay6ch\greenhouse-nova-dualzone-waveshare-s3-relay6ch.ino`

Позначення нижче: **S1** — цей source; **L1** — живий G1 `/` та `/status`.

Докази прив'язки, незалежні від timestamps файлів:

- Ланцюжок Android → активний bridge → живий G1 `192.168.0.109`.
- `WAVESHARE_S3_ACTIVE_STATUS.md` і README прямо визначають цю плату/IP як active/current, а старий ESP32 `.48` — як окремий spare.
- Історичний Codex log `C:\Users\V\.codex\sessions\2026\06\21\rollout-2026-06-21T21-31-12-019eeb73-7405-7e73-8776-b2886eaf0eb1.jsonl`: рядок 488 містить upload саме цього проєкту на COM11 з FQBN `esp32:esp32:esp32s3`; рядок 489 — успішний результат `Hash of data verified`, ESP32-S3 і MAC `b8:f8:62:d0:97:cc`. Це історичний запис, а не виконана під час аудиту дія.
- Поточна LAN neighbor table пов'язує `192.168.0.109` з тим самим MAC `B8-F8-62-D0-97-CC`.
- У живому web UI збігаються scopes `z1`, `z2`, `global`, `serviceMotor`, усі назви settings fields та одиниці; у `/status` — характерні `z1ActiveCmd`, `z1TimerMs`, `z1RemainingMs`, аналогічні Z2, `cfgMoveMs`, `cfgFullTravelMs`. Ці структури реалізовані в S1.
- Git HEAD: `ae4b001d4d0aa30980667e48051142f2236e3930`; committed .ino blob: `3d1bfd3ad62f9dc3bbaeb396b7884e8b65e77d1b`.
- Поточний .ino dirty: лише два видалення перевірки `!z.calibrated` у `updateAutoConfirmCounters` / `updateZone` (рядки 1348, 1422). Settings structures, defaults, read/write handlers та persistence цим diff не змінені.
- SHA-256 поточного прочитаного .ino: `36fe92354d282168734e6e101ab9da92e6f73d838d509b4ffa792e04acd7753e`.

**Рівень підтвердження:** HIGH для production-лінії та settings-контракту; точний hash поточного встановленого binary/revision не атестований. Живі перевірені endpoints не віддають унікальний build hash; немає доказу, чи дві локальні calibration-зміни ввійшли у встановлену прошивку. Історичний upload не доводить відсутність пізніших перепрошивань. Старі/test/spare sources не приймалися за production лише за назвою. Зокрема, legacy рядок `FW_VERSION=greenhouse_vents_clean_test-wifi-v3` усередині S1 сам по собі не є доказом версії.

### G2 — single-zone web-only

**S2**:
`C:\Users\V\Documents\Codex\github\hmtt3104-blip\greenhouse_2_web_only\greenhouse_2_web_only.ino`.

HEAD `4929c67dd396fbf566f41b8d14d7757cd35f6d9b`, working tree clean. SHA-256 .ino: `84bdd865261c374aef1c0c87f444bcea2a93555f418be7960c65b9d2df04b485`.

**L2** — живий `http://192.168.0.23/`: title `Теплиця 2 ESP32`, version label `greenhouse_2_web_only`; 10 settings fields і `/status` schema збігаються з S2. Це підтверджує API-family, але не є binary hash attestation. Source-level validation/persistence нижче відокремлені від live read evidence; запис і reboot не тестувалися.

## 3. Як web UI читає і записує settings

### G1

- **Повне читання:** `GET http://192.168.0.109/`, `200 text/html`. ESP генерує форми з поточних `zoneConfigs[0]`, `zoneConfigs[1]`, `cfg`. Значення містяться в `input[name=FIELD].value`, boolean — у selected `option` відповідного `select`.
- **Запис:** `POST http://192.168.0.109/config`, `Content-Type: application/x-www-form-urlencoded`; потрібний `scope=z1`, `z2`, `global` або `serviceMotor`. Це **не JSON API**. Приклад назв form fields наведений у таблиці, жодного POST під час аудиту не виконано.
- G1 web JS перехоплює submit, формує `URLSearchParams(new FormData(form))`, виконує `fetch(form.action, {method:'POST', ...})`; після цього опитує `/status` і `/events.txt`. Періодичний `/status` не є повним settings snapshot і не переписує всі значення редактора.
- Source handler повертає **303, `Location: /`, порожнє text/plain тіло**. Окремих JSON response fields для записаних параметрів немає. Потрібен повторний GET `/` і порівняння effective values.
- `GET /status` додатково має лише частину системних налаштувань: `cfgMoveMs`, `cfgPauseMs`, `cfgSwitchMs`, `cfgExtraCloseMs`, `cfgFullTravelMs` — **числа в мілісекундах**. Решта запитаних параметрів читається з HTML, не з JSON telemetry.
- HTTP form fields з суфіксом `Ms` передають **секунди**: HTML ділить внутрішнє значення на 1000; `secondsArgToMs` множить отримані секунди на 1000. Наприклад, live `moveMs=5.0` у формі відповідає `cfgMoveMs=5000` у `/status`. Не робити подвійне перетворення.

### G2

- Читання: `GET http://192.168.0.23/`, `200 text/html`; одна settings-форма без `scope`, values із `cfg`.
- Запис: звичайний submit `POST http://192.168.0.23/config`, `application/x-www-form-urlencoded`; відповідь **303 → `/`**, без JSON settings object.
- Poll `/status` оновлює telemetry, не повний config. `level` / `close` — поточні розраховані пороги, не заміна `tempOpen` / `hystClose` / повного набору settings.
- Таймери у HTTP/HTML — секунди, у `cfg` та NVS — мілісекунди.

## 4. Зберігання, validation, defaults

**G1 / S1:** `zoneConfigs[2]` і `cfg` — RAM (структури: рядки 173–195; 264–283). `handleConfigRoute:2687` змінює їх без NVS save/load. `Preferences eventPrefs`, namespace `ghvlog`, зберігає журнал, **не кліматичні налаштування**. Отже, за встановленою source-лінією зміни config не мають збереження між reboot; hardware reboot для перевірки не виконувався. Напис «збережено» в UI не означає flash persistence.

**G2 / S2:** `cfg` у RAM + `Preferences`, NVS namespace **`vents`**. `loadSettings:850`, `saveConfig:872`; після успішної validation handler записує NVS. Ключі NVS вказані у таблиці.

У колонці Range/default: **D** — firmware-source default, **L** — live value, прочитаний 2026-09-12. D не видається за поточне налаштування. Обмеження — поведінка прочитаних handlers, не перевірка через пробні записи. HTML задає `step`, але не `min/max`. `step=0.1` не означає повноцінну серверну validation.

Позначення read sources у таблиці:

- **H1.z1 / H1.z2 / H1.global / H1.serviceMotor** — form відповідного scope у `GET http://192.168.0.109/`.
- **H2** — settings form у `GET http://192.168.0.23/`.
- **Z1 / Z2** — `zoneConfigs[0]` / `[1]` у S1; **C1 / C2** — `cfg` у S1 / S2.
- У колонці Field ім'я після `scope` — **request form field**; **response read field** — HTML `input`/`select` з тим самим `name` у відповідній формі. Додаткові JSON response fields явно зазначені у Read source. У POST response settings fields немає.
- **YES L1/S1, YES L2/S2** означає поле/форму на живому ESP плюс відповідний source handler; не означає виконаний write test чи атестацію всього binary. Storage/default/range — source-level evidence з межами розділу 2.

## 5. Таблиця параметрів

| Node | Group | Parameter | Read source | Write endpoint | Method | Field | Unit | Range/default | Confirmed |
|---|---|---|---|---|---|---|---|---|---|
| G1 | Zone1 | Start temperature | H1.z1 ← RAM Z1.openStartTemp | http://192.168.0.109/config | POST form | scope=z1; openStartTemp | °C | Явних min/max немає; D=23; L=20 | YES L1/S1 |
| G1 | Zone1 | Temperature step | H1.z1 ← RAM Z1.tempStep | http://192.168.0.109/config | POST form | scope=z1; tempStep | °C | Clamp ≥0.1; верхньої межі немає; D=0.5; L=0.5 | YES L1/S1 |
| G1 | Zone1 | Close hysteresis | H1.z1 ← RAM Z1.closeHysteresis | http://192.168.0.109/config | POST form | scope=z1; closeHysteresis | °C | Clamp ≥0.1; верхньої межі немає; D=2; L=2 | YES L1/S1 |
| G1 | Zone1 | Max temperature | H1.z1 ← RAM Z1.maxTemp | http://192.168.0.109/config | POST form | scope=z1; maxTemp | °C | При поданні поля clamp ≥openStartTemp; D=26; L=32 | YES L1/S1 |
| G1 | Zone2 | Start temperature | H1.z2 ← RAM Z2.openStartTemp | http://192.168.0.109/config | POST form | scope=z2; openStartTemp | °C | Явних min/max немає; D=23; L=20 | YES L1/S1 |
| G1 | Zone2 | Temperature step | H1.z2 ← RAM Z2.tempStep | http://192.168.0.109/config | POST form | scope=z2; tempStep | °C | Clamp ≥0.1; верхньої межі немає; D=0.5; L=0.5 | YES L1/S1 |
| G1 | Zone2 | Close hysteresis | H1.z2 ← RAM Z2.closeHysteresis | http://192.168.0.109/config | POST form | scope=z2; closeHysteresis | °C | Clamp ≥0.1; верхньої межі немає; D=2; L=2 | YES L1/S1 |
| G1 | Zone2 | Max temperature | H1.z2 ← RAM Z2.maxTemp | http://192.168.0.109/config | POST form | scope=z2; maxTemp | °C | При поданні поля clamp ≥openStartTemp; D=26; L=32 | YES L1/S1 |
| G1 | System | Sensor poll | H1.global ← RAM C1.dhtReadMs | http://192.168.0.109/config | POST form | scope=global; dhtReadMs | HTTP с; RAM мс | Clamp ≥1.5 с; T1; D=2.5; L=2.5 | YES L1/S1 |
| G1 | System | Step time | H1.global ← RAM C1.moveMs; GET /status: cfgMoveMs (мс) | http://192.168.0.109/config | POST form | scope=global; moveMs | HTTP с; RAM/JSON мс | Clamp ≥0.5 с; T1; D=2; L=5 | YES L1/S1 |
| G1 | System | Pause between steps | H1.global ← RAM C1.pauseMs; GET /status: cfgPauseMs (мс) | http://192.168.0.109/config | POST form | scope=global; pauseMs | HTTP с; RAM/JSON мс | T1, додаткового додатного мінімуму немає; D=10; L=10 | YES L1/S1 |
| G1 | System | Initial close | H1.global ← RAM C1.startupCloseMs | http://192.168.0.109/config | POST form | scope=global; startupCloseMs | HTTP с; RAM мс | T1, додаткового додатного мінімуму немає; D=10; L=10 | YES L1/S1 |
| G1 | System | Direction pause | H1.global ← RAM C1.switchMs; GET /status: cfgSwitchMs (мс) | http://192.168.0.109/config | POST form | scope=global; switchMs | HTTP с; RAM/JSON мс | T1, додаткового додатного мінімуму немає; D=1; L=1 | YES L1/S1 |
| G1 | System | Tighten time | H1.global ← RAM C1.extraCloseMs; GET /status: cfgExtraCloseMs (мс) | http://192.168.0.109/config | POST form | scope=global; extraCloseMs | HTTP с; RAM/JSON мс | T1, додаткового додатного мінімуму немає; D=5; L=60 | YES L1/S1 |
| G1 | System | Full manual travel time | H1.global ← RAM C1.fullTravelMs; GET /status: cfgFullTravelMs (мс) | http://192.168.0.109/config | POST form | scope=global; fullTravelMs | HTTP с; RAM/JSON мс | Clamp ≥поточний moveMs; T1; D=120; L=120 | YES L1/S1 |
| G1 | Wind | Control enabled | H1.global ← RAM C1.enableWindAlarm | http://192.168.0.109/config | POST form | scope=global; enableWindAlarm | boolean 0/1 | B1; D=false; L=false | API YES L1/S1; hardware disabled S1 |
| G1 | Wind | Threshold | H1.global ← RAM C1.windAlarmThreshold | http://192.168.0.109/config | POST form | scope=global; windAlarmThreshold | raw ADC, НЕ м/с | Integer clamp ≥0; верхній clamp відсутній; D=3000; L=3000 | API YES L1/S1; hardware disabled S1 |
| G1 | Rain | Control enabled | H1.global ← RAM C1.enableRainAlarm | http://192.168.0.109/config | POST form | scope=global; enableRainAlarm | boolean 0/1 | B1; D=false; L=false | API YES L1/S1; hardware disabled S1 |
| G1 | Rain | Threshold | H1.global ← RAM C1.rainAlarmThreshold | http://192.168.0.109/config | POST form | scope=global; rainAlarmThreshold | raw ADC, НЕ % | Integer clamp ≥0; верхній clamp відсутній; D=3000; L=3000 | API YES L1/S1; hardware disabled S1 |
| G1 | Water | Control enabled | H1.global ← RAM C1.enableWaterMonitor | http://192.168.0.109/config | POST form | scope=global; enableWaterMonitor | boolean 0/1 | B1; D=false; L=false | API YES L1/S1; hardware disabled S1 |
| G1 | Service/shade, додатково | Service motor duration | H1.serviceMotor ← RAM C1.serviceMotorMs | http://192.168.0.109/config | POST form | scope=serviceMotor; serviceMotorMs | HTTP с; RAM мс | Clamp ≥0.5 с; T1; D=120; L=120 | YES L1/S1 |
| G2 | Zone | Start temperature | H2 ← RAM C2.tempOpen; NVS vents/topen | http://192.168.0.23/config | POST form | tempOpen; без scope | °C | Явних абсолютних min/max немає; maxTempCap ≥tempOpen; D=23; L=25 | YES L2/S2 |
| G2 | Zone | Temperature step | H2 ← RAM C2.tempStep; NVS vents/tstep | http://192.168.0.23/config | POST form | tempStep | °C | >0, інакше відхилення всього candidate; D=0.5; L=0.5 | YES L2/S2 |
| G2 | Zone | Close hysteresis | H2 ← RAM C2.hystClose; NVS vents/hyst | http://192.168.0.23/config | POST form | hystClose | °C | >0; D=2; L=4 | YES L2/S2 |
| G2 | Zone | Max temperature | H2 ← RAM C2.maxTempCap; NVS vents/tcap | http://192.168.0.23/config | POST form | maxTempCap | °C | ≥tempOpen, інакше відхилення; D=26; L=30 | YES L2/S2 |
| G2 | System | Sensor poll | H2 ← RAM C2.sensorMs; NVS vents/sensms | http://192.168.0.23/config | POST form | sensorMs | HTTP с; RAM/NVS мс | ≥1.5 с; T2; D=2; L=2 | YES L2/S2 |
| G2 | System | Step time | H2 ← RAM C2.moveMs; NVS vents/movems | http://192.168.0.23/config | POST form | moveMs | HTTP с; RAM/NVS мс | Після T2 >0 мс; D=2; L=10 | YES L2/S2 |
| G2 | System | Pause between steps | H2 ← RAM C2.pauseMs; NVS vents/pausems | http://192.168.0.23/config | POST form | pauseMs | HTTP с; RAM/NVS мс | Після T2 >0 мс; D=10; L=10 | YES L2/S2 |
| G2 | System | Initial close | H2 ← RAM C2.initCloseMs; NVS vents/initms | http://192.168.0.23/config | POST form | initCloseMs | HTTP с; RAM/NVS мс | 0 допускається validation; T2; D=10; L=10 | YES L2/S2 |
| G2 | System | Direction pause | H2 ← RAM C2.switchMs; NVS vents/swms | http://192.168.0.23/config | POST form | switchMs | HTTP с; RAM/NVS мс | Після T2 >0 мс; D=1; L=1 | YES L2/S2 |
| G2 | System | Tighten time | H2 ← RAM C2.extraCloseMs; NVS vents/xclose | http://192.168.0.23/config | POST form | extraCloseMs | HTTP с; RAM/NVS мс | Після T2 >0 мс; D=30; L=140 | YES L2/S2 |

**T1:** S1 `secondsArgToMs:2663` повертає попереднє значення для порожнього вводу або `seconds <= 0`, інакше перетворює `seconds*1000` на `unsigned long`. Тобто `0` не обнуляє таймер, попри `max(0UL, ...)` у частині handler. Верхніх меж, повної numeric/finite validation немає; дуже малі додатні числа можуть усіктися до 0 мс. Не трактувати це як рекомендований безпечний діапазон.

**T2:** S2 `secondsArgToMs:231` повертає 0 для `seconds <= 0`, інакше округлює `seconds*1000 + 0.5` до `unsigned long`; потім працює `validateConfig:788`. Верхні межі явно не визначені. `moveMs >= pauseMs` і `tempStep > hystClose` — лише попередження у diagnostic mode, не заборона збереження.

**B1:** S1 true тільки для рядків `1`, `true`, `on`; інші передані значення — false. Web UI використовує `1` / `0`. Непередане поле залишає поточне значення.

### Апаратне обмеження wind/rain/water

S1: `ANALOG_SENSOR_PINS_CONFIRMED=0` (рядок 30). У `updateAnalogSensors:1538` примусово встановлюються `windRaw=0`, `rainRaw=0`, `waterState=HIGH`, `waterLow=false`, після чого виконується return **до** читання GPIO і перевірки alarm thresholds. Живий `/status` показує ті самі raw values; web controls зараз disabled=false за значенням enable-полів, тобто контроль вимкнений.

Отже, settings fields існують і можуть бути змінені програмно, але **реальний захист від вітру/дощу та контроль води не підтверджені як працездатні на цій платі; у S1 апаратна гілка вимкнена**. Зміна enable через Android не увімкне скомпільовану поза виконанням гілку. Не показувати її як гарантовано активний захист. GPIO34/35/27 у S1 — непідтверджені legacy placeholders. Пороги не можна просто перейменувати з ADC у м/с/% або конвертувати без апаратного контракту/калібрування.

`waterLowActiveState` є внутрішнім полем S1 (default LOW), але редагованого поля `/config` для нього немає. Окремих open/close durations штори теж немає: S1 надає один `serviceMotorMs`; не плутати його з `fullTravelMs` фрамуг.

## 6. Що вже є і чого немає у bridge/Firebase/Android

### Наявний канал запису — PARTIAL

- Android створює Firebase command із `target`, `action=update_config`, `params`; для зон це `g1.zone1` / `g1.zone2`, для system — `g1.system`, для service — `g1.service_motor`, для G2 — `g2`.
- Активний bridge: `CommandGuard` дозволяє ці target/action; `main.py:454` пропускає `params` у `CommandRequest`; `controller_http.py:341` формує POST `/config`, додає scope і фільтрує поля whitelist. Boolean серіалізується як `1` / `0`.
- Firebase worker реально запущений у service; write path підтверджений source inspection, **не пробним записом або перевіркою Android write permissions**.
- **Для G1 whitelist і parser застарілі.** Збігаються лише `tempStep` для двох зон та `moveMs`, `pauseMs`, `switchMs`, `extraCloseMs`, `fullTravelMs` — 7/20. `serviceMotorMs` також збігається, але це окремий 21-й додатковий параметр.

| Семантика G1 | Поточний Android/bridge key | Реальний G1 web field | Наслідок |
|---|---|---|---|
| Start temp, обидві зони | tempOpen | openStartTemp | Читання null; старий запис ESP ігнорує |
| Hysteresis, обидві зони | hystClose | closeHysteresis | Читання null; старий запис ESP ігнорує |
| Max temp, обидві зони | maxTempCap | maxTemp | Читання null; старий запис ESP ігнорує |
| Sensor poll | sensorMs | dhtReadMs | Читання null; старий запис ESP ігнорує |
| Initial close | initCloseMs | startupCloseMs | Читання null; старий запис ESP ігнорує |
| Wind enable | enableWind | enableWindAlarm | Читання null; старий запис ESP ігнорує |
| Wind threshold | windAlarmMps | windAlarmThreshold | Інший key і несумісна одиниця: ADC замість м/с |
| Rain enable | enableRain | enableRainAlarm | Читання null; старий запис ESP ігнорує |
| Rain threshold | rainAlarmPct | rainAlarmThreshold | Інший key і несумісна одиниця: ADC замість % |
| Water enable | enableWater | enableWaterMonitor | Читання null; старий запис ESP ігнорує |

Просто надіслати нові правильні G1 names з Android недостатньо: нинішній `controller_http` whitelist відкине їх. Якщо залишаться тільки відкинуті поля, bridge поверне `No supported config params`; якщо є інші дозволені поля, можливе часткове застосування.

**Перевірка реальним parser без запису:** на Raspberry запущено тільки `python -B` з імпортом `DeviceConfigHttpClient`, GET двох web roots та чистими `_extract_forms` / `_parse_*`. Service не змінювався і не перезапускався; controller dispatch / Telegram send / Firebase write не викликалися.

Результат для кожної G1 zone: `temp_open=None, temp_step=0.5, hyst_close=None, max_temp_cap=None`. Для G1 system: `sensor_sec=None, init_close_sec=None`, усі п'ять wind/rain/water полів `None`; інші п'ять таймерів розпізнані. G2: усі 10 names/values розпізнані.

### Канал читання settings — legacy, не Firebase live

- `DeviceConfigHttpClient` читає settings через HTML scraping. `_FORM_RE` очікує конкретний запис форми `method='POST' ... action='/config'`; `_INPUT_RE`/`_SELECT_RE` парсять values. Поточна HTML-форма підходить, але для G1 parser шукає неправильні names.
- `main.py:785` формує `config_snapshot` із legacy JSON keys і **відправляє його лише в Telegram** через `self.telegram.send_packet(packet)`.
- Після Firebase `update_config` цей самий Telegram snapshot викликається в `main.py:411`, **не публікується в RTDB**.
- `bridge / refresh_configs` існує як legacy direct/Telegram command. Firebase builder `main.py:480` дозволяє лише target prefixes `g1` / `g2`; тому перенести `target=bridge, action=refresh_configs` в нинішню Firebase queue без backend change не можна.
- `firebase_sync.py:67–78` створює references тільки для state / pending / history. Публікація state (`:92–148`) записує telemetry, не `DeviceConfigSnapshot`. Поточні live G1/G2 state JSON не містять повного config.
- Android `FirebaseG2Repository` читає telemetry state; config listener/repository до RTDB немає. `BridgePacketIngestor.kt` приймає `config_snapshot` через імпорт bridge packet; `BridgeStore.kt:40–58` зберігає його у SharedPreferences `greenhouses_widget`, keys `bridge_config_json`, `bridge_config_source`, `bridge_config_updated_at`.
- `MainActivity.kt:397,418,985` бере config із цього кешу, а без нього — Android DEFAULT. `ConfigJson.kt` також підставляє defaults за відсутніх/null значень. Тому UI може показати правдоподібні, але **не прочитані з ESP** значення. Наприклад, live G1 start=20/max=32, Android fallback start=23/max=26.
- `*Ms` у legacy config_snapshot фактично містять секунди. Це узгоджується з HTML, але відрізняється від мілісекунд у `/status.cfg*Ms`; назви полів не можна використовувати як єдине джерело одиниць.
- Спроба read-only RTDB `greenhouses/{g1,g2}.json?shallow=true` отримала Permission denied. Тому не стверджується, що в усьому Firebase взагалі немає будь-яких інших вузлів settings. Висновок стосується підтвердженого активного bridge + поточного Android, які такого каналу не публікують/не читають. Security Rules/write permissions цим аудитом не атестовані.

**Прямий висновок:** через поточний production backend Android не може автоматично читати повний актуальний G1/G2 settings snapshot; для G1 також не може коректно записувати весь набір параметрів. Для G2 структура запису вже сумісна, але свіжість вихідних значень та read-back confirmation не забезпечені.

### Успішний HTTP статус ≠ застосований config

- `controller_http.py:147–156` приймає redirect 303 за success.
- `main.py:389–409` після HTTP success ставить `esp_ack`, потім `done` **до** читання settings; немає порівняння requested/effective values. Текст результату навіть для config залишається про `/control` та рух.
- S1 повертає redirect і для невідомого scope, а невідомі поля ігнорує. Отже, старі G1 names можуть дати `done` без потрібного запису.
- S2 повертає такий самий redirect і коли validation відхилила весь candidate. Отже, `done` не доводить успішний запис G2 також.
- У S1 зміна zone config перераховує target step; в Auto це може вплинути на наступний рух. У S2 успішний settings save викликає `motorStop()`, переводить стан у PAUSE і синхронізує levels (`S2:1354–1360`). Це не безпечна фоновa autosave-операція: майбутній UI має враховувати наявну поведінку.

## 7. G2 — коротке порівняння

Settings API є: один `POST /config` без scope, чотири температурні параметри + шість системних таймерів. Назви відповідають поточним Android/bridge whitelist та parser.

Схема **не така сама, як G1**: одна зона; `tempOpen/hystClose/maxTempCap/sensorMs/initCloseMs` замість G1 names; validation через candidate з відхиленням цілого набору, NVS persistence, мотор зупиняється після успішного save. У перевіреному G2 API немає окремих `fullTravelMs`, wind/rain/water controls чи service/shade settings. Не копіювати G1 system form на G2 як тотожну.

## 8. Source references для повторної перевірки

Android path prefix: `app/src/main/java/ua/codex/greenhouseswidget/` у цьому проєкті.

- `MainActivity.kt:1457` — production dispatch; `:1627` — zone request fields; `:1655` — G2 request fields.
- `FirebaseG2CommandRepository.kt` — enqueue/params і mapping `update_config`; `FirebaseG2Repository.kt` — telemetry-only reads.
- `ConfigJson.kt:24` — fallback zone values; `:59` — legacy system schema.
- `BridgeStore.kt:40`, `BridgePacketIngestor.kt` — local config snapshot cache/import; `CommandCatalog.kt:26` — legacy refresh/settings actions.
- S1: `:43–69` defaults; `:173–195` structures; `:264–283` RAM initialization; `:549–582` journal-only NVS; `:1538–1562` disabled sensors; `:2399–2425` settings form fields; `:2516` web submit; `:2600` partial config telemetry; `:2635–2745` response/conversion/config handlers; `:3240–3246` routes.
- S2: `:231` seconds conversion; `:788–847` validation; `:850–884` load/save NVS; `:1186–1198` settings form; `:1272` redirect; `:1334–1370` save handler; `:1505–1511` routes.

Active bridge source prefix: `/home/fenchakvv/greenhouses-telegram-bridge/raspberry/greenhouse_bridge/` на Raspberry. Deployment не є Git checkout; нижче hashes прочитаних файлів:

| File | Relevant lines | SHA-256 |
|---|---|---|
| device_config_http.py | 21–40 regex; 54–82 node mapping; 108–129 G1 fields | 97ef85514d86588b14d9f937de7f4574d297c9113536f0f02ad574e84d61be8a |
| controller_http.py | 50–81 whitelists; 127–156 POST/redirect; 328–388 config request | 08dc765999d489fceb1bd4f44f0ae6e3bace868da6edfc98a6a9866b711a2ee1 |
| firebase_sync.py | 67–78 refs; 92–148 telemetry writes | beb97f5de489188cce4edad71667eae12122c0d64db0347b66577ee3a983b654 |
| main.py | 295–503 Firebase execution; 707 refresh; 785–834 Telegram config snapshot | 458e915600782a1a2d48e6f0b65cb6a17a1de8d67aa83920d803ba6f8d7975f0 |

Джерелом live values є тільки GET реальних G1/G2 endpoints, не значення з Android DEFAULT, старого firmware чи file timestamps. Всі range/default/persistence висновки мають source-level обмеження розділу 2; destructive/write verification не виконувалася.

## Final result

G1 settings API confirmed: YES
G2 settings API confirmed: YES
Bridge/Firebase support exists: PARTIAL
Safe to implement Android settings now: NO
Missing pieces:
- Узгоджений versioned G1 contract: mappings для 13 несумісних параметрів, відповідні bridge whitelist/parser і Android model keys/units; ADC не видавати за м/с/%.
- Канал повного свіжого settings snapshot ESP → bridge → Firebase → Android з source identity, timestamp, units, supported/capability flags. Unknown/null не підміняти «прочитаними» defaults.
- Read-after-write comparison effective values, окремий результат accepted/applied/rejected, відокремлений від HTTP redirect та telemetry command done; validation до збереження.
- Визначений persistence contract G1: у S1 settings лише RAM; окрема вимога щодо збереження після reboot. Не обіцяти NVS persistence без реалізації та перевірки.
- Підтверджена апаратна готовність wind/rain/water; зараз у S1 вона вимкнена. До цього потрібне чесне disabled/unsupported відображення, а не активний захист.
- Безпечна прив'язка controller identity/router URL при cold start або втраті telemetry; нинішні .env fallbacks ведуть на старі IP.
- Binary/build attestation поточного G1 firmware (включення локальних calibration edits не встановлено), а перед production writes — окремо дозволена end-to-end перевірка прав, валідації, read-back та persistence з урахуванням впливу config save на рух.
