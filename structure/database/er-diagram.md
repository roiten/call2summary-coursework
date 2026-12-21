```mermaid
erDiagram
    recording ||--o{ segment : "содержит"
    recording ||--o| summary : "включает"

    recording {
        INTEGER id PK "autoGenerate"
        TEXT title
        TEXT fileUri UK "unique index"
        INTEGER date "время изменения файла, мс"
        INTEGER duration "длительность, мс"
        BOOLEAN isFavourite
        INTEGER status "0 — новая, 1 — обрабатывается, 2 — готова, 3 — ошибка"
    }

    segment {
        INTEGER id PK "autoGenerate"
        INTEGER recordingId FK "index"
        INTEGER startMs
        INTEGER endMs
        INTEGER speaker "номер говорящего"
        TEXT text
    }

    summary {
        INTEGER recordingId PK,FK
        TEXT text
    }
```

## Фактическая схема Room

В `AppDatabase` (версия 4) ровно три таблицы: `recording`, `segment`, `summary`.
Транскрипция хранится не отдельной сущностью и не JSON-строкой, а набором строк
`segment`. Резюме — одна строка `summary` на запись; первичный ключ
`summary` — это `recordingId`.

Поле `recording.status` хранится как `INTEGER` — числовой код состояния:
`0` — новая, `1` — обрабатывается, `2` — готова, `3` — ошибка.

Настройки в Room не хранятся: `folder_uri`, `auto_transcribe`,
`auto_transcribe_enabled_at`, `auto_summary`, `consent` и имена говорящих
(`speaker_{recordingId}_{speaker}`) лежат в **DataStore Preferences**.

Удаление записи каскадно удаляет её `segment` и `summary`; удаление только
обработки удаляет строки `segment` и `summary` этой записи и возвращает
`recording.status = 0` (новая), не трогая саму запись и аудиофайл.
