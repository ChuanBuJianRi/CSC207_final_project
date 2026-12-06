# Local database and semantic search

The application uses one SQLite file for tasks shared by My day and Calendar,
notes, text memories, and sqlite-vec vectors.
`AppBuilder` injects `SqliteVectorDataAccess` into `AgentInteractor`; the default
embedding provider is `LocalE5Embedding`, running multilingual E5 on the CPU.
See the [shared data-access guide](../docs/data-access.md) for module boundaries,
implemented contracts, and proposed integration conventions.

## Setup

Requirements: JDK 11+ and Maven. The one-time asset downloader uses only the Java standard library.
From the repository root:

```sh
java database/SetupLocalSearch.java
mvn -DlocalSearchTests=true test
```

Java 11 runs this source file directly; no separate compilation, Python, or
external extraction tool is needed. Use `java database/SetupLocalSearch.java --help`
to see the download options.

The script downloads sqlite-vec **0.1.9** for the current platform and these
files from `intfloat/multilingual-e5-small` revision
`614241f622f53c4eeff9890bdc4f31cfecc418b3`:

| Download | Local name | Approximate download size |
| --- | --- | --- |
| `onnx/model_qint8_avx512_vnni.onnx` | `model.onnx` | 118 MB |
| `onnx/tokenizer.json` | `tokenizer.json` | 17 MB |
| sqlite-vec loadable extension | `vec0.dylib`, `vec0.dll`, or `vec0.so` | Platform dependent; much smaller than the model |

Files go to `database/local-search/`. Downloads use pinned SHA-256 checksums;
model files already present with matching hashes are reused. Despite the upstream
ONNX filename, this model was successfully tested through ONNX Runtime's CPU
provider on macOS arm64 with Java 11. Do not replace it with arbitrary weights:
tokenization, dimensions, prefixes, and index metadata must remain compatible.

The setup script supports macOS arm64, Windows x64, Linux x64, and Linux arm64.
Only macOS arm64 has been exercised here. Intel macOS is not supported by this
setup: the selected DJL tokenizer artifact does not bundle its native library.
A platform needs compatible native libraries for sqlite-vec, ONNX Runtime, and
the tokenizer, not only a SQLite extension.

After assets and Maven dependencies are installed, embedding and retrieval run
locally without network access or a separate server. Neither setup nor the
application requires Python. DJL extracts the bundled tokenizer library into the local asset
cache by default. Maven/runtime binaries require additional disk space beyond
the model download. The existing chat-model API still needs its own configuration.

## Configuration

| Setting | Default | Meaning |
| --- | --- | --- |
| `SQLITE_DB_PATH` | `NOTES_DB_PATH` or `data/notes.db` | Preferred path for the shared task, note, and memory database. |
| `NOTES_DB_PATH` | `data/notes.db` | Backward-compatible fallback when `SQLITE_DB_PATH` is blank. |
| `LOCAL_SEARCH_DIR` | `database/local-search` | Directory containing the model, tokenizer, and extension. |

For each key, system environment variables override root `.env` values.
`SQLITE_DB_PATH` takes precedence over the legacy `NOTES_DB_PATH` key. Blank values use
the next source or the default. Paths are relative to the process working
directory. Run the application from the repository root for default paths.
For a different asset directory:

```sh
java database/SetupLocalSearch.java --directory /absolute/path/local-search
```

Set `LOCAL_SEARCH_DIR` to the same directory. The setup script uses its explicit
`--directory` argument, not `.env`. For integration tests with custom assets,
pass `-DlocalSearchDir=/absolute/path/local-search` to Maven.

Downloaded assets, caches, database files, and SQLite sidecars are ignored by
Git at their default paths. Do not commit custom asset directories or database
files. No database password or embedding API key is required.

## Shared schema and connection settings

`SqliteDatabase` provides the shared path and connection factory. Its base schema
contains tasks, Notes, tags, and memories; it enables foreign keys, a 5-second busy
timeout, WAL mode, and records base schema version 6. The semantic adapter adds
its derived vector/configuration tables lazily. Its own connections also enable
foreign keys and the same busy timeout.

```sql
CREATE TABLE note (
    id TEXT PRIMARY KEY, title TEXT NOT NULL, markdown TEXT NOT NULL,
    created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);
CREATE TABLE note_tag (
    note_id TEXT NOT NULL REFERENCES note(id) ON DELETE CASCADE,
    tag TEXT COLLATE NOCASE NOT NULL,
    PRIMARY KEY (note_id, tag)
);
CREATE TABLE task (
    creation_order INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE,
    title TEXT NOT NULL, completed INTEGER NOT NULL CHECK (completed IN (0, 1)),
    created_at TEXT, due_at TEXT, completed_at TEXT, started_at TEXT,
    planned_start TEXT, planned_end TEXT, estimate_minutes INTEGER CHECK (estimate_minutes > 0),
    priority TEXT NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('HIGH', 'NORMAL', 'LOW')),
    tags TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT ''
);
CREATE INDEX idx_note_updated ON note(updated_at DESC);
CREATE INDEX idx_note_tag_tag ON note_tag(tag);
```

Note timestamps are ISO-8601 UTC. Note deletion cascades to tags; tags are
case-insensitive for uniqueness/filtering. `SqliteNoteDAO` persists domain data
without requiring model assets. Semantic indexing of note bodies is not automatic:
Notes tools operate on the authoritative note records, while the memory index
stores chat memories. Todo uses `SqliteTaskDAO` with the same database. Startup
adds missing tables and planning columns and sets `user_version=6`. It preserves
existing IDs, creation order, deadlines, and actual timestamps. The migration
copies an earlier planning preview's local deadline into `due_at` only when
that task has no saved deadline in `due_at`. Unknown task dates remain NULL.
The application refuses to open a database with a newer schema.

Planned start and finish are local dates or local date-times. Creation, deadline,
and actual start and completion are stored as UTC instants.

Version 3 also stores:

- `user_profile`: one local name/city/region/country record, independent of API keys.
- `workspace_preference`: validated sort/filter/page/onboarding choices.
- `note_folder`: stable IDs, immutable parent IDs and normalized sibling-name keys.
- `note_folder_member`: one folder per note; note/folder deletion removes only
  membership rows. Removing a folder subtree preserves note content.

New note content/tags/membership and new task title/deadline are atomic writes.
Profile clearing does not touch notes, tasks, folders or preferences. Tests use
fresh temporary databases and populated legacy schemas; no test migrates the user's
real database. Startup performs the migration when the updated application runs.

## Calendar and My day

Calendar uses `TaskCalendarDataAccess` to read and write the same `task` table as
My day. Calendar uses the deadline to place a task on the agenda. When there is
no deadline, it uses the planned start, then the planned finish. Tasks without
any of these dates remain visible in **All to dos**.

On upgrade from a version below 6, startup imports each legacy calendar event
as an incomplete task. It rounds the event time down to the hour and converts
it from the system time zone to a UTC deadline. A conflicting ID is renamed
with a `calendar:` prefix as many times as needed to avoid overwriting a task.
The import and schema version update commit together. The original
`calendar_event` rows remain as a migration archive:

```sql
CREATE TABLE calendar_event (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL CHECK (length(trim(title)) > 0),
    local_time TEXT NOT NULL
);
CREATE INDEX idx_calendar_event_time ON calendar_event(local_time, id);
```

The live Calendar reads tasks, so deleting an imported task removes it from both
views. The archived row remains and is not imported again on restart.

## Memory tables

```sql
CREATE TABLE IF NOT EXISTS memory (
    id TEXT PRIMARY KEY,
    content TEXT NOT NULL,
    source TEXT
);

CREATE TABLE IF NOT EXISTS memory_embedding_config (
    id INTEGER PRIMARY KEY CHECK(id=1),
    model TEXT NOT NULL,
    dimensions INTEGER NOT NULL
);

CREATE VIRTUAL TABLE IF NOT EXISTS memory_vectors USING vec0(
    memory_id TEXT PRIMARY KEY,
    embedding FLOAT[384] distance_metric=cosine
);
```

sqlite-vec manages additional internal shadow tables. Use the virtual table
interface instead of editing these internal tables. The database needs the
sqlite-vec extension loaded to operate on its vector table; the plain `memory`
table can still be read with ordinary SQLite tools.

The first memory operation creates tables and backfills existing text rows
without vectors. A failed backfill can resume on the next attempt; each completed
row remains indexed. Once initialized, an instance expects writes to go through
`SqliteVectorDataAccess`. Updating text with another tool or `SqliteDataAccess`
can leave existing vectors stale.

Each `save` transaction updates one text row and its vector atomically. The Agent
still saves the user message and assistant reply in two separate operations;
the complete conversation turn is not one transaction. There is no automatic
migration from an external MySQL/vector service, and no general migration framework.

## Rebuilding an index

Model ids and dimensions are checked before using an existing index. A mismatch
fails instead of mixing incompatible vectors. When deliberately changing models,
back up the database, stop the app, and load sqlite-vec in the maintenance
connection. Drop only the derived tables:

```sql
DROP TABLE memory_vectors;
DROP TABLE memory_embedding_config;
```

Keep `memory`. The next app operation rebuilds vectors from those text rows.
This is a manual maintenance procedure; the application never drops these tables
automatically. Rebuild after external text edits as well.

## Scope and limits

- Query text uses `query: `; stored text uses `passage: `, including Chinese.
- Embeddings use attention-masked mean pooling, L2 normalization, and 384 dimensions.
- Inputs are truncated at 512 tokens. Long-text chunking is not implemented.
- Search returns at most 5 nearest memories by cosine distance. There is no
  minimum relevance threshold, reranker, or promise that the first result is correct.
- Cross-language tests retrieve English exam notes using Chinese questions and
  Chinese dinner/weather notes using English questions. Food-shopping queries can
  rank dinner above groceries, so the test also checks recall within the top 3.
- Notes use `SqliteNoteDAO`. My day and Calendar share `SqliteTaskDAO`.
  Weather uses a live Xweather client without a database cache.

## Tests

```sh
mvn test
mvn -DlocalSearchTests=true test
```

The first command runs default tests, including text persistence and pooling.
It skips the native sqlite-vec and real-model suites. The second command requires
setup assets and additionally verifies vector replacement, backfill, reopen,
model mismatch, failure behavior, and real Chinese/English retrieval. Tests use
temporary databases and do not change the user's `app.db` or call the chat API.

## Upstream references

- [sqlite-vec](https://github.com/asg017/sqlite-vec) — pinned at 0.1.9; pre-v1 APIs may change.
- [Multilingual E5 model card](https://huggingface.co/intfloat/multilingual-e5-small) — prefixes, pooling, normalization, and model license (MIT).
- [ONNX Runtime Java](https://onnxruntime.ai/docs/get-started/with-java.html) — CPU inference; Maven dependency pinned at 1.22.0.
- [DJL tokenizer](https://github.com/deepjavalibrary/djl/tree/v0.31.1/extensions/tokenizers) — pinned at 0.31.1.
- [Xerial SQLite JDBC](https://github.com/xerial/sqlite-jdbc) — pinned at 3.54.1.0.

## Backups and existing data

The default remains `data/notes.db` so existing Notes users keep their records.
If using an earlier experimental `database/app.db`, explicitly set `SQLITE_DB_PATH`
to that file; the app does not silently combine two existing databases. Close the
app before making a file backup. Deleting the database resets Notes and memories,
not just the derived vector index; use the selective rebuild procedure above when
only the search index needs refreshing.
