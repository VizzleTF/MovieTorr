# MovieTorr

Android-приложение: отправьте в него страницу или пост о фильме, и оно найдёт лучшую раздачу и включит её на вашем TorrServer.

<img src="docs/demo.gif" alt="Поиск фильма Sintel: приложение показывает лучшую раздачу и отправляет её на TorrServer" width="300">

## Установка

1. Скачайте APK из [последнего релиза](https://github.com/VizzleTF/MovieTorr/releases/latest). Нужен Android 7.0 или новее.
2. Откройте файл и разрешите установку.
3. При первом запуске укажите адрес [TorrServer](https://github.com/YouROK/TorrServer). Без него раздачи открываются в торрент-клиенте.

## Как найти фильм

1. В браузере или другом приложении нажмите «Поделиться» и выберите MovieTorr. Или откройте MovieTorr и введите название.
2. Сверху появится лучшая раздача. Ниже остальные и список скрытых: экранки, раздачи без сидов, не та озвучка.
3. Нажмите «Отправить на TorrServer» или «Смотреть здесь».

Ещё не вышло? Нажмите «Ждать». Приложение проверяет дважды в день и присылает уведомление, в том числе о новых сериях.

TorrServer недоступен? Нажмите «Отправить позже». Раздача уйдёт сама, когда телефон его увидит.

| Результат поиска | Ожидание | Подробности |
|---|---|---|
| <img src="fastlane/metadata/android/ru/images/phoneScreenshots/1.png" alt="Лучшая раздача и остальные" width="220"> | <img src="fastlane/metadata/android/ru/images/phoneScreenshots/2.png" alt="Фильм ещё не вышел, приложение ждёт раздачу" width="220"> | <img src="fastlane/metadata/android/ru/images/phoneScreenshots/3.png" alt="Файлы и подробности раздачи" width="220"> |

## Кто видит ваши запросы

- Серверы JacRed (`jac.red`, `jacred.su`, `jac.black`): что вы ищете. Вместо них можно указать свой Lampac, JacRed или Jackett.
- [Wikidata](https://www.wikidata.org/): название или ссылка, по ней приложение узнаёт фильм.
- Кинопоиск: какой постер загружен.

Учётная запись не нужна.

## Сборка

Нужны JDK 17 или новее и Android SDK.

```bash
./gradlew :app:installDebug                   # ставится рядом с обычной версией
./gradlew :core:test :app:testDebugUnitTest   # тесты
```

## Права

MovieTorr не хранит фильмы. За соблюдение авторских прав и местных законов отвечает пользователь.

На снимках открытые фильмы Blender Foundation, лицензия [CC BY](https://creativecommons.org/licenses/by/3.0/): [Sintel](https://durian.blender.org/) и [Big Buck Bunny](https://peach.blender.org/).

Код распространяется по лицензии [MIT](LICENSE).
