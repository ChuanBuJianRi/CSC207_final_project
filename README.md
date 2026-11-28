# Team Project

Please keep this up-to-date with information about your project throughout the term.

The readme should include information such as:
- a summary of what your application is all about
- a list of the user stories, along with who is responsible for each one
- information about the API(s) that your project uses 
- screenshots or animations demonstrating current functionality

By keeping this README up-to-date,
your team will find it easier to prepare for the final presentation
at the end of the term.

## Database and bilingual memory search

Agent memories are stored locally in SQLite. Semantic retrieval uses sqlite-vec
and a local, quantized `intfloat/multilingual-e5-small` embedding model for Chinese
and English. Embedding and retrieval need no API key or database server. The
chat model still uses its separately configured API.

From the project root, download the pinned model and native extension once:

```sh
python3 database/setup_local_search.py
mvn -DlocalSearchTests=true test
```

Python 3.8+ is only needed for setup; the application runs in Java 11+.
The download is about 135 MB for the model and tokenizer, plus the small sqlite-vec
extension; Maven runtime dependencies need additional disk space. The default
SQLite file is `database/app.db`, created on the first memory operation.
Downloaded assets live in `database/local-search/`; both are ignored by Git.

Optional environment or `.env` settings (environment takes precedence):

```dotenv
SQLITE_DB_PATH=database/app.db
LOCAL_SEARCH_DIR=database/local-search
```

`mvn test` runs the default tests without downloading models. The explicit
`localSearchTests` flag also runs real sqlite-vec and bilingual model tests.
See [database setup](database/README.md), [data-access interfaces](docs/data-access.md),
and [Agent interfaces](docs/agent-interfaces.md).
