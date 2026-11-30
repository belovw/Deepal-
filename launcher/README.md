# Deepal Launcher (own project)

Своя домашняя панель для Deepal S07: сетка приложений и блок с данными автомобиля.

## Данные автомобиля

Приложение читает `logcat` (тег `MessageProperty`), куда система пишет значения шины
автомобиля. Для этого нужно разрешение `READ_LOGS`, которое обычному приложению не выдаётся.
Выдать один раз через ADB:

    adb shell pm grant com.belov.deepallauncher android.permission.READ_LOGS

Сейчас выводятся: скорость (`DrivingInfo/Speed`), передача (`DrivingInfo/Gear`),
угол руля (`DrivingInfo/SteeringWheelAngle`), напряжение 12 В (`EnergyInfo/LowVoltBatteryVoltage`).
Единицы и соответствие значений передачам пока не подтверждены — выводится сырое значение.

## Сборка

Собирается на GitHub Actions (workflow `.github/workflows/build.yml`). Готовый APK
в разделе Actions → артефакт `deepal-launcher-debug`.

Локально: Android Studio → открыть папку `launcher/` → Build → Build APK(s).

## Установка как домашний экран

Настройки → Приложения → Домашнее приложение → Deepal Launcher.
