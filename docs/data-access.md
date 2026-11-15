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
The interfaces and entities for several modules are still empty.

## 1. Architecture and shared responsibilities

The following is the intended project-wide arrangement. Notes, To-do, Calendar,
and Weather adapters are still pending; the Agent memory path is implemented.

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
                     Shared local app.db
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
| Notes | `use_case.notes.NoteDataAccessInterface` | Save/read/list/update notes; deletion if included in the agreed use cases | Interface and `Note` entity are empty; `MySqlNoteDAO` is an empty placeholder. |
| To-do | `use_case.todo.TaskDataAccessInterface` | Save/read/list tasks and persist task-state changes | Interface and `Task` entity are empty; `MySqlTaskDAO` is an empty placeholder. |
| Calendar | `use_case.calendar.EventDataAccessInterface` | Save/read events and retrieve events for a time range | Interface and `Event` entity are empty; `MySqlEventDAO` is an empty placeholder. |
| Agent memory | `use_case.agent.AgentDataAccessInterface` | Save memory text and retrieve relevant memories | Implemented; currently wired to `SqliteVectorDataAccess`. |
| Semantic indexing/retrieval | Proposed shared search boundary | Index selected domain text; retrieve references to relevant records | Current implementation operates on `Memory` only. A domain-neutral boundary and synchronization are pending. |
| Weather | `use_case.weather.WeatherDataAccessInterface` | Retrieve weather from the agreed provider; optionally cache it | Interface, `WeatherReport`, and `OpenMeteoWeatherClient` are empty. |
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
| Database location | Use the application database path rather than hardcoding a separate file in each feature. | Current factories read `SQLITE_DB_PATH`, default `database/app.db`. |
| Connection lifetime | Open/close connections within the data-access layer; use try-with-resources. | Implemented in the existing SQLite adapters. |
| Shared connection factory | Centralize connection settings as additional adapters are added. | Proposed; a general factory/transaction manager does not exist yet. |
| SQL values | Bind user/entity values through prepared statements. | Implemented in the existing adapters. |
| Foreign keys | Enable and test enforcement on every connection when relational schemas introduce foreign keys. | Proposed; current memory/vector association is application-managed. |
| Schema ownership | Coordinate table names, keys, indexes, and upgrades before adding another module's schema. | Only memory-related tables exist today. |
| Migrations | Preserve existing data and use ordered, versioned changes when schemas evolve. | Proposed; current code uses `CREATE ... IF NOT EXISTS`, with no general migration framework. |
| Concurrency | Keep writes short; do model inference and HTTP requests outside write transactions. | Current vector save computes its embedding before its write transaction. |
| Busy handling | Use consistent timeouts and report lock failures; do not retry arbitrary writes indefinitely. | The vector adapter sets a 5-second busy timeout; settings are not yet shared by all adapters. |
| UI responsiveness | Run database, model, and network work off the Swing event thread. | Agent uses `SwingWorker`; other modules need their own wiring. |
| Resource ownership | Application composition owns long-lived providers; a feature must not close a provider shared by other features. | Agent's store currently owns its embedding provider and closes it at JVM shutdown. |

Per-instance synchronization in `SqliteVectorDataAccess` does not serialize every
DAO or process using the database. Multi-module transaction and concurrency tests
are still needed as the other adapters are built.

## 4. Domain persistence contracts — proposed

These examples give teammates a starting point for agreeing on their boundaries.
**They are not the contents of the current empty interfaces.** Confirm entity
fields, required operations, ordering, missing-record behavior, and time types
with the owner of each use case before implementing them.

### Notes

```java
// Proposed additions to NoteDataAccessInterface; not implemented.
void save(Note note);
Optional<Note> findById(String id);
List<Note> findAll();
boolean deleteById(String id);
```

Use cases construct/update a `Note` and pass it to persistence. The DAO stores
structured note fields; it should not ask a chat model to interpret a save request.
Note titles, content, timestamps, and any tags must first be defined in the entity
and agreed schema. Only include deletion if a use case needs it.

### Tasks

```java
// Proposed additions to TaskDataAccessInterface; not implemented.
void save(Task task);
Optional<Task> findById(String id);
List<Task> findAll();
```

The task-completion use case should apply the domain state change and persist the
result. A DAO should not decide whether a task is allowed to be completed.
Filtering by completion status or due date can be added once those fields and
query requirements are defined. An atomic state-update operation can be specified
if concurrent updates make full-entity saves unsuitable.

### Calendar events

```java
// Proposed additions to EventDataAccessInterface; not implemented.
void save(Event event);
Optional<Event> findById(String id);
List<Event> findOverlapping(Instant fromInclusive, Instant toExclusive);
```

`Instant` and the half-open range above are proposed conventions, not existing
entity choices. Agree on the time-zone policy, all-day events, and zero-duration
events first. For ordinary nonzero-duration events, overlap means
`event.start < toExclusive && event.end > fromInclusive`; testing only whether
an event starts inside the range would miss an event that spans the range.

### Weather

Weather access is a provider gateway rather than ordinary entity CRUD. Define its
query input (such as a resolved location) and returned `WeatherReport` before
adding methods to `WeatherDataAccessInterface`. Keep provider-specific JSON and
HTTP handling in `OpenMeteoWeatherClient` or its replacement.

A SQLite cache is optional future work. If added, define location keys, fetch
times, expiry, and whether stale results may be returned. A cache miss, an expired
entry, and an unavailable provider should have distinguishable behavior.

### Common method semantics

For the proposed domain interfaces:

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
SqliteVectorDataAccess.extensionIn(Path directory);
```

The constructor accepts `topK >= 1` and dimensions from 1 to 8192. The factory uses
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
| `memory` | Original memory text: `id`, `content`, `source`. |
| `memory_vectors` | sqlite-vec virtual table with `memory_id` and a 384-dimensional cosine vector. |
| `memory_embedding_config` | Model/preprocessing identity and dimensions used to create the index. |

sqlite-vec also manages internal shadow tables. Do not write those directly.
There is no declared foreign key between the current memory text/vector tables;
the adapter maintains consistency through its transaction.

Notes, tasks, events, and weather have no implemented database schemas yet. Their
owners should agree on entities and required queries before defining tables.
Keep domain fields in domain tables rather than encoding all business data in
`memory.content`. Coordinate any schema change with other users of the shared
file; changing a table must not silently break another module.

See [database setup and maintenance](../database/README.md) for the current SQL,
asset versions, and manual vector rebuild procedure. Dropping/rebuilding derived
vectors must preserve source text and domain records.

## 8. Configuration and application composition

| Setting | Default | Consumers |
| --- | --- | --- |
| `SQLITE_DB_PATH` | `database/app.db` | Existing SQLite factories; should also configure future domain adapters. |
| `LOCAL_SEARCH_DIR` | `database/local-search` | Local semantic-search factory only. Ordinary domain CRUD should not require it. |

Factories read environment variables first, then root `.env`, then defaults;
blank values fall through. Paths are relative to the working directory. The
current `.env` reader supports unquoted `KEY=value` lines and full-line comments,
not shell expansion or inline comments.

**Proposed composition for additional modules:** resolve shared database settings
in `AppBuilder`, create the needed domain adapters, and pass each adapter through
its use-case interface. Create the semantic-search provider only for consumers
that need it. A read-only feature should not acquire unrelated write or embedding
operations merely because the application uses a shared database.

**Current composition:** `AppBuilder` only wires the implemented Agent path and
registers a shutdown hook for its `SqliteVectorDataAccess`. It does not yet
construct Notes/To-do/Calendar/Weather data-access implementations.

For semantic-search assets, run once from the repository root:

```sh
python3 database/setup_local_search.py
```

The model and tokenizer download is about 135 MB; the native extension and Maven
runtime dependencies are additional. Python is needed only for setup. See
[platform requirements](../database/README.md#setup) before using the native stack
on a different machine. No database login or embedding API key is required.
The chat and future weather gateways have separate network/configuration needs.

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
mvn -DlocalSearchTests=true test
# If model assets are stored elsewhere:
mvn -DlocalSearchTests=true -DlocalSearchDir=/absolute/path/local-search test
```

Default tests require no downloaded model. The explicit integration flag runs
real sqlite-vec and local multilingual model tests using temporary databases.
Existing coverage includes memory upsert/reopen, vector backfill, model mismatch,
invalid vectors, and Chinese/English retrieval. It does not establish correctness
for the unimplemented domain adapters or their future shared transactions.

Only macOS arm64 with Java 11 has been exercised for the complete native search
stack in this change. Current semantic retrieval has no chunking, relevance
threshold, reranker, domain filters, or public delete method. Relevant results
can rank below other related memories; treat them as candidate context.
