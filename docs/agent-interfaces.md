# Agent interfaces

The agent use case sends one user message to a chosen model, adds relevant
memories to the prompt, runs any requested tools, and saves the turn.

## Flow

```text
AgentPanel -> AgentController -> AgentInputBoundary (AgentInteractor)
AgentInteractor -> AgentDataAccessInterface   (findRelevant, save)
AgentInteractor -> AgentToolRegistry          (getDefinitions, execute)
AgentInteractor -> OpenAiGateway              (complete / stream)
AgentInteractor -> AgentOutputBoundary (AgentPresenter) -> AgentViewModel -> AgentPanel
                      ^ OpenAiStreamListener (chunks)
```

`AppBuilder` and `TodoAgentToolFactory` assemble the feature boundaries.
`AgentInteractor` orchestrates each turn through use-case interfaces and owns bounded
conversation state; transport, rendering and provider JSON stay outside the use case.

## Agent SOLID boundaries (2026-11-30)

| Principle | Implementation | Verification |
| --- | --- | --- |
| Single responsibility | `AgentInteractor` coordinates a turn; `StudyAgentPrompt` builds context; `ConversationHistory` owns bounded history; `ReviewedToolSession` manages review/deduplication. `OpenaiClient` transports HTTP while `OpenAiProtocol`, `GeminiProtocol` and `ClaudeProtocol` own their wire formats. | Existing chat, streaming, tool and creation-flow regression tests remain in place. |
| Open/closed | Inject `ModelProtocolResolver`, `AgentPrompt`, `AgentToolPolicy` or `DefaultModelSelector`. Registration/configuration supplies new protocols and reviewed tools without editing the orchestration loops. | A fourth protocol runs through a local HTTP server using the unchanged client; a new reviewed event tool confirms/discards and deduplicates through the unchanged Agent. |
| Liskov substitution | Protocols return the same provider-neutral response type; malformed/empty/error responses fail consistently. Synchronous gateways have a documented single-chunk streaming fallback. | Parameterized shared protocol contracts plus gateway fallback tests preserve text, tool calls and failure semantics. |
| Interface segregation | Request execution, output presentation, review, tool dispatch, model configuration, model selection and embedding have separate purpose-specific interfaces. Tool adapters receive factories typed to each use case's own input/output boundary. | Compilation and architecture checks reject adapter dependencies on concrete Interactors. |
| Dependency inversion | `TodoAgentToolFactory` creates concrete Todo Interactors in `app`; adapters only invoke injected boundaries. The memory store receives a `MemoryEmbedding` port. Swing never imports concrete network/database adapters. | Eight architecture rules, including Agent I/O isolation and protocol/transport separation. |

`AgentRequestRunner` owns background execution and delivers exactly one completion
on Swing's EDT. Panels retain layout and control state; `NoteAgentPrompts` and
`CreationDraft` translate note commands and editable fields without Swing dependencies.
`MarkdownTranscript` renders chat, and `ChatCreationReview` bridges the worker to the
editable card. Settings persistence remains separate from model-default selection.

To add a provider, implement `data_access.agent.ModelProtocol`, register it with a
`ModelProtocolRegistry` (or supply a resolver), and inject it into `OpenaiClient`.
To add a reviewed tool, register its executor and supply an `AgentToolPolicy` requiring
review; provide the corresponding review UI if it needs a new form. The current draft
card deliberately supports note and task fields only. Tests use an injected review
handler for the extension example; the separate Calendar UI uses its own event use cases.

Local HTTP fixtures verify format compatibility, not live provider availability.
Local semantic search remains behind its existing port; optional native tests require
installed E5/sqlite-vec assets. See [quality evidence](quality.md).

## Use case layer (`use_case.agent`)

### `AgentInputBoundary`

```java
void execute(AgentInputData agentInputData);
default void clearConversation() { }
```

Implemented by `AgentInteractor`. `clearConversation()` clears its recent in-memory
conversation context, not persisted semantic memories.

### `AgentInputData`

| Field | Meaning |
| --- | --- |
| `userMessage` | Text typed by the user. |
| `model` | Model id, for example `gpt-6.1-sol` or `deepseek-chat`. |
| `effort` | `low`, `medium`, `high`, or `""` for the model default. |
| `creationReview` | Optional request-scoped `AgentCreationReview`; creation tools are rejected without a review handler. |

Constructors: `AgentInputData(userMessage, model)` sets effort to `""`;
`AgentInputData(userMessage, model, effort)`;
`AgentInputData(userMessage, model, effort, creationReview)`.

`AgentCreationReview.review(AgentToolCall)` runs on the Agent worker and returns the
user-edited call, or null to discard it. `completed(AgentToolResult)` receives the raw
save outcome before reviewed fields are appended to the model-facing result. The view
uses a successful task result's ID to refresh My day. The task tool already persists
the reviewed deadline with the task. Call ID and tool name must be preserved; changing them rejects the draft.

### `AgentOutputBoundary`

```java
void prepareSuccessView(AgentOutputData agentOutputData);
void prepareFailView(String errorMessage);
```

Implemented by `AgentPresenter`.

### `AgentOutputData`

| Field | Meaning |
| --- | --- |
| `response` | Final model reply (or `"Done."` after successful tools with no text). |
| `model` | Model that produced the reply. |
| `errorMessage` | `null` on success. |

`isSuccess()` returns true when `errorMessage` is null or blank.

### `OpenAiGateway`

```java
OpenAiResponse complete(OpenAiRequest request);
default boolean supportsImages(String model) { return true; }
```

Implemented by `data_access.OpenaiClient`. Expected connection, HTTP and malformed-response
failures return `OpenAiResponse.failure(...)`; unexpected worker exceptions are reported
once by `AgentRequestRunner`, without reusing a previous response.

`AgentInteractor` queries `supportsImages(model)` once per turn to reject new
attachments or omit earlier images when using a text-only model. It does not
inspect provider names. Omission applies only to the outgoing request: switching
back to an image-capable model retains the original images in conversation history.

`OpenaiClient` delegates the capability to the same `ModelProtocolResolver` used
for requests. `ModelProtocol.supportsImages()` defaults to true for compatibility;
text-only protocols override it. For OpenAI-compatible endpoints, register
`new OpenAiProtocol(reasoningEffort, images)` to configure the two capabilities
independently. The default `deepseek-` registration uses `(false, false)`.
New text-only models or image-capable variants can be registered with their own
prefixes (longest prefix wins), without changing the interactor or HTTP transport.
Capability queries use local configuration and do not require credentials or network I/O.

`OpenAiRequest` holds `model`, a list of `AgentMessage`s, `effort`, and a list
of `AgentToolDefinition`s. The legacy `(model, userMessage[, effort])`
constructors still create one user message; `getUserMessage()` returns the last
user message.

`OpenAiResponse` is built with `success(content)`, `failure(errorMessage)`,
`toolCalls(content, calls)`, or `toolCalls(content, calls, rawContentJson)`.
It exposes `isSuccess()`, `getContent()`, `getErrorMessage()`,
`getToolCalls()`, `hasToolCalls()`, and `getRawAssistantContentJson()`.

### Streaming

`OpenAiGateway` also has:

```java
OpenAiResponse complete(OpenAiRequest request, OpenAiStreamListener listener);
```

`OpenAiClient` implements this with server-sent events:

- OpenAI/DeepSeek: `stream: true`, `data:` deltas with `delta.content` and
  `delta.tool_calls`; `[DONE]` ends the stream.
- Gemini: `:streamGenerateContent?alt=sse`, `candidates[].content.parts[]`
  text and `functionCall` parts.
- Claude: `stream: true`, content-block start/delta events; text, thinking,
  signature and tool-input deltas are accumulated; the raw assistant content
  blocks are preserved for the next tool turn.

`AgentInteractor` forwards chunks through
`AgentOutputBoundary.prepareStreamChunk(...)`; `AgentPresenter` fires
`AgentViewModel.STREAM_CHUNK`; both Swing panels append chunks on the EDT.
`MarkdownTranscript` re-renders the assistant messages as GitHub-flavored
Markdown with a short debounce and shows a streaming cursor, so headings,
lists, tables, task lists, strikethrough, inserted text, autolinks, footnotes,
images and code blocks appear formatted while text arrives. `MarkdownRenderer`
also converts `$...$`, `$$...$$`, `\(...\)` and `\[...\]` LaTeX spans into
JLaTeXMath images, and installs a confirmation-based handler for http(s) and
mailto links. Formulas and formatting render in both agent transcripts and the
Notes preview; raw HTML is escaped for safety. Gateways that only implement
the old `complete(request)` method fall back to one chunk containing the full
response. Tool calls are still accumulated and executed after the streamed
round. The final response is not duplicated when the UI has already received
the same streamed text.

### Tool types

```java
AgentToolCall       // id, name, argumentsJson
AgentToolResult     // callId, name, success, content
AgentToolDefinition // name, description, parametersJson (JSON Schema text)
AgentToolExecutor   // definition() + execute(call)
AgentToolRegistry   // getDefinitions() + execute(call)
```

`AgentToolDispatcher` (in `interface_adapter.agent`) implements
`AgentToolRegistry`; it routes by name, rejects duplicates, and converts
executor exceptions into failure results. See `agent-tools.md` for the Notes
tool contract.

### `AgentDataAccessInterface`

```java
void save(Memory memory);
List<Memory> findRelevant(String query);
```

| Implementation | Settings | Notes |
| --- | --- | --- |
| `SqliteVectorDataAccess` (used by both Agent panels) | `SQLITE_DB_PATH`, fallback `NOTES_DB_PATH`; `LOCAL_SEARCH_DIR` | Shares the Notes SQLite file, default `data/notes.db`. Local multilingual E5 embeddings and sqlite-vec cosine retrieval, at most 5 results. |
| `SqliteMemoryDAO` | Supplied `SqliteDatabase` | Existing text-only adapter; substring search, newest 20 matching memories. Retained for utility/test compatibility. |
| `SqliteDataAccess` | Shared database-path configuration | Text-only memory utility with `findById`; not the active semantic adapter. |
| `VectorDataAccess` | `VECTOR_DB_URL`, `VECTOR_DB_API_KEY` | Unused remote-client prototype. |

Run `java database/SetupLocalSearch.java` once before using semantic retrieval.
The model is loaded lazily in the Agent background worker. Existing memory rows
without vectors are indexed on first use. Both panels share one provider and
store; note CRUD remains independent of embedding files.

See [shared data access](data-access.md) and [database setup](../database/README.md).

## Entity (`entity`)

### `Memory`

| Field | Meaning |
| --- | --- |
| `id` | Unique id; the interactor uses a random UUID. |
| `content` | Saved text. |
| `source` | `user` or `assistant` for chat turns. |

## Interactor behaviour

`AgentInteractor.execute` trims every input, then:

1. Blank model: fail with `Choose a model.`
2. Blank message: fail with `Enter a message.`
3. `findRelevant(userMessage)`. If it throws: fail with
   `Could not load memories: <reason>` and skip the model.
4. Build messages: a system prompt plus the user prompt. With no memories the
   user prompt is the message alone. Otherwise:
   ```
   Earlier notes that may be relevant:
   - [<source>] <content>

   User message:
   <message>
   ```
5. Call `complete(...)` with the available tool definitions.
6. If the response has tool calls: append the assistant message (including the
   raw Claude content for replay), execute each call through the registry,
   append one grouped tool-results message, and call the model again.
   At most 5 tool rounds; otherwise fail with
   `The agent used too many tool steps.`
7. Tool failures are sent back as result content; the model can explain or
   retry.
8. On the final text, save the user message and the reply as two `Memory`
   objects. If saving throws: fail with the reply followed by
   `This reply was not saved: <reason>`.
9. Success view with the reply and model. If the final text is blank after
   tools succeeded, the reply is `Done.`

## Interface adapters (`interface_adapter.agent`)

| Class | Public methods |
| --- | --- |
| `AgentController` | `execute(String userMessage, String model, String effort)`, an overload with `AgentCreationReview`, and `clearConversation()` |
| `AgentPresenter` | Success sets `response`, `model`, and clears `errorMessage`. Fail sets `errorMessage` only. |
| `AgentViewModel` | Getters and setters for `response`, `model`, `errorMessage`, all `""` by default. |
| `AgentToolDispatcher` | `getDefinitions()`, `execute(AgentToolCall)`, constructor with a list of executors. |

## Models and effort

Both assistant panels offer `gpt-6.1-sol`, `gemini-3.8-flash`, `claude-opus-5-5`
and `deepseek-chat`. The editable model picker accepts gateway-specific IDs.
Both panels supply the fixed `medium` effort to the use case.
`OpenaiClient` resolves the protocol from the model ID:

| Model | Endpoint | Effort field |
| --- | --- | --- |
| `gpt-6.1-sol` / other | `{root}/v1/chat/completions` | `reasoning_effort` |
| `deepseek-*` | `{root}/v1/chat/completions` | omitted |
| `gemini-3.8-flash` | `{root}/v1beta/models/gemini-3.8-flash:generateContent` | `generationConfig.thinkingConfig.thinkingLevel` (`LOW`/`MEDIUM`/`HIGH`) |
| `claude-opus-5-5` | `{root}/v1/messages` | `output_config.effort`, adaptive thinking, `max_tokens` 16000 |

Every request sends `Authorization: Bearer <key>`. Timeout is 300 seconds.

Supported GPT-5 and GPT-6 models request the priority service tier. Supported
Claude models request Fast mode. An explicit rejection of the speed setting
before streaming output triggers one retry at standard speed. See the
[assistant guide](user-guide.md#assistant-images-and-defaults) for the eligible
models and fallback conditions.

`OpenaiClient.fromEnvironment()` reads system environment variables first,
then `.env`:

| Setting | Keys, in order |
| --- | --- |
| API key | `OPENAI_ADAPTER_KEY`, `OPENAI_API_KEY` |
| Base URL | `OPENAI_BASE_URL`, `SOL_MODEL_URL`, `OPUS_MODEL_URL`, `GEMINI_MODEL_URL` (default OpenAI) |

The GUI **Settings** dialog updates the shared `OpenaiClient` at runtime and
persists the values to `data/settings.properties` (gitignored, owner-only
permissions where supported). Saved GUI values override environment/.env at
startup; both agent panels use the same client, so a change applies to the
next request without a restart.

## Tool calling details

- OpenAI/DeepSeek: `tools` with function schemas; tool calls are read from
  `choices[0].message.tool_calls`; results are `role:"tool"` messages.
- Gemini: `functionDeclarations`; calls arrive as `functionCall` parts;
  results are `functionResponse` parts in one user content.
- Claude: `tools` with `input_schema`; calls arrive as `tool_use` blocks;
  results are `tool_result` blocks in one user message. The raw assistant
  content array is replayed so thinking blocks survive the loop.

The tool execution path is documented in `agent-tools.md`.


## Agent settings boundary

`SettingsController(AgentSettingsInputBoundary)` delegates to the Agent settings
use case instead of depending on concrete HTTP/file adapters. `AppBuilder` injects
`new AgentSettingsInteractor(openaiClient, appSettings)`. The input boundary exposes
`getApiKey`, `getBaseUrl`, `getDefaultModel`, and `save(apiKey, baseUrl)`.

The interactor depends on `ModelConfiguration` (active connection access) and
`AgentSettingsDataAccess` (durable `save`). These interfaces live in
`use_case.agent.settings`; `OpenaiClient` and `AppSettings` implement them.
Save trims the input, writes durable settings, then updates the active connection.
A storage exception propagates to the existing dialog and leaves active settings
unchanged. Blank base URL behavior remains compatible with the previous settings flow.
See [the class diagram and dependency rules](architecture.md#class-level-example-agent-configuration).
