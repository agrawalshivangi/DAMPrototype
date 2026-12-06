# DAM Prototype · architecture walkthrough

An interactive prototype of a central asset management platform for internal applications. It shows how one asset moves through the architecture: upload, metadata review, versions, change events, search, and what happens when something fails.

Everything is simulated in the browser. No real AEM, Adobe I/O Events or Kafka is called, and nothing leaves the page.

## Run it

Open `index.html` in any modern browser. There is no build step, server or dependency.

## Architecture shown

```
Upload app → Asset API (ours) → AEM as a Cloud Service → Adobe I/O Events journal
                 │                      │                          │
                 └→ Blob storage ←──────┘ (direct binary upload)    ↓
                                                         Event producer (ours) → Position store
                                                                   ↓
Consumers ← Kafka business topic ← Event processor (ours) ← Kafka raw topic
(Product app, Search index, Campaign portal)   └→ Dead letter queue
```

- **AEM as a Cloud Service** stores assets, metadata and versions, and runs Smart Tags. Standard features, configured, not built.
- **Integration Layer (what we build):**
  - **Asset API:** one entry point for every app. It checks business rules and starts AEM's direct binary upload, but never carries the file.
  - **Event producer:** reads the Adobe I/O Events journal and saves its position only after Kafka confirms.
  - **Event processor:** filters technical events and maps the rest to `AssetCreated`, `AssetUpdated` and `AssetDeleted`, keyed by asset ID.
- **Kafka** (run by the platform team) delivers events to any app that subscribes.

## Screen layout

- **Metrics:** assets, journal position, saved position, event lag, Kafka status, business messages, dead letter queue.
- **Scenarios:** pick one and press **Run scenario**. Each says what it proves.
- **Live architecture:** the active component and connection light up at each step.
- **Trace:** every step with time, component, status and duration.
- **Payload inspector:** click a trace step to see its request, response or event (realistic, simplified shapes).
- **AEM repository** and **Kafka business topic:** the current state after each scenario.

## Scenarios

| # | Scenario | What it proves |
|---|---|---|
| 1 | Upload: happy path | Business rules, then `initiateUpload` → chunks straight to blob storage → `completeUpload`. Smart Tags (with confidence) and a suggested title and description wait for a person to approve them. `AssetCreated`, then `AssetUpdated` after approval. |
| 2 | Upload rejected | Missing metadata, a blocked file type and a bad file name return `400`. Nothing reaches AEM; no event. |
| 3 | New version | `completeUpload` with `createVersion` keeps full history. `AssetUpdated` lands on the same partition, so events for one asset stay in order. |
| 4 | Kafka outage and replay | Kafka goes down; uploads and edits still work. The producer does not move its journal position, so the lag grows. When Kafka is back, the backlog is replayed in order with nothing lost. |
| 5 | Consumer fails | The product app fails three retries and the message goes to the dead letter queue. Search and the campaign portal carry on. |
| 6 | Natural-language search and fetch | A plain-language question is turned into an AEM QueryBuilder query (the semantic layer is simulated). The best match is fetched by asset ID, so no app keeps its own copy. |

Suggested live demo, about 4 minutes: **1 → 4 → 6**. Keep 2, 3 and 5 for questions.

## What is simulated

| Simulated | Note |
|---|---|
| AEM, blob storage, I/O Events, Kafka | In-memory state; **Reset demo** clears it |
| API and event payloads | Realistic shapes, simplified |
| Smart Tags and the suggested title and description | Fixed suggestions for the demo asset |
| Natural-language search | Keyword and synonym matching on sample assets, translated to a real-looking QueryBuilder query |

Sample data is for demonstration only. Built with AI assistance.
