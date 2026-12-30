# Разработка Galaxy Shooter

## Запуск из исходников

- JDK 17
- Подключение к интернету при первой сборке для загрузки библиотек LibGDX

Для запуска игры откройте PowerShell в корневой папке проекта и выполните команду ниже.

```powershell
.\gradlew.bat lwjgl3:run
```

В IntelliJ IDEA откройте корневую папку как Gradle-проект и синхронизируйте его. Затем запустите `com.mrtgames.core.launcher.Launcher` или задачу Gradle `lwjgl3 -> application -> run`.

Чтобы собрать установщик Windows x64, используйте JDK 17 и запустите скрипт упаковки.

```powershell
.\core\src\services\package-windows.ps1
```

Скрипт собирает `Galaxy-Shooter-2.2.0-Setup.exe` в `core/src/services/build/distributions`. Если WiX Toolset 3 не установлен, скрипт скачает его официальные переносимые файлы в папку сборки; устанавливать WiX в Windows не требуется.

## Сборка и выпуск через GitHub Actions

[Galaxy Shooter CI](https://github.com/morrik-tim/galaxy-shooter-libgdx/actions/workflows/galaxy-shooter.yml) запускает Gradle и проверку сохранений для каждого пуша в ветку и каждого pull request. В `main` и при ручном запуске через **Run workflow** дополнительно собирается архив `windows-x64` с установщиком и SHA-256. Архив доступен 7 дней. Эти сборки не запускают автообновление у игроков.

Для выпуска измените `assets/com/mrtGames/res/version.txt`, добавьте раздел `## X.Y.Z` в корневой CHANGELOG.md и отправьте коммит в ветку выпуска. После успешной проверки выполните в PowerShell из корня проекта на том же коммите команды создания тега.

```powershell
$version = (Get-Content assets/com/mrtGames/res/version.txt -Raw).Trim()
git tag -a "v$version" -m "Galaxy Shooter $version"
git push origin "refs/tags/v$version"
```

Используйте новый номер выше опубликованного. При отправке тега вида `vX.Y.Z` workflow проверяет совпадение версии, повторяет сборку и тесты, сверяет SHA-256 и публикует оба файла в GitHub Releases. Автообновление видит только опубликованный релиз. Ручной запуск workflow не публикует релиз даже при выборе тега.

### Предварительные выпуски Lab

Локальная сборка — `.\core\src\services\package-windows.ps1 -Channel experimental`. Для публикации из проверенного коммита ветки `lab` используйте отдельный тег.

```powershell
$version = (Get-Content assets/com/mrtGames/res/version.txt -Raw).Trim()
git tag -a "lab-v$version" -m "Galaxy Shooter Lab $version"
git push origin "refs/tags/lab-v$version"
```

GitHub Actions публикует установщик и SHA-256 как Pre-release без Latest и без отправки на itch.io. Используйте возрастающие номера внутри каждого канала. Стабильные теги `vX.Y.Z` выпускайте только из main. Для следующего стабильного выпуска замените описание Lab в разделе соответствующей версии.

## Проверки перед выпуском

```powershell
.\gradlew.bat :core:checkSaves
.\gradlew.bat build
```

Проверки сохранений используют временный каталог. В Windows тест специально блокирует замену профиля и проверяет повторную запись после снятия блокировки.

Для каждой версии добавьте в корневой [CHANGELOG.md](../CHANGELOG.md) заголовок вида `## 2.2.0` и список изменений. При выпуске GitHub Actions берёт раздел из коммита тега до следующего заголовка второго уровня. Пустое описание останавливает публикацию. Уведомление в игре выводит текст релиза как обычный текст.

Перед публикацией проверьте на отдельной установке обновление с предыдущей стабильной версии, перезапуск, рекорд и продолжение сохранённой волны. Выпуск становится доступен игрокам после публикации стабильного релиза.

## Устройство проекта

- [core](../core/src/classes/java/com/mrtgames/core) содержит симуляцию, генерацию волн, отрисовку, интерфейс и сохранения.
- [lwjgl3](../core/src/services) содержит настольный запускатель, клиент GitHub Releases и упаковку для Windows.
- [assets](../assets/com/mrtGames/res) содержит графику, звуки, шрифты и номер версии.
- [Проверки](../core/src/saveCheck/java/com/mrtgames/core/save/ProgressSaveCheck.java) охватывают миграцию профиля, боевые механики и эволюцию.

Симуляция работает с фиксированным шагом 60 раз в секунду. LibGDX выводит кадр через SpriteBatch и OpenGL. Java2D готовит спрайты и глифы для кэша. Подробности и замеры собраны в [отчёте о графике](GRAPHICS-PROFILE.md). Арена сохраняет высоту 600 логических единиц. Ширина зависит от пропорций окна и составляет минимум 400 единиц. HUD занимает отдельные полосы сверху и снизу, а меню использует область 400 × 600. Звуком управляет Java Sound.

### Где искать код игры

Подпакеты внутри `com.mrtgames.core` сгруппированы по задачам.

| Пакет | Назначение |
|---|---|
| [entities.player](../core/src/classes/java/com/mrtgames/core/entities/player) | Состояние корабля, движение и отрисовка |
| [entities.player.progression](../core/src/classes/java/com/mrtgames/core/entities/player/progression) | Прокачка, эволюция, особые бонусы и неисправности |
| [entities.enemy](../core/src/classes/java/com/mrtgames/core/entities/enemy) | Противники, модели, части корпуса и фазы боссов |
| [simulation.combat](../core/src/classes/java/com/mrtgames/core/simulation/combat) | Столкновения, уничтожение врагов и награды |
| [spawning.rivals](../core/src/classes/java/com/mrtgames/core/spawning/rivals) | Позывные, история встреч и состав соперников |
| [screens.menu](../core/src/classes/java/com/mrtgames/core/screens/menu) | Главное меню, пауза, перезапуск, поражение и выбор эволюции |
| [screens.report](../core/src/classes/java/com/mrtgames/core/screens/report) | Отчёт о корабле, досье соперников и справочник |
| [screens.settings](../core/src/classes/java/com/mrtgames/core/screens/settings) | Графика, звук и привязки управления |

Общие объекты поля `Bullet` и `PowerUp` лежат в `entities`. Порядок игрового шага задаёт `simulation.GameSimulation`, подбор бонусов обрабатывает `simulation.PickupSystem`.

## Публикация на itch.io

После успешного выпуска стабильной версии по тегу `vX.Y.Z` задание `itch` сверяет последний тег GitHub Releases и SHA-256 скачанного установщика, затем передаёт единственный EXE через Butler в `morrik-tim/galaxy-shooter:windows-installer`. На сайте загрузка может выдаваться как ZIP. Распакуйте архив перед установкой. Следующие версии заменяют содержимое того же канала.

Ключ `BUTLER_API_KEY` хранится в GitHub Actions Secrets и передаётся только шагу отправки. Публиковать теги должны только доверенные участники. Версия Butler и хеш архива закреплены в workflow. Обычная отправка в ветку, pull request и ручная тестовая сборка игру не публикуют.

Для переноса уже выпущенной версии отправьте отдельный тег `itch-sync-vX.Y.Z` с проверенного коммита, содержащего этот workflow. Тег синхронизации не создаёт новый GitHub Release и не запускает сборку. Задание откажется публиковать устаревшую версию. При временной ошибке повторите только неудачное задание из GitHub Actions.

