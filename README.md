# DAM Prototype

A working prototype of a central asset management platform for internal applications. It covers the basic asset lifecycle: upload, AI metadata suggestion with human approval, versions, change events to Kafka, natural-language search, and what happens when Kafka or a consumer fails.

The target architecture uses AEM as a Cloud Service. AEM is licensed, so this prototype uses open-source stand-ins for AEM and keeps our own Integration Layer (Asset API and event services) as real code.

| Folder | What it is |
|---|---|
| `asset-platform/` | Spring Boot service: Asset API, event producer, event processor and sample consumers, plus a small UI |
| `docker-compose.yml` | Kafka, Postgres and S3-compatible blob storage |
| `walkthrough/` | Browser-only architecture walkthrough of the full target design (no install needed) |

## Run it

You need **Java 17+** and **Docker** (Docker Desktop on Mac or Windows).

```bash
docker compose up -d                     # Kafka, Postgres, blob storage
cd asset-platform
./mvnw spring-boot:run                   # Windows: mvnw.cmd spring-boot:run
```

Open http://localhost:8080. API docs (Swagger UI): http://localhost:8080/swagger-ui.html. The first start downloads Maven dependencies, so it takes a few minutes.

To stop: `Ctrl+C`, then `docker compose down` (add `-v` to clear the data).

## How it maps to the target architecture

| Target (licensed / managed) | In this prototype |
|---|---|
| AEM blob storage and direct binary upload | S3-compatible storage (Adobe S3Mock). The API issues a signed upload URL; the client sends the file straight to storage |
| AEM repository: assets, metadata, versions | Postgres |
| Adobe I/O Events journal | `journal_event` table, written in the same transaction as the change. The row ID is the journal position |
| AEM Smart Tags | `KeywordMetadataSuggester`: **simulated**, behind the `MetadataSuggester` interface |
| AEM QueryBuilder search | `NaturalLanguageSearch`: **simulated** parsing over Postgres. It also shows the equivalent QueryBuilder query |
| Kafka | Real Apache Kafka (KRaft, single node) |

```
App / UI ──► Asset API ──► rules ──► signed URL ──► App uploads file directly to blob storage
                │                                            │
                └── complete ◄───────────────────────────────┘
                       │  (asset + version + journal row, one transaction)
                       ▼
               Journal ──► Event producer ──► assets.raw ──► Event processor ──► assets.business
                           (position saved                  (filters technical      │
                            after Kafka ack)                 events, maps to         ├─► Product app ──► retries ──► assets.business.DLT
                                                             AssetCreated /          └─► Search index
                                                             AssetUpdated /
                                                             AssetDeleted, key = asset ID)
```

## Main code

| Class | Role |
|---|---|
| `asset/AssetController`, `AssetService` | Asset API: upload (same name = new version), metadata, tags, delete |
| `asset/BusinessRules` | Required metadata, allowed file types, size limit, file name |
| `storage/BlobStorage` | Signed upload and download URLs, size check |
| `events/Journal`, `JournalProducer` | Journal and producer. Position is saved only after Kafka confirms (at-least-once) |
| `events/EventProcessor` | Raw → business events |
| `consumers/ProductAppConsumer`, `ConsumerConfig` | Example consumer; on failure: retry twice, then the dead letter topic |
| `consumers/SearchIndexConsumer`, `DeadLetterMonitor` | Second consumer, and an alert on dead letters |
| `ai/KeywordMetadataSuggester` | Simulated AI suggestion |
| `search/NaturalLanguageSearch` | Simulated natural-language search (ignores spaces, matches partial words) |
| `activity/EventFeed`, `OpsController` | Demo view only: the business events panel and the Kafka status line |

## API

Live and clickable in Swagger UI at http://localhost:8080/swagger-ui.html ("Try it out" calls the running API).

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/assets/uploads` | Check rules and return a signed upload URL. Same file name as an existing asset (in `/content/dam/assets`) = next version of that asset (same asset ID) |
| POST | `/api/assets/{id}/versions/{v}/complete` | Confirm the file is in storage; asset or new version becomes current; event. If a check fails here, the file (and a new asset) is deleted |
| GET | `/api/assets`, `/api/assets/{id}` | List and fetch, with a signed download URL |
| GET | `/api/assets/{id}/suggestions` | AI title, description and tags (simulated) |
| PUT | `/api/assets/{id}/metadata` | Person approves or edits the suggestion |
| PATCH | `/api/assets/{id}` | Add tags |
| DELETE | `/api/assets/{id}` | Delete with all versions |
| POST | `/api/search` | Natural-language search |
| GET | `/api/ops/status`, `/api/ops/events` | Demo / ops: journal and saved position, events waiting, Kafka reachable; business events for the demo view |

## Demo script (about 5 minutes)

Start from empty data: `docker compose down -v` then `docker compose up -d`.


1. **Upload.** Choose an image, fill in the title and product, leave Confidentiality empty, then Upload. The upload is rejected by the business rules (400). Pick Confidentiality and upload again. The upload trace shows the three real calls: `POST` to the Asset API (:8080) returns the asset ID and a signed URL, `PUT` sends the file straight to storage (:9090), `POST .../complete` makes it live. Tick "Step by step" to pause after each call and expand "Request / response" to show the JSON. The asset appears in card 4 and `AssetCreated` appears in the events panel.
2. **AI suggestion.** Edit the suggested tags and Approve. The metadata is saved and `AssetUpdated` follows.
3. **Search.** Try `latest running shoe campaign images`, or `blacklogo` to find `black_logo.png` (spaces ignored). Open "Equivalent AEM QueryBuilder query".
4. **New version.** Upload a file with the same name again (as in AEM). It becomes v2 of the same asset, with the same asset ID. History keeps v1 and v2, and `AssetUpdated` uses the same key, so it lands on the same partition.
5. **Kafka outage.** Run `docker compose stop kafka`, then add a tag in card 4. The change is saved and the events panel shows `Kafka: DOWN · 1 event waiting`. Run `docker compose start kafka`: the event arrives and it shows `UP · 0 events waiting`.

If asked about a failing consumer: the product app retries twice, then the message goes to the dead letter topic `assets.business.DLT` (`consumers/ConsumerConfig`).

## What is simulated

- **AI metadata suggestion:** keyword rules, not a model. In the target design this is AEM Smart Tags, and a person always approves.
- **Natural-language search:** synonyms and simple filters, not a semantic model.
- **Events panel and upload trace:** demo views only; step-by-step details go to the application log.
- There is no status lifecycle (no draft or released): once uploaded, an asset is an asset. A file that fails a check is deleted.
- One folder (`/content/dam/assets`) and no owner app, to keep the demo simple.
- Security and authentication are left out.

Sample data is for demonstration only. Built with AI assistance.
