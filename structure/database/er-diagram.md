> **Внимание:** в коде оставлены три таблицы - `recordings`, `segments`, `summaries` (см. `class-diagram-mvp.md`). Спикер хранится числом в `segments.speaker`. Ниже - прежняя расширенная схема.

```mermaid

erDiagram
    CALL_RECORD ||--o| TRANSCRIPTION : has
    CALL_RECORD ||--o| SUMMARY : has
    CALL_RECORD ||--o{ SPEAKER : contains
    TRANSCRIPTION ||--o{ TRANSCRIPTION_SEGMENT : consists_of
    SPEAKER ||--o{ TRANSCRIPTION_SEGMENT : speaks
    AUDIO_SETTINGS {
        INTEGER id PK
        TEXT audio_dir_uri
        BOOLEAN auto_trinscribe_enabled
        BOOLEAN auto_summary_enabled
        INTEGER created_at
    }
    CALL_RECORD {
        INTEGER id PK
        TEXT title
        TEXT file_uri UK
        INTEGER duration
        INTEGER datetime
        BOOLEAN is_favourite
        TEXT status
    }
    TRANSCRIPTION {
        INTEGER id PK
        INTEGER call_id FK,UK
    }
    SUMMARY {
        INTEGER id PK
        INTEGER call_id FK,UK
        TEXT text
    }
    SPEAKER {
        INTEGER id PK
        INTEGER call_id FK
        TEXT speaker_code
        TEXT speaker_name
        TEXT phone_number
    }
    TRANSCRIPTION_SEGMENT {
        INTEGER id PK
        INTEGER transcription_id FK
        INTEGER speaker_id FK
        INTEGER start_time
        INTEGER end_time
        TEXT text
    }

```
