<p align="center"><img src="icon.png" alt="Hardware Craft" width="120"></p>

<h1 align="center">Hardware Craft</h1>

<p align="center"><b>Arduino прямо в Minecraft.</b><br>Компиляция, прошивка и монитор порта для плат Arduino — в красивом оконном интерфейсе внутри игры.</p>

<p align="center">
  <a href="https://github.com/Xotaym/hardwarecraft/releases/latest"><img src="https://img.shields.io/github/v/release/Xotaym/hardwarecraft?style=for-the-badge&logo=github&label=release&color=1F8AC0" alt="Последний релиз"></a>
  <a href="https://github.com/Xotaym/hardwarecraft/releases"><img src="https://img.shields.io/github/downloads/Xotaym/hardwarecraft/total?style=for-the-badge&label=downloads&color=0078D4" alt="Скачивания"></a>
  <a href="https://t.me/argospeaker"><img src="https://img.shields.io/badge/Telegram-@argospeaker-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram"></a>
</p>
<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.20.4%20%7C%201.21.1%20%7C%201.21.4-3C8527?style=flat-square" alt="Minecraft 1.20.1 | 1.20.4 | 1.21.1 | 1.21.4">
  <img src="https://img.shields.io/badge/Fabric-client--side-DBD0B4?style=flat-square" alt="Fabric, client-only">
  <img src="https://img.shields.io/badge/Java-17%20%7C%2021-E76F00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17 | 21">
  <img src="https://img.shields.io/badge/Arduino%20CLI-required-00979D?style=flat-square&logo=arduino&logoColor=white" alt="Нужен Arduino CLI">
  <a href="https://github.com/Xotaym/hardwarecraft/stargazers"><img src="https://img.shields.io/github/stars/Xotaym/hardwarecraft?style=flat-square&logo=github&color=E3B341" alt="Stars"></a>
</p>

<p align="center">
  <a href="https://github.com/Xotaym/hardwarecraft/releases/latest"><b>Скачать JAR</b></a> ·
  <a href="#установка">Установка</a> ·
  <a href="#возможности">Что умеет</a> ·
  <a href="#быстрый-старт">Быстрый старт</a> ·
  <a href="#файлы-и-конфиг">Файлы и конфиг</a> ·
  <a href="#для-разработчиков">Для разработчиков</a> ·
  <a href="https://t.me/argospeaker">Telegram</a>
</p>

> [!NOTE]
> Мод работает **только на клиенте** и ничего не отправляет в сеть. Сборка и прошивка выполняются локальным процессом `arduino-cli`; файлы пишутся только в папку игры. На сервере мод не нужен.

> [!IMPORTANT]
> Нужен установленный [Arduino CLI](https://docs.arduino.cc/arduino-cli/) и хотя бы одно установленное ядро плат (например, `arduino-cli core install arduino:avr`). Без них Minecraft запустится, но список плат и портов будет пустым.

## Что это

Hardware Craft — это полноценная Arduino IDE, встроенная в Minecraft как отдельный экран. Открывается по **F8** и превращает игру в мастерскую: выбираете плату и порт, пишете скетч с подсветкой синтаксиса, жмёте «Компилировать» или «Загрузить» — и видите живой вывод `arduino-cli` прямо в игре, без переключения окон.

<table>
<tr>
<td width="33%" valign="top"><b>Всё в одном окне</b><br>Редактор, выбор платы и порта, консоль сборки, монитор порта и настройки — единый интерфейс в стиле Minecraft.</td>
<td width="33%" valign="top"><b>Несколько файлов</b><br>Вкладки для основного <code>.ino</code>, заголовков и файлов в <code>src/</code>. Диагностика компилятора кликабельна и ведёт к строке.</td>
<td width="33%" valign="top"><b>Настройки скетча</b><br>Плата, порт и скорость порта хранятся в <code>sketch.yaml</code> рядом со скетчем — совместимо с Arduino CLI.</td>
</tr>
<tr>
<td width="33%" valign="top"><b>Монитор порта</b><br>Подключение, отправка текста, LF/CRLF, метки времени, поиск, автоскролл, сохранение лога в файл.</td>
<td width="33%" valign="top"><b>Без потери работы</b><br>Черновики, открытые файлы и вкладки сохраняются в конфиг при закрытии экрана и игры.</td>
<td width="33%" valign="top"><b>Аккуратные операции</b><br>Атомарная запись файлов, проверка имён, отдельная staging-копия для сборки, отмена процесса вместе с дочерними.</td>
</tr>
</table>

## Возможности

### Экран «Hardware Craft» (F8)

Стартовый экран показывает состояние мастерской одним взглядом:

- версию найденного `arduino-cli` (или ошибку, если он не найден);
- выбранную плату;
- выбранный порт и подключён ли он сейчас;
- готовность к сборке;
- кнопки перехода в редактор, выбор платы/порта, консоль, настройки и монитор порта.

Поиск плат и портов идёт в фоне и не блокирует игру; смена пути к CLI автоматически запускает новое обнаружение.

### Редактор скетчей

- Вкладки для нескольких файлов: основной скетч, соседние файлы скетча и всё содержимое папки `src/` (`.ino`, `.pde`, `.c`, `.cc`, `.cpp`, `.cxx`, `.h`, `.hh`, `.hpp`, `.hxx`, `.s`).
- Подсветка синтаксиса, отступы, скобки, отмена/повтор (Ctrl+Z / Ctrl+Y).
- **Ctrl+S** — сохранить; **дважды** подтвердить перезапись существующего скетча или потерю несохранённых изменений.
- «Открыть» — список скетчей из папки скетчей; файл `.ino` можно просто перетащить в окно.
- «Новый» — создать скетч из шаблона с миганием встроенным светодиодом.
- «Файлы скетча» — добавить новый исходник в корень скетча или в `src/` и переключаться между файлами.
- Подсветка ошибок компилятора: клик по строке ошибки в консоли открывает нужный файл и ставит курсор на нужную строку и столбец.
- Черновики (включая несохранённые изменения и недавно добавленные файлы) переживают закрытие экрана и перезапуск игры; на диске скетч меняется только по «Сохранить».

### Плата и порт

- Список последовательных портов, найденных Arduino CLI, с определением подходящих плат.
- Список плат из установленных ядер с фильтром по названию или FQBN.
- Ручной ввод полного FQBN.
- **Параметры платы**: настройка опций из `arduino-cli board details` (частота, вариант платы, ...) с добавлением их к FQBN в виде `vendor:arch:board:opt=val,...`; сброс к значениям по умолчанию.

Если у платы нет устанавливаемых ядер, показывается подсказка по `arduino-cli core install`.

### Консоль сборки и загрузки

- Три действия: **Компилировать**, **Загрузить** (повторно использует последнюю успешную компиляцию, если скетч и плата не менялись) и **Компилировать и загрузить**.
- Полный вывод `arduino-cli` в реальном времени, с цветовым выделением ошибок и предупреждений.
- Ошибки и предупреждения с координатами файла становятся кликабельными и ведут в редактор.
- Отмена текущей задачи убивает процесс вместе со всеми дочерними.
- Для каждой задачи создаётся папка в `hardwarestudio/workspace/jobs/job-*/` с `output.log` и артефактами сборки; пути показаны внизу экрана.
- Перед сборкой проверяются имя скетча, формат FQBN, наличие порта (для загрузки) и то, что порт всё ещё существует.
- Перед прошивкой монитор порта отключается, чтобы не занимать порт, а после успешной загрузки открывается автоматически (если включено в настройках).

### Монитор порта

- Подключение к выбранному порту на заданной скорости (8N1, без управления потоком), состояния «отключено / открытие / подключено / закрытие / ошибка».
- Отправка строк с завершением LF или CRLF; Enter отправляет ввод.
- Автоскролл (выключается при прокрутке вверх), метки времени, очистка, копирование всего вывода.
- Поиск по выводу порта.
- Автоматическое переподключение после прошивки: несколько попыток с паузой, пока порт не освободится.
- Сессия параллельно пишется в файл в `hardwarestudio/workspace/serial-capture/`; кнопка «Сохранить лог» кладёт копию в `hardwarestudio/logs/serial-*.log`.

### Настройки

- Путь к `arduino-cli`: имя команды в `PATH` (по умолчанию `arduino-cli`) или полный абсолютный путь.
- Папка скетчей (по умолчанию `hardwarestudio/sketches` внутри папки игры).
- Скорость монитора порта по умолчанию (115200).
- Автооткрытие монитора порта после прошивки.
- Кнопка «Сохранить и проверить» сразу перепроверяет CLI, платы и порты.

### Языки

Интерфейс переведён на **русский** и **английский**; язык берётся из настроек Minecraft (файлы `ru_ru.json` и `en_us.json`). При отсутствии ключа используется английский.

## Установка

1. Установите [Arduino CLI](https://docs.arduino.cc/arduino-cli/) и добавьте его в `PATH` (или запомните полный путь к `arduino-cli.exe` — его можно вписать в настройках мода).
2. Установите ядро нужной платы:
   ```powershell
   arduino-cli core update-index
   arduino-cli core install arduino:avr
   ```
   (для ESP32/ESP8266 и других плат используется соответствующее ядро).
3. Скачайте JAR для вашей версии Minecraft со страницы [релизов](https://github.com/Xotaym/hardwarecraft/releases):
   - Minecraft 1.20.1 / 1.20.4 — нужен **Java 17**;
   - Minecraft 1.21.1 / 1.21.4 — нужен **Java 21**.
4. Положите JAR в папку `mods` вашего профиля Fabric и убедитесь, что там же лежит **Fabric API** для вашей версии игры.
5. Запустите клиент и нажмите **F8** (клавишу можно переназначить в стандартных настройках управления Minecraft, категория «Hardware Craft»).

<details>
<summary><b>Если Arduino CLI не находится</b></summary>

- Убедитесь, что команда `arduino-cli version` работает в обычном терминале.
- Если CLI лежит в нестандартном месте, откройте **Настройки** в моде и укажите полный путь, например `C:\Tools\arduino-cli\arduino-cli.exe`.
- После установки ядер нажмите «Обновить» на главном экране или «Сохранить и проверить» в настройках.
- Для загрузки на Windows может понадобиться драйвер USB-моста платы (CH340, CP210x и т.п.).

</details>

## Быстрый старт

1. Нажмите **F8** → откроется главный экран Hardware Craft.
2. Перейдите в **Плата и порт**, выберите подключённую плату (например, `Arduino Uno`) и порт (например, `COM3`).
3. Вернитесь в **Редактор**, введите имя скетча и напишите код (шаблон уже подставит мигание светодиодом).
4. Нажмите **Компилировать и загрузить** (или `Ctrl+S`, чтобы сохранить скетч, а затем «Компилировать»/«Загрузить»).
5. Дождитесь статуса «Загружено» — монитор порта откроется сам и попробует подключиться к плате.

## Экраны

<table>
<tr>
<td width="50%" valign="top"><b>Hardware Craft</b><br><sub>Состояние CLI, платы и порта; переходы ко всем разделам и обновление списков.</sub></td>
<td width="50%" valign="top"><b>Редактор скетча</b><br><sub>Вкладки файлов, подсветка синтаксиса, сохранение, шаблон, перетаскивание <code>.ino</code>, переход к ошибкам.</sub></td>
</tr>
<tr>
<td width="50%" valign="top"><b>Плата и порт</b><br><sub>Порты с определением плат, фильтр плат, ручной FQBN, параметры платы.</sub></td>
<td width="50%" valign="top"><b>Сборка и загрузка</b><br><sub>Живой вывод компиляции и прошивки, кликабельные ошибки, отмена, лог и артефакты.</sub></td>
</tr>
<tr>
<td width="50%" valign="top"><b>Монитор порта</b><br><sub>Подключение, отправка, поиск, метки времени, автоскролл, сохранение лога.</sub></td>
<td width="50%" valign="top"><b>Настройки</b><br><sub>Путь к CLI, папка скетчей, скорость порта, автооткрытие монитора порта.</sub></td>
</tr>
</table>

## Файлы и конфиг

```
<папка игры>/
  config/hardwarestudio.json          настройки мода и черновики
  hardwarestudio/
    sketches/<имя>/<имя>.ino          сохранённые скетчи (+ другие файлы и src/)
    sketches/<имя>/sketch.yaml        плата, порт и скорость для скетча
    workspace/jobs/job-*/             staging-копия, output.log, артефакты сборки
    workspace/serial-capture/         сырой лог текущей сессии порта
    logs/serial-*.log                 сохранённые логи монитора порта
```

<details>
<summary><b>Что внутри hardwarestudio.json</b></summary>

- `cliPath` — путь/имя `arduino-cli`;
- `sketchDir` — папка скетчей (относительно папки игры или абсолютная);
- `fqbn`, `port`, `serialBaud` — выбранная плата, порт и скорость;
- `serialAutoOpen`, `serialCrLf` — автооткрытие монитора порта и выбор перевода строки;
- `draftName`, `draftText`, `draftSource`, `draftFiles`, `draftDirty`, `savedDraftName`, `savedDraftText` — черновик и базовое состояние для определения несохранённых изменений.

</details>

<details>
<summary><b>sketch.yaml и Arduino CLI</b></summary>

При выборе платы, порта или скорости мод обновляет `sketch.yaml` рядом с основным `.ino`, сохраняя комментарии и остальные ключи:

- `default_fqbn`, `default_port`, `default_protocol: serial`, `default_port_config.baudrate`;
- поддерживается чтение активного профиля (`default_profile` + `profiles.<имя>`), если в файле уже есть профили.

Перед сборкой во временной копии скетча служебные ключи транспорта (`default_*` и параметры порта активного профиля) убираются, чтобы `arduino-cli` не пытался использовать их вместо явно переданных параметров. Оригинальный `sketch.yaml` не изменяется.

</details>

## Ограничения

- Загрузка выполняется только по протоколу `serial` (USB/COM-порт).
- Каждая сборка JAR рассчитана на одну версию Minecraft (см. `minecraft_version` в `gradle.properties`); готовые JAR лежат в `releases/`.
- Плата и порт должны быть видны `arduino-cli`; мод не устанавливает ядра и драйверы сам.
- Одновременно выполняется только одна сборка/загрузка; на время прошивки монитор порта отключается.

## Для разработчиков

### Как всё устроено

```mermaid
flowchart LR
  key["F8 / категория Hardware Craft"] --> client["HardwareStudioClient"]
  client --> studio["Studio"]
  studio --> cli["ArduinoCli<br/>arduino-cli"]
  studio --> runner["ProcessRunner"]
  studio --> build["BuildJob<br/>compile / upload"]
  studio --> serial["SerialMonitor<br/>jSerialComm"]
  studio --> store["SketchStore / ProjectDrafts<br/>файлы, черновики, sketch.yaml"]
  studio --> config["ModConfig<br/>hardwarestudio.json"]
  build --> runner
  build --> cli
  serial --> capture["serial-capture + logs"]
```

- `Studio` — потокобезопасное состояние сессии: конфиг, документ, обнаружение CLI, текущая задача сборки, монитор порта, черновики проекта.
- `ArduinoCli` — поиск исполняемого файла, вызов JSON-команд (`version`, `board list`, `board listall`, `board details`) и формирование команд `compile`/`upload`.
- `BuildJob` — фоновая задача: staging-копия скетча, SHA-256-отпечаток исходников, проверка повторного использования компиляции, порт, лог, разбор диагностик.
- `SerialMonitor` — один рабочий поток на порт, асинхронная очередь отправки, захват вывода в файл; `SerialOutput` хранит строки с временем и ревизией для экранов.
- `SketchStore` — валидация имён и путей (включая `src/`, запрет симлинков и зарезервированных имён Windows), атомарная запись, копирование проектов, отпечаток.
- `ProjectDrafts` — несколько открытых файлов с базовой версией для отслеживания изменений и конфликтов при сохранении.
- `SketchSettings` — чтение/запись `sketch.yaml` через SnakeYAML с сохранением комментариев.
- `Highlighter` и `TextDocument` — собственный текстовый буфер с историей на 100 шагов и подсветка C/C++.

### Структура проекта

```
src/main/java/com/hardwarestudio/
  HardwareStudioClient.java   точка входа Fabric, горячая клавиша F8, автооткрытие монитора порта
  Studio.java                 общее состояние и операции
  arduino/                    ArduinoCli, ProcessRunner, SketchSettings, StudioException
  config/                     ModConfig
  editor/                     TextDocument, SketchStore, ProjectDrafts, Highlighter
  gui/                        экраны и виджеты (редактор, консоль, порт, настройки и т.д.)
  serial/                     SerialMonitor, SerialOutput
  tasks/                      BuildJob, SourceDiagnostic
src/main/resources/
  fabric.mod.json
  assets/hardwarestudio/lang/ en_us.json, ru_ru.json
  assets/hardwarestudio/icon.png
src/main/modern/java/         ScrollScreen для 1.20.4+
src-1.20.1/main/java/         ScrollScreen для 1.20.1
src/main/batched/java/        EditorRendering для 1.20.1–1.21.1
src/main/direct/java/         EditorRendering для 1.21.2+
releases/                     готовые JAR по версиям Minecraft
dev/                          вспомогательные скрипты локальной сборки портов
```

### Поддерживаемые версии

| Minecraft | Fabric API | Java | ScrollScreen | EditorRendering |
|---|---|---|---|---|
| 1.20.1 | 0.92.13+1.20.1 | 17 | `src-1.20.1` | `batched` |
| 1.20.4 | 0.97.3+1.20.4 | 17 | `modern` | `batched` |
| 1.21 / 1.21.1–1.21.3 | 0.102.0+1.21 … 0.114.1+1.21.3 | 21 | `modern` | `batched` (`direct` с 1.21.2) |
| 1.21.4 | 0.119.4+1.21.4 | 21 | `modern` | `direct` |
| 1.21.5 (в списке Gradle) | 0.128.2+1.21.5 | 21 | `modern` | `direct` |

Версия выбирается свойством `minecraft_version` в `gradle.properties`; `build.gradle` подставляет нужную Fabric API, уровень Java и каталоги-исходники.

### Зависимости

- Fabric Loader и Fabric API (модули key-binding, lifecycle-events);
- `com.fazecast:jSerialComm:2.11.4` — вшивается в JAR при сборке;
- `org.yaml:snakeyaml:2.5` — включается в JAR через `include`.

### Сборка

```powershell
# версия Minecraft задаётся в gradle.properties
.\gradlew.bat build
```

Готовый мод появится в `releases/hardwareStudio-<версия мода>-<версия Minecraft>.jar`. Сборка использует official Mojang mappings через Fabric Loom.

Для локальной сборки нескольких портов без Gradle есть вспомогательный скрипт `dev/build-local-ports.py`: он берёт кэш Gradle/Fabric Loom, компилирует исходники под каждую целевую версию (`src/main/java`, `modern`/`src-1.20.1`, `direct`/`batched`), ремапит классы через tiny-remapper и обновляет `fabric.mod.json` в каждом JAR.

## Автор и связь

- Автор: **@Xotaym**
- Telegram: [t.me/argospeaker](https://t.me/argospeaker)
- Исходники и релизы: [github.com/Xotaym/hardwarecraft](https://github.com/Xotaym/hardwarecraft)

---

<p align="center">
  <img src="icon.png" alt="" width="42"><br>
  <sub>Hardware Craft · Arduino в Minecraft · <a href="https://t.me/argospeaker">Telegram</a> · <a href="https://github.com/Xotaym/hardwarecraft/issues/new">Сообщить о баге</a></sub>
</p>
