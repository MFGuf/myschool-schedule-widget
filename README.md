# Виджет расписания «Моя школа»

Android-виджет (Java, minSdk 26) для отображения школьного расписания из приложения «Моя школа».

## Возможности

- Виджет 2x2 (компактный) и 4x4/ресайз (полный режим)
- Текущий урок / перемена / до начала / занятия закончились
- Время до конца урока/перемены, следующий урок
- Список уроков на день с временем, длительностью, кабинетом, переменами
- Ручное обновление (кнопка ↻) и автообновление (AlarmManager + обновление по границам уроков)
- Экран настройки: профиль/класс, режим, поля отображения, интервал обновления, импорт JSON
- Локальный кэш расписания (SharedPreferences + JSON)
- Импорт расписания из JSON-файла (SAF) или через broadcast-интент

## Структура

```
app/src/main/java/com/myschool/schedulewidget/
  model/      - Lesson, BreakTime, ScheduleDay, WidgetConfig
  data/       - ScheduleRepository (кэш), ScheduleImportReceiver
  logic/      - ScheduleCalculator (текущий урок/перемена/таймер)
  widget/     - ScheduleWidgetProvider
  ui/         - MainActivity, WidgetConfigActivity
  util/       - TimeUtils
```

## Сборка

1. Открыть папку проекта в Android Studio.
2. Дождаться синхронизации Gradle.
3. Запустить на устройстве/эмуляторе с Android 8.0+ (API 26+).

Или из командной строки (при наличии Gradle/Android SDK):

```bash
./gradlew assembleDebug
```

## Формат данных (JSON)

Виджет принимает JSON в одном из форматов.

### С профилями (классами)

```json
{
  "profiles": [
    {
      "name": "7А",
      "days": [
        {
          "dayOfWeek": 1,
          "lessons": [
            {
              "lessonNumber": 1,
              "subject": "Математика",
              "teacher": "Иванова И.И.",
              "room": "201",
              "startTime": "08:30",
              "endTime": "09:15"
            }
          ],
          "breaks": [
            {"afterLessonNumber": 1, "durationMinutes": 10}
          ]
        }
      ]
    }
  ]
}
```

`dayOfWeek`: 1 = Понедельник ... 7 = Воскресенье. Время в формате `HH:mm` (24-часовой).

Также поддерживается плоский формат без `profiles`: `{ "days": [...] }` или массив дней `[...]`.

## Интеграция с «Моя школа»

### Вариант 1 (предпочтительный): передача данных через broadcast

Приложение «Моя школа» (или интеграционный адаптер) может отправить расписание:

```java
Intent intent = new Intent("com.myschool.schedulewidget.ACTION_IMPORT_SCHEDULE");
intent.setPackage("com.myschool.schedulewidget");
intent.putExtra("schedule_json", jsonString); // JSON по формату выше
intent.putExtra("profile_name", "7А");         // опционально
context.sendBroadcast(intent);
```

### Вариант 2: импорт файла

Пользователь экспортирует расписание из «Моя школа» в JSON/CSV-подобный JSON и загружает через экран настройки виджета кнопкой «Загрузить расписание (JSON)».

### Вариант 3: Content Provider URI

Broadcast также поддерживает extra `content_uri` с URI, откуда виджет прочитает JSON:

```java
intent.putExtra("content_uri", "content://com.myschool.provider/schedule");
```

## Примечания

- Если прямой API приложения «Моя школа» недоступен, используется импорт файла/intent — ручной ввод каждого урока не требуется.
- При отсутствии данных виджет показывает понятное сообщение и предлагает открыть настройки.
- Для демонстрации при первом добавлении виджета загружается встроенный пример расписания.
