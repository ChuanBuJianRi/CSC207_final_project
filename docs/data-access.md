# Shared data-access layer

This document is the integration guide for everyone working on Notes, To-do,
Calendar, Agent, Weather, and future modules. The data-access layer provides
persistent storage, optional semantic search, and access to external services.
Each feature uses the part of that layer required by its use cases.

The project uses **SQLite** for local persistence and **sqlite-vec with local
Chinese/English embeddings** for semantic retrieval. A shared database does not
require every feature to use the same DAO, depend on Agent classes, or generate
embeddings for every read/write.

**Status notation:** **Implemented** describes callable code in this repository.
**Proposed** describes an integration contract for upcoming work; those methods,
classes, and guarantees must be implemented before callers can rely on them.
Notes, To-do, Calendar, and Weather have implemented interfaces. Calendar has no
concrete storage adapter yet; To-do uses shared SQLite storage. Weather uses
a live external provider.

## 1. Architecture and shared responsibilities

The following combines the implemented Notes, To-do, Agent, and Weather paths
with planned Calendar persistence. To-do uses shared SQLite storage.

```text
Views -> Controllers -> Use cases -> Use-case-owned data-access interfaces
                                         |
                  +----------------------+---------------------+
                  |                      |                     |
             Domain storage        Semantic retrieval     External services
             Notes / Tasks /       Searchable text /      Weather / Chat
             Events / Memories     embeddings
                  |                      |                     |
             SQLite tables          sqlite-vec            HTTP clients
                  +----------+-----------+
                             |
                     Shared data/notes.db
```

| Layer | Responsibilities |
| --- | --- |
| Entities | Represent domain data and invariants; no JDBC or model-runtime dependencies. |
| Use cases | Validate the requested action, enforce business rules, coordinate reads/writes, and handle failures. |
| Data-access interfaces | State what each use case needs without exposing SQL, JDBC connections, HTTP responses, or vectors unnecessarily. |
| Data-access implementations | Execute queries, map rows to entities, manage transactions/resources, and adapt external services. |
| `AppBuilder` | Construct implementations, supply shared configuration, and inject dependencies into use cases. |
| Presenters/views | Display outcomes. They should not open databases or call DAOs directly. |

Interfaces belong in their consumer's use-case package; implementations belong
in `data_access`. A single implementation may satisfy several small interfaces
when they need the same underlying data. Avoid a single interface containing
all operations for every module.

## 2. Which interface should each module use?

| Module | Use-case boundary | Needed capabilities | Current status |
| --- | --- | --- | --- |
| Notes | `use_case.notes.NoteDataAccessInterface` | Create/update/delete/read/search notes and list tags | Implemented by `SqliteNoteDAO`, including transactional tag persistence. |
| To-do | `use_case.todo.TaskDataAccessInterface` | Add/list/edit/delete tasks and mark tasks complete | Implemented by `SqliteTaskDAO`; tasks and completion state persist across restarts. |
| Calendar | `use_case.calendar.EventDataAccessInterface` | Save/list/delete events | Interface, entity, and use cases implemented; `MySqlEventDAO` and Calendar UI remain placeholders. |
| Agent memory | `use_case.agent.AgentDataAccessInterface` | Save memory text and retrieve relevant memories | Implemented; currently wired to `SqliteVectorDataAccess`. |
| Semantic indexing/retrieval | Proposed shared search boundary | Index selected domain text; retrieve references to relevant records | Current implementation operates on `Memory` only. A domain-neutral boundary and synchronization are pending. |
| Weather | `use_case.weather.WeatherDataAccessInterface` | Retrieve daily forecasts | Implemented by `XweatherWeatherClient` and wired to the Weather panel; no SQLite cache. |
| Chat model | `use_case.agent.OpenAiGateway` | Send a model request and receive a response | Implemented by `OpenaiClient`; separate from persistence and embedding. |

The `MySql*DAO` names are historical placeholders. New implementations should
use SQLite naming and behavior when those modules are implemented. Those classes
do not provide a working MySQL connection.

## 3. Shared storage and connection conventions

All persistent modules should receive the same configured SQLite file path.
Each owns its domain mapping and queries. Sharing a file is different from sharing
a mutable global JDBC connection.

| Concern | Integration convention | Implementation status |
| --- | --- | --- |
| Database location | Use the application database path rather than hardcoding a separate file in each feature. | `SqliteDatabase` reads `SQLITE_DB_PATH`, then legacy `NOTES_DB_PATH`, default `data/notes.db`. |
| Connection lifetime | Open/close connections within the data-access layer; use try-with-resources. | Implemented in the existing SQLite adapters. |
| Shared connection factory | Centralize connection settings as additional adapters are added. | `SqliteDatabase` provides the shared path, base schema, and connection factory. A cross-DAO transaction manager is not implemented. |
| SQL values | Bind user/entity values through prepared statements. | Implemented in the existing adapters. |
| Foreign keys | Enable and test enforcement on every connection when relational schemas introduce foreign keys. | `SqliteDatabase` and vector connections enable foreign keys. Notes tags cascade on deletion; memory/vector association remains application-managed. |
| Schema ownership | Coordinate table names, keys, indexes, and upgrades before adding another module's schema. | Tasks, Notes, note tags, memory, and derived memory-vector/configuration tables exist today. |
| Migrations | Preserve existing data and use ordered, versioned changes when schemas evolve. | Schema upgrades through version 4 add tables and columns transactionally, preserve existing rows, and refuse newer unknown schemas. |
| Concurrency | Keep writes short; do model inference and HTTP requests outside write transactions. | Current vector save computes its embedding before its write transaction. |
| Busy handling | Use consistent timeouts and report lock failures; do not retry arbitrary writes indefinitely. | The shared database factory and vector adapter both set a 5-second busy timeout. |
| UI responsiveness | Run database, model, and network work off the Swing event thread. | The Agent panels use background workers. Additional callers must preserve this boundary. |
| Resource ownership | Application composition owns long-lived providers; a feature must not close a provider shared by other features. | Agent's store currently owns its embedding provider and closes it at JVM shutdown. |

Per-instance synchronization in `SqliteVectorDataAccess` does not serialize every
DAO or process using the database. Multi-module transaction and concurrency tests
are still needed as the other adapters are built.

## 4. Domain persistence contracts

The boundaries below describe implemented interfaces. Calendar still needs a
concrete storage adapter before its full application flow can be used.

### Notes — implemented

```java
// use_case.notes.NoteDataAccessInterface
void save(Note note);
void saveInFolder(Note note, String folderId);
boolean update(Note note);
boolean delete(String noteId);
Optional<Note> findById(String noteId);
List<Note> search(String query, String tag);
List<String> findAllTags();
```

`SqliteNoteDAO(SqliteDatabase database)` implements this interface. `Note` contains
`id`, `title`, `markdown`, `List<String> tags`, `Instant createdAt`, and
`Instant updatedAt`. Note and tag changes use a transaction.

- `save` creates a new note; a duplicate id throws without overwriting it.
- `update` replaces an existing note/tags and returns false if the id is missing.
- `delete` removes the note and its tags, returning false for a missing id.
- `findById` returns an optional; `search` returns notes newest-updated first.
- Null/blank search text matches all notes; null/blank tag disables that filter.
  Search matches literal text in the title/markdown, not vector similarity.
- Tags are case-insensitive for uniqueness/filtering; `findAllTags` returns them
  in case-insensitive alphabetical order. Storage failures throw
  `IllegalStateException`.

Notes use cases and Agent note tools share this boundary. Storing a note does
not currently index its body into the semantic memory table. See [Notes](notes.md)
for the UI and use-case contracts.

### Tasks — implemented with SQLite persistence

```java
// use_case.todo.TaskDataAccessInterface
void save(Task task);
List<Task> findAll();
Optional<Task> markCompleted(String taskId);
Optional<Task> rename(String taskId, String title);
boolean delete(String taskId);
```

`Task` contains `id`, `title`, `completed`, and nullable UTC `createdAt`, `dueAt`, `completedAt`. The current implementation is
`SqliteTaskDAO(SqliteDatabase database)`:

- `save` adds a new task and rejects duplicate ids.
- `findAll` returns a snapshot in creation order.
- `markCompleted` returns the updated task, or empty for an unknown id. Repeating
  it returns the already completed task.
- `rename` changes the title and preserves the task's ID, completion state, and order.
- `delete` returns false if the task no longer exists.

`AppBuilder` initializes the shared schema and injects this DAO into the
add/list/complete/edit/delete use cases. Tasks and completion state survive restart.
`InMemoryTaskDAO` remains available for isolated tests. Storage failures throw
`IllegalStateException`. `TaskDetailsDataAccess` adds atomic `setDueAt` and
`setCompletion` operations. `markCompleted(id, instant)` keeps the original completion
instant when repeated; reopening clears it. Creation writes the title and optional
deadline together. Sorting stays in `TaskSort`/`NoteSort`; DAO task order remains
oldest insertion first. Unknown legacy timestamps stay null.

`TaskPlanningDataAccess` stores the planned start/finish, estimate, priority,
tags and notes, plus the first actual start. A details save updates the plan
and the existing `due_at` deadline in one statement. That deadline is the
same one used by My day and the Agent. Reopening clears completion time and
preserves the plan and first actual start. Schema version 4 adds the planning
columns and migrates deadlines from the earlier planning preview for tasks
whose `due_at` is empty.

### Local profiles, preferences and note folders

Schema version 3 adds `user_profile`, `workspace_preference`, `note_folder` and
`note_folder_member`. Profile and preference ports are separate from API credentials.
`FolderDataAccess.load` reads hierarchy/membership in a consistent transaction.
Folder IDs are stable; parent IDs cannot be changed by the current API. Sibling
names have a normalized uniqueness key; duplicate/invalid parents fail safely.
Deleting a folder cascades through subfolders and memberships, preserving notes.
`FolderInteractor.moveFolder` validates the destination, sibling names and ancestry
through `FolderSnapshot`; the storage port changes only `parent_id`. Folder IDs,
descendants and note memberships remain stable during a move. Presentation treats
unfiled notes as root-level entries rather than flattening all folder contents.
`saveInFolder(note, folderId)` atomically commits note/tags/membership. A null folder
means Unfiled; invalid folder IDs roll back the note. The legacy default supports
only unfiled saves; production uses the SQLite override.

Migration adds nullable task columns without replacing existing rows or inventing
historical dates. It is repeatable and refuses a newer schema version. All these
records share the existing SQLite file and inherit its path and foreign-key rules.

### Calendar events — implemented boundary, storage pending

```java
// use_case.calendar.EventDataAccessInterface
void save(Event event);
List<Event> findAll();
boolean delete(String eventId);
```

`Event` contains `id`, `title`, and `time`, all strings. The interface requires
`save` to insert a new event and reject duplicate ids, `findAll` to return a
chronological snapshot, and `delete` to return false for a missing id. Storage
failures throw `IllegalStateException`. Create/list/delete use cases and interface
adapters exist; `MySqlEventDAO` and `CalendarPanel` are still empty and Calendar
is not wired in `AppBuilder`.

A future SQLite adapter should implement this boundary and define how the time
string is parsed and ordered. Time-zone handling, all-day events, duration, and
range queries are not defined by the current interface. If range queries are
added, agree on these semantics with callers before extending the schema.

### Weather — implemented provider gateway

```java
// use_case.weather.WeatherDataAccessInterface
List<WeatherReport> getForecast(String city, String province, String country);
```

`XweatherWeatherClient` implements this boundary and returns available daily
forecasts for the next seven local dates. Each `WeatherReport` contains a city,
`LocalDate` date, daily-average Celsius temperature, condition text and a normalized condition code. Request failures throw
`IllegalStateException`; provider-specific HTTP/JSON handling stays in the client.
`AppBuilder` injects it into `GetWeatherInteractor` and the Weather panel.

`XweatherWeatherClient.fromEnvironment()` reads `XWEATHER_CLIENT_ID` and
`XWEATHER_CLIENT_SECRET` from the process environment first, with the existing local `.env` fallback.
These credentials are separate from local persistence and embedding setup. See
[Weather integration](weather-tool.md) for the provider flow.

Each profile refresh makes a provider request. There is no forecast cache or TTL.
A failure displays the provider error and clears the failed query's values. The
header uses `WeatherViewModel.getSummary()` for the first available day. Profile
storage belongs to the Profile module. See [the shell integration](optimization.md#weather-owner)
for the startup and change notification contract.

### Common method semantics

For future interfaces, use these conventions and keep the existing domain
contracts above intact:

- `save` should explicitly mean insert-or-update by stable id, or be split into
  `create` and `update` if their failure rules differ. Do not leave this implicit.
- Proposed exact lookups use `Optional.empty()` for a missing record. The existing
  memory utility instead returns null; callers must follow the actual interface.
- List operations return an empty list, never null. Specify ordering and any
  filters/pagination before depending on the result order.
- Proposed `deleteById` returns whether a row was removed. Coordinate removal of
  associated searchable text/vectors as well.
- Define id generation and invalid-input behavior at the use-case/entity boundary.
  Keep ids stable so updates do not create duplicate records or search entries.
- Persistence failures must be reported, not disguised as empty lists, missing
  entities, or successful saves.

A common `DataAccessException` or typed failure result can be introduced when the
team agrees on one. It is not implemented today; current SQLite adapters mainly
throw `IllegalStateException`, with causes preserved.

## 5. Shared semantic search — proposed integration

Domain records remain the authoritative data. A searchable text representation
and its vector are derived data that can be rebuilt. Ordinary note/task/event
CRUD should be usable without downloading a model or loading sqlite-vec.

Useful text to index may include note content, a task description, or an event
summary. Select it deliberately; not every field, weather response, or UI action
needs an embedding. Exact ids, dates, and completion flags should still use
structured database queries.

A future shared boundary could look like this:

```java
// Proposed types and methods; these do not exist in the repository yet.
interface SemanticSearchDataAccessInterface {
    void upsert(SearchDocument document);
    List<SearchHit> search(SearchQuery query);
    boolean delete(DocumentReference reference);
}
```

| Proposed value type | Information the contract should carry |
| --- | --- |
| `DocumentReference` | Module/type plus the original entity id; identifies the source record without collisions across modules. |
| `SearchDocument` | Reference, searchable text, and a source revision/version to detect stale indexing. |
| `SearchQuery` | Query text, result limit, and any explicitly supported source filters. |
| `SearchHit` | Source reference and defined distance/score semantics; optionally a text excerpt and indexed revision. |

These are design suggestions, not a commitment to particular Java fields or a
new schema. Keep public callers independent of vector dimensions and the model
runtime. The search adapter can reuse `MemoryEmbedding` and the sqlite-vec
mechanism after the interfaces/schema are generalized.

### Keeping source data and search results consistent

Before connecting another module, choose and implement a synchronization policy:

1. Save the authoritative domain entity in its normal transaction.
2. Mark its searchable representation as needing an update in that transaction
   if indexing is asynchronous or allowed to fail independently.
3. Generate the embedding outside the database write transaction.
4. Write the derived entry only if its source revision is still current; retry
   failed/pending work using an agreed mechanism.
5. On deletion, invalidate/remove the searchable entry. Readers should not return
   a deleted source record while cleanup is pending.

Persistent pending markers, background retries, revision checks, and cross-module
delete propagation are **not implemented**. An owner may instead choose a simpler
synchronous policy, but must specify whether indexing failure also fails the
business operation and how partial updates are recovered.

Do not treat two independent DAO calls as a cross-module transaction. Likewise,
sharing a `SQLITE_DB_PATH` does not by itself provide atomicity between adapters.

### Reading and acting on cross-module results

Search returns candidates. The consuming use case should resolve source references
through the appropriate domain boundary and check whether records still exist and
are current. An Agent action such as completing a task should invoke the task use
case, so that the same validation applies to UI and Agent requests.

The current `Memory.source` string is only a label. It is not an entity reference,
a filter, an ownership boundary, or automatic synchronization. Saving
`new Memory(..., "note")` does not create or update a `Note` record.

## 6. Interfaces available today

These contracts describe actual code. They can be reused where their current
scope fits, while the broader domain interfaces are developed.

### Agent memory boundary

```java
// use_case.agent.AgentDataAccessInterface — implemented
void save(Memory memory);
List<Memory> findRelevant(String query);
```

`Memory` exposes `id`, `content`, and `source` through its constructor/getters.
Ids and content must be non-null; the Agent currently uses UUID ids with `user`
and `assistant` source labels. There are no domain timestamps, entity references,
user ids, or conversation ids on this object.

`SqliteVectorDataAccess` implements the boundary:

| Operation | Implemented behavior |
| --- | --- |
| `save(memory)` | Generate a passage vector, then upsert text and replace its vector in one transaction. Reusing an id updates that memory. |
| `findRelevant(query)` | Generate a query vector and return at most `topK` memories by cosine distance, default 5. No source filter or relevance threshold. |
| First operation | Create memory/index tables and backfill text rows that have no vector. |
| Null/blank query | Return an empty list after initialization. |
| Model mismatch | Fail if stored model id/dimensions differ; no automatic deletion or silent mixing. |
| `close()` | Close the owned embedding provider once; further operations fail. |

Constructor and factories:

```java
new SqliteVectorDataAccess(
        Path databasePath, Path extensionPath, MemoryEmbedding embedding, int topK);
SqliteVectorDataAccess.fromEnvironment();
SqliteVectorDataAccess.fromDatabase(SqliteDatabase database);
SqliteVectorDataAccess.extensionIn(Path directory);
```

The constructor accepts `topK >= 1` and dimensions from 1 to 8192. The factories use the shared database path and
local multilingual E5 with 384 dimensions and `topK = 5`. Initialization is lazy.
Each JDBC connection loads the configured sqlite-vec library and is closed after
use. The adapter validates vector length, finite values, and nonzero magnitude.

Do not update active indexed text through the text-only DAO: existing vectors can
become stale. Backfill only fills missing vectors, and an initialized instance
does not continually scan external writes.

### Embedding boundary

```java
// use_case.agent.MemoryEmbedding — implemented
int dimensions();
String modelId();
float[] embedQuery(String text);
float[] embedPassage(String text);
default void close() { }
```

`LocalE5Embedding(Path directory)` implements it using local
`intfloat/multilingual-e5-small`: 384 dimensions, `query: ` / `passage: ` prefixes,
attention-masked mean pooling, and L2 normalization. Inputs are truncated at
512 tokens. Both Chinese and English use the same model and vector space.

The model loads lazily and is reused. No embedding API is called. The current
interface lives under `use_case.agent`; moving a generally adopted embedding or
search boundary to a shared package would be a future refactor, not a reason for
every module to depend on Agent-specific operations today.

### Text-only memory utility

```java
// data_access.SqliteDataAccess — implemented, scoped to Memory
new SqliteDataAccess(Path databasePath);
SqliteDataAccess.fromEnvironment();
void save(Memory memory);
List<Memory> findRelevant(String query);
Memory findById(String id);
```

Despite its general class name, this implementation only manages the `memory`
table. It is not a ready-made DAO for `Note`, `Task`, or `Event`.

`save` upserts text only. `findById` returns a row or null. `findRelevant` accepts
a non-null query and matches an exact id or literal substring, escaping `%`, `_`,
and its escape character; results are ordered by id without a top-K limit.
It can initialize/read text storage without the embedding assets.

### Shared database factory and existing text memory adapter

`SqliteDatabase(Path)` exposes `getPath()`, `connect()`, `initializeSchema()`,
and `fromEnvironment()`. It creates the base task/note/tag/memory schema, enables
foreign keys and a 5-second busy timeout on its connections, and initializes
WAL mode. Todo, Notes, and both Agent panels are composed against this same file.

`SqliteMemoryDAO(SqliteDatabase)` is the existing text-only memory adapter. Its
`save` upserts a memory. `findRelevant` performs literal case-insensitive substring
search and returns at most 20 matches in reverse rowid order; blank input returns
the 20 newest rows. It is retained for tests/compatibility but is no longer the
active Agent adapter. Like `SqliteDataAccess`, it does not update vector rows.

### External chat gateway and legacy client

`OpenAiGateway.complete(OpenAiRequest)` is implemented by `OpenaiClient` and returns
`OpenAiResponse`; expected chat API failures use a failure response. See
[Agent interfaces](agent-interfaces.md) for its full contract.

`VectorDataAccess` is an unused HTTP prototype with `/memories` and
`/memories/search` endpoints. It is not a server, a shared domain repository,
or part of the active local-search configuration.

## 7. Current database tables and future schemas

| Implemented table | Purpose |
| --- | --- |
| `task` | Creation order, stable id, title, and completion state. |
| `note` | Note id, title, Markdown body, creation/update timestamps. |
| `note_tag` | Case-insensitive note tags with cascading foreign key to `note`. |
| `memory` | Original memory text: `id`, `content`, `source`. |
| `memory_vectors` | sqlite-vec virtual table with `memory_id` and a 384-dimensional cosine vector. |
| `memory_embedding_config` | Model/preprocessing identity and dimensions used to create the index. |

sqlite-vec also manages internal shadow tables. Do not write those directly.
There is no declared foreign key between the current memory text/vector tables;
the adapter maintains consistency through its transaction.

Events and weather have no implemented database schemas yet. Their
owners should agree on required queries and any new entity fields before defining tables.
Keep domain fields in domain tables rather than encoding all business data in
`memory.content`. Coordinate any schema change with other users of the shared
file; changing a table must not silently break another module.

See [database setup and maintenance](../database/README.md) for the current SQL,
asset versions, and manual vector rebuild procedure. Dropping/rebuilding derived
vectors must preserve source text and domain records.

## 8. Configuration and application composition

| Setting | Default | Consumers |
| --- | --- | --- |
| `SQLITE_DB_PATH` | `NOTES_DB_PATH` or `data/notes.db` | Preferred path used by the shared database factory and memory adapters. |
| `NOTES_DB_PATH` | `data/notes.db` | Backward-compatible fallback for existing Notes users. |
| `LOCAL_SEARCH_DIR` | `database/local-search` | Local semantic-search factory only. Ordinary domain CRUD should not require it. |

For the storage/search keys above, factories read environment variables first,
then root `.env`.
`SQLITE_DB_PATH` takes precedence over `NOTES_DB_PATH`, then the default is used;
blank values fall through. Paths are relative to the working directory. The
current `.env` reader supports unquoted `KEY=value` lines and full-line comments,
not shell expansion or inline comments.

**Proposed composition for additional modules:** resolve shared database settings
in `AppBuilder`, create the needed domain adapters, and pass each adapter through
its use-case interface. Create the semantic-search provider only for consumers
that need it. A read-only feature should not acquire unrelated write or embedding
operations merely because the application uses a shared database.

**Current composition:** `AppBuilder` creates one `SqliteDatabase`, a
`SqliteNoteDAO`, and one shared `SqliteVectorDataAccess` for both Agent panels.
It injects `SqliteTaskDAO(database)` into the To-do use cases and registers one shutdown
hook for the shared embedding store. Weather uses `XweatherWeatherClient`;
Calendar is not wired yet.

For semantic-search assets, run once from the repository root:

```sh
python3 database/setup_local_search.py
```

The model and tokenizer download is about 135 MB; the native extension and Maven
runtime dependencies are additional. Python is needed only for setup. See
[platform requirements](../database/README.md#setup) before using the native stack
on a different machine. No database login or embedding API key is required.
The chat and weather gateways have separate network/configuration needs.

## 9. Failure, transaction, and lifecycle expectations

For all new adapters, document these behaviors before another teammate integrates:

| Question | Required contract detail |
| --- | --- |
| What does a missing record return? | Empty result, optional, boolean, or a documented domain failure. |
| What does a successful write guarantee? | Which rows are committed together; whether indexing is included or pending. |
| What happens after a failure? | Whether any authoritative data changed and whether retrying can duplicate it. |
| Who owns the resource? | Who creates/closes connections, model sessions, and HTTP clients. |
| Can callers use it concurrently? | Per-instance versus shared-file guarantees and transaction boundaries. |
| What ordering/limits apply? | Deterministic ordering, pagination, supported filters, and time-range boundaries. |
| What is safe to show users? | A useful error without credentials; keep the underlying cause for diagnosis. |

Current SQLite adapters normally throw `IllegalStateException` with a cause;
invalid vectors throw `IllegalArgumentException`. Agent translates search failures
to a failed view and reports save failures alongside the generated reply.
Other use cases must handle persistence/provider failures through their own output
boundaries; importing Agent's presenter is not required.

A current vector `save` commits one memory and its vector atomically. The two
messages in an Agent turn use separate saves. There is no existing unit-of-work
API spanning multiple DAOs or domain modules.

## 10. Integration checklist and tests

When implementing a module:

1. Agree on the entity and the smallest data-access contract needed by its use cases.
2. Define method semantics and missing/error cases; keep proposed methods out of
   calling code until their implementation is available.
3. Add the SQLite/provider adapter and coordinate schema/configuration changes.
4. Wire it through `AppBuilder` and use-case constructor injection.
5. Test persistence after reopening, updates/deletes, failure behavior, ordering,
   and relevant relationships/time ranges using temporary databases.
6. If semantic search is required, implement and test source/index synchronization,
   including edits, deletion, failed indexing, and stale results.
7. Update this document's status table and [database documentation](../database/README.md).

Existing test commands:

```sh
mvn test
# For a machine without a graphical desktop, add -Djava.awt.headless=true.
mvn -DlocalSearchTests=true test
# If model assets are stored elsewhere:
mvn -DlocalSearchTests=true -DlocalSearchDir=/absolute/path/local-search test
```

Default tests require no downloaded model. The explicit integration flag runs
real sqlite-vec and local multilingual model tests using temporary databases.
Existing coverage includes Notes/tag persistence, task persistence and schema upgrades, To-do and Calendar use cases,
Weather provider mapping and failure handling, streaming/tool flows, memory upsert/reopen, vector backfill, model mismatch, invalid vectors, and
Chinese/English retrieval. It does not establish correctness for unimplemented
domain adapters or future cross-DAO transactions.

Only macOS arm64 with Java 11 has been exercised for the complete native search
stack in this change. Current semantic retrieval has no chunking, relevance
threshold, reranker, domain filters, or public delete method. Relevant results
can rank below other related memories; treat them as candidate context.
