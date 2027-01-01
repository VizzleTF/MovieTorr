# MovieTorr

Android-приложение: поделитесь с ним страницей о фильме, и оно найдёт лучшую раздачу. Откроет её на вашем TorrServer или в торрент-клиенте.

<img src="docs/demo.gif" alt="Поиск фильма Sintel: приложение показывает лучшую раздачу и отправляет её на TorrServer" width="300">

## Установка

1. Скачайте файл `.apk` из раздела Assets [последнего релиза](https://github.com/VizzleTF/MovieTorr/releases/latest). Нужен Android 7.0 или новее.
2. Откройте файл. Android спросит, можно ли ставить приложения из этого источника: разрешите.
3. Есть [TorrServer](https://github.com/YouROK/TorrServer), программа для просмотра торрентов без полной загрузки? Впишите его адрес. Нет? Оставьте поле пустым.

## Как найти фильм

1. В браузере или другом приложении нажмите «Поделиться» и выберите MovieTorr. Или откройте MovieTorr и введите название.
2. Сверху появится лучшая раздача, ниже остальные. Экранки, раздачи без сидов и без перевода свёрнуты в конце.
3. Нажмите кнопку:
   - «Отправить на TorrServer»: смотреть на телевизоре;
   - «Смотреть здесь»: TorrServer покажет фильм в плеере на телефоне;
   - «Открыть magnet»: скачать в торрент-клиенте, TorrServer не нужен.

## Фильма ещё нет

Нажмите «Ждать». Приложение проверяет дважды в день и присылает уведомление о раздаче или новой серии.

## Вы не дома

TorrServer не отвечает? Нажмите «Отправить позже». Приложение отправит раздачу, когда сможет подключиться.

| Результат поиска | Ожидание | Подробности |
|---|---|---|
| <img src="fastlane/metadata/android/ru/images/phoneScreenshots/1.png" alt="Лучшая раздача и остальные" width="220"> | <img src="fastlane/metadata/android/ru/images/phoneScreenshots/2.png" alt="Фильм ещё не вышел, приложение ждёт раздачу" width="220"> | <img src="fastlane/metadata/android/ru/images/phoneScreenshots/3.png" alt="Файлы и подробности раздачи" width="220"> |

## Кто видит, что вы ищете

- Серверы JacRed (`jac.red`, `jacred.su`, `jac.black`): название фильма. В настройках их можно заменить своим Lampac, JacRed или Jackett.
- [Wikidata](https://www.wikidata.org/): название или ссылку на фильм.
- Кинопоиск: постеры каких фильмов вы открывали.

Автор приложения ничего не получает, учётная запись не нужна. Во время загрузки ваш IP видят другие участники раздачи.

## Сборка

Нужны JDK 17 или новее и Android SDK.

```bash
./gradlew :app:installDebug                   # ставится рядом с обычной версией
./gradlew :core:test :app:testDebugUnitTest   # тесты
```

## Права

MovieTorr не хранит фильмы. За соблюдение авторских прав и местных законов отвечает пользователь.

На снимках открытые фильмы © Blender Foundation, лицензия [CC BY](https://studio.blender.org/remixing/): [Sintel](https://durian.blender.org/), [Big Buck Bunny](https://peach.blender.org/) и [Charge](https://studio.blender.org/films/charge/).

Код распространяется по лицензии [MIT](LICENSE).
