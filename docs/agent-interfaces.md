# Agent interfaces


## Flow

AgentPanel -> AgentController -> AgentInputBoundary (AgentInteractor)
AgentInteractor -> AgentDataAccessInterface   (findRelevant, save)
AgentInteractor -> AgentOutputBoundary (AgentPresenter) -> AgentViewModel -> AgentPanel
```


## Use case layer (`use_case.agent`)

### `AgentInputBoundary`

```java
void execute(AgentInputData agentInputData);
```

Implemented by `AgentInteractor`.

### `AgentInputData`

| Field | Meaning |
| --- | --- |
| `userMessage` | Text typed by the user. |
| `effort` | `low`, `medium`, `high`, or `""` for the model default. |


### `AgentOutputBoundary`

```java
void prepareSuccessView(AgentOutputData agentOutputData);
void prepareFailView(String errorMessage);
```

Implemented by `AgentPresenter`.

### `AgentOutputData`

| Field | Meaning |
| --- | --- |
| `model` | Model that produced the reply. |
| `errorMessage` | `null` on success. |

`isSuccess()` returns true when `errorMessage` is null or blank.

### `OpenAiGateway`

```java
OpenAiResponse complete(OpenAiRequest request);
```



### `AgentDataAccessInterface`

```java
void save(Memory memory);
List<Memory> findRelevant(String query);
```

| Implementation | Settings | Notes |
| --- | --- | --- |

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
   ```
   Earlier notes that may be relevant:
   - [<source>] <content>

   User message:
   <message>
   ```

## Interface adapters (`interface_adapter.agent`)

| Class | Public methods |
| --- | --- |
| `AgentController` | `execute(String userMessage, String model, String effort)` |
| `AgentPresenter` | Success sets `response`, `model`, and clears `errorMessage`. Fail sets `errorMessage` only. |
| `AgentViewModel` | Getters and setters for `response`, `model`, `errorMessage`, all `""` by default. |

## Models and effort


| Model | Endpoint | Effort field |
| --- | --- | --- |
| `gemini-3.8-flash` | `{root}/v1beta/models/gemini-3.8-flash:generateContent` | `generationConfig.thinkingConfig.thinkingLevel` (`LOW`/`MEDIUM`/`HIGH`) |

Every request sends `Authorization: Bearer <key>`. Timeout is 300 seconds.


| Setting | Keys, in order |
| --- | --- |
| API key | `OPENAI_ADAPTER_KEY`, `OPENAI_API_KEY` |
| Base URL | `OPENAI_BASE_URL`, `SOL_MODEL_URL`, `OPUS_MODEL_URL`, `GEMINI_MODEL_URL` (default OpenAI) |


