# Аудит разрешений — deepal launcher (com.deepalhome.launcher)

Файл: a2e5abeb-app_1790752486372.apk
versionName: v26.0930, versionCode: 223
compileSdk 34, minSdk 30, targetSdk 34

Важно: версия в APK — v26.0930 (code 223), а не 3.2.0. В строках About встречается «3.2» (например, «@kaicity(3.2主理人)»), то есть 3.2 — это, судя по всему, версия самого лаунчера в другой ветке. Чтобы проверить именно 3.2.0, нужен APK этой версии или исходный AndroidManifest.xml из репозитория.

## 1. Разрешения, требующие внимания

| Разрешение | Зачем | Замечание |
|---|---|---|
| WRITE_SECURE_SETTINGS | Настройки системы | Работает только после выдачи через adb (на обычном Android недоступно). Проверить, что функция «одна кнопка adb» описана в UI |
| INJECT_EVENTS | Эмуляция ввода | Системное, только через adb / системное приложение |
| WRITE_SETTINGS | Запись системных настроек | Обычное, но широкое |
| READ_LOGS | Чтение logcat (LogcatMonitorService) | Системное, только через adb |
| ADD_TRUSTED_DISPLAY, REORDER_TASKS, EXPAND_STATUS_BAR | Управление окнами и экранами | Системное; без привилегий не сработает |
| SYSTEM_ALERT_WINDOW | Плавающие окна (floatingx, easyfloat) | Нужно разрешение «поверх других приложений» от пользователя |
| MANAGE_EXTERNAL_STORAGE | Доступ ко всем файлам | Сильное; Google Play такое не пропустит. Оставить только если нужно для обоев/файлов |
| REQUEST_INSTALL_PACKAGES | Установка APK (плагины) | Чувствительное; выдаётся пользователем вручную |
| BIND_NOTIFICATION_LISTENER_SERVICE | Чтение уведомлений (музыка) | Требует ручной выдачи в настройках |
| RECORD_AUDIO, CAMERA | Микрофон, камера | Зачем — убедиться, что функция используется. Иначе убрать |
| READ_PHONE_STATE | Состояние телефона | Используется Umeng/аналитикой либо Bluetooth — проверить |
| ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, ACCESS_BACKGROUND_LOCATION | Геолокация | Фоновая геолокация — самое чувствительное; нужна ли она карте/HUD |
| LOCATION_HARDWARE | Доступ к аппаратному GPS | Это привилегированное разрешение: обычному приложению его не выдадут. Вероятно бесполезно — убрать |
| com.google.android.gms.permission.AD_ID | Рекламный ID | Для Umeng; в Play Console нужно указать |
| READ/WRITE_EXTERNAL_STORAGE | Файлы | На API 30+ WRITE ignored; READ на 33+ заменяется READ_MEDIA_*. Добавить maxSdkVersion="32" |
| READ_MEDIA_IMAGES/AUDIO/VIDEO | Медиа | Нужны для обоев/музыки — ок |
| BLUETOOTH / BLUETOOTH_ADMIN (maxSdk 30), BLUETOOTH_SCAN / BLUETOOTH_CONNECT | BLE-сопряжение | Ок |
| FLASHLIGHT | Фонарь | Нормальное, но проверить использование |

## 2. Чего не хватает

- **POST_NOTIFICATIONS** — не объявлено, и в коде его запроса нет (проверено в `AccessibilityDaemonService`). На Android 13+ без этого разрешения уведомление сервиса не видно, но сам сервис работает: `startForeground` продолжает выполняться. Нужно добавить разрешение и запрашивать его в рантайме, чтобы пользователь видел уведомление.
- **FOREGROUND_SERVICE_LOCATION** (гипотеза, не подтверждена) — у `com.luck.picture.lib.service.ForegroundService` в манифесте стоит `foregroundServiceType="0x8"` (LOCATION). Класс из библиотеки, его исходников в проекте нет. Если сервис запускается на Android 14, возможен SecurityException. Проверить: вызывается ли он, и при необходимости переопределить тип в манифесте приложения.

## 3. Экспортируемые компоненты без защиты (безопасность)

`android:exported="true"` без `android:permission`:
- service `map.hud.MapHudBridgeService`
- receiver `accessibility.AccessibilityBootReceiver`
- receiver `wallpaper.WallpaperSubscriptionReceiver`
- provider `musiccustom.MusicCustomBridgeProvider` (authority `com.deepalhome.launcher.musiccustom.bridge`)
- provider `featurepack.targetruntime.TargetRuntimeContentProvider`
- provider `integration.SystemBarStateProvider`

Любое приложение на головном устройстве может обращаться к ним. Если это межпроцессный мост для других модулей, стоит добавить `android:permission` уровня signature или проверку вызывающего пакета.

## 4. Прочие настройки приложения

- `android:usesCleartextTraffic="true"` — разрешён HTTP без TLS. Проверить, нужен ли он, и по возможности выключить.
- `android:allowBackup="true"` с dataExtractionRules — проверить, что в бэкап не попадают токены и ключи.
- Приложение объявлено как модуль Xposed (`xposedmodule`, `assets/xposed_init`, `xposedscope`). Это влияет на требования к установке и на политику распространения.
- Umeng-аналитика (libumeng-spy.so, ~200 классов) с AD_ID и READ_PHONE_STATE: нужно согласие пользователя и раскрытие в политике конфиденциальности.

## 5. Что нужно для проверки именно 3.2.0

Пришлите APK 3.2.0 или его AndroidManifest.xml. Тогда можно сделать точный diff по разрешениям и компонентам между версиями.

## 6. Зависимости от прошивки головного устройства

Ваш ответ: «3.2.0» — это прошивка системы, а не версия APK. Сам файл прошивки у меня не загружен, поэтому ниже то, что можно проверить по самому APK.

**Что приложение ждёт от системы:**
- `android.os.ServiceManager` — скрытый API, вызывается через рефлексию. На другой прошивке может сломаться.
- `persist.mega.vehicle_id` — свойство конкретной машины/платформы. Читается из системы.
- `android.car.EXTENSIONS` — расширения автомобильной платформы.
- `appops set --uid`, `getprop`, `/system/xbin/...`, `/vendor/bin/`, `/data/local/bin/` — команды оболочки и поиск бинарников. Есть проверки на наличие Superuser.apk и Kinguser.apk, то есть рут.
- `ro.build.display.id`, `ro.product.cpu.abi` — проверка версии и архитектуры.

**Что нужно, чтобы проверить именно 3.2.0:**
1. Файлы `/system/etc/permissions/privapp-permissions-*.xml` (или `permissions/*.xml`) из прошивки 3.2.0. Там перечислено, какие привилегированные разрешения системе разрешено выдавать приложению.
2. Вывод `getprop ro.build.display.id` и `getprop ro.build.version.release` с головного устройства.
3. Установлено ли приложение как системное (`/system/priv-app` или `/system/app`) или поставлено пользователем.

Тогда можно сравнить запрошенные разрешения с выданными прошивкой. Без этих данных я могу только перечислить разрешения, которые работают лишь у системного приложения или после adb-выдачи.

## 7. Проверка по исходному коду (jadx)

Проверены: `MapHudBridgeService`, `AccessibilityBootReceiver`, `AccessibilityDaemonService`, `WallpaperSubscriptionReceiver`, `MusicCustomBridgeProvider`, `SystemBarStateProvider`, `TargetRuntimeContentProvider`.

- `MapHudBridgeService` (exported): проверяет подпись вызывающего пакета (SHA-256 сертификата через `MapHudBridgeTrust`). Защита надёжная.
- `MusicCustomBridgeProvider`, `TargetRuntimeContentProvider` (exported): проверяют UID и пакеты вызывающего, после чего решает диспетчер. Список разрешённых пакетов в диспетчере не проверялся.
- `AccessibilityBootReceiver`, `WallpaperSubscriptionReceiver` (exported): реагируют на `BOOT_COMPLETED` и на действия своего пакета. Защиты разрешением у них нет.
- `SystemBarStateProvider` (exported): код не проверялся подробно, в ветке только объявление.
- `AccessibilityDaemonService`: создаёт канал и уведомление, вызывает `startForeground`. Запроса `POST_NOTIFICATIONS` нет.

- `MusicCustomBridgeDispatcher`: доступ к методам ограничен списком вызывающих пакетов. Неподходящий вызов получает `caller_not_allowed`. Список `MUSIC_CUSTOM_XPOSED_PACKAGES` в проверенных файлах не раскрыт.

### Системные разрешения: как они выдаются

`OneKeyAdbUtil` выдаёт системные разрешения командами ADB, а не через приложение:
- `pm grant ... READ_LOGS`
- `pm grant ... WRITE_SECURE_SETTINGS`
- `pm grant ... SYSTEM_ALERT_WINDOW`
- `pm grant ... ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`
- `cmd notification allow_listener ... MusicService`
- `appops set --uid ... MANAGE_EXTERNAL_STORAGE allow`

Это значит, что разрешения WRITE_SECURE_SETTINGS, READ_LOGS и MANAGE_EXTERNAL_STORAGE получает не сам пользователь через систему, а через USB или беспроводной ADB. Для безопасности важно, что это явный шаг пользователя, а не скрытая выдача.

Не найдено в проверенных файлах: `INJECT_EVENTS` (объявлено в манифесте, но вызовов `injectInputEvent` или `input tap` в проверенном коде нет), `REQUEST_INSTALL_PACKAGES` (вызовов установки в `PluginMarketplaceBootstrap` нет). Остальные файлы проекта не проверялись, поэтому вывод о неиспользовании предварительный.

Не проверено: `FOREGROUND_SERVICE_LOCATION` для библиотечного сервиса.

## 8. Полная проверка по исходникам (sources.zip, 1929 файлов приложения)

Проверено по всем Java-файлам приложения `com.deepalhome`.

| Разрешение / API | Где используется | Статус |
|---|---|---|
| WRITE_SECURE_SETTINGS | `AccessibilityManagerHelper`: `Settings.Secure.putInt("accessibility_enabled")` | Используется. Выдаётся через ADB (`OneKeyAdbUtil`) |
| MANAGE_EXTERNAL_STORAGE | `FileBrowserActivity`, `FirstLaunchView`, `StoragePermissionUtils`: `Environment.isExternalStorageManager()` | Используется. Выдаётся через `appops` в ADB-скрипте |
| READ_LOGS | `LogcatUtil`: запускает `logcat` | Используется. Выдаётся через ADB |
| EXPAND_STATUS_BAR | `LauncherFragment`: через рефлексию вызывает `expandNotificationsPanel` у `statusbar` | Используется. Скрытый API, зависит от прошивки |
| INJECT_EVENTS | `VirtualDisplayView`: рефлексия на `injectInputEvent` | Используется. В ADB-скрипте не выдаётся, поэтому без ручной выдачи вызов, вероятно, упадёт |
| REQUEST_INSTALL_PACKAGES | Нигде не запрашивается. Установка APK идёт через `ACTION_VIEW` в `S05AppUpdateManager` | Не используется, можно убрать из манифеста |
| POST_NOTIFICATIONS | В коде приложения не запрашивается, только в библиотеке androidx | Не запрашивается (см. раздел 2) |

Прочее:
- `ServiceManager` (`LauncherFragment`) и рефлексия на `statusbar`: скрытые API, в прошивке могут работать по-разному. Это тот же риск, что и в разделе 6.
- Umeng (`commonsdk`): внутри есть `ProcessBuilder` и проверка на `su`. Это определение рута в аналитическом SDK. Для политики конфиденциальности это важно.
- Переводы: из 1466 ключей 865 используются в Java-коде. Ещё 339 найдены только в XML (layout, values, xml, манифест). 262 ключа не используются ни в одном проверенном файле: это `used=no` в `docs/strings_translation_filled.csv`. Не проверены только drawable, anim, color и raw XML, потому что они не выгружались.
