# JERO AI — Android Assistant

JERO AI is a native Android personal assistant built with Kotlin and Jetpack Compose.

## Android application

All application source code and build configuration live in `android/`.

- **Neural Core:** central local-first knowledge engine with persistent SQLite storage, knowledge-node metadata, retrieval, feedback records and provider interfaces.
- **Expandable knowledge architecture:** initial logical design target of 10^21 nodes, with no fixed architectural ceiling. This is not pre-created or provisioned storage.
- **Floating assistant:** user-enabled overlay bubble and compact panel.
- **Local memory:** private on-device knowledge storage with save and recall controls.
- **AI reasoning and embeddings:** adapter interfaces are ready; a real language model and embedding provider still need to be connected.
- **Offline inference, voice, document intelligence, online AI and device dashboard:** subsequent integration stages.

## Build

The project uses Gradle, Android Gradle Plugin, Kotlin and Java 17. Open the `android/` directory in Android Studio, or use the GitHub Actions workflow at `.github/workflows/android.yml` to build a debug APK.

## Current status

The Neural Core foundation has a persistent SQLite knowledge-node store, optional embedding storage, an indexed SQLite inverted-token lexical search table, bounded keyset paging, feedback recording, and explicit model-provider interfaces. Semantic retrieval now uses a local multi-table random-hyperplane locality-sensitive hashing (LSH) index to generate candidates, then reranks them with cosine similarity. The in-memory LSH index is rebuilt from saved embeddings at engine startup and updated when nodes are inserted, changed or deleted. Candidate lookup probes each table's exact bucket and all one-bit neighbouring buckets, ranks candidates by the number of independent bucket probes that support them (with stable ID tie-breaking), then cosine-reranks the selected candidates. Exact paged search is used when the candidate set is empty or below a low-coverage threshold. Deterministic tests measure Recall@10 against exact cosine ranking on seeded corpora and check candidate-set boundedness at 1,024 and 4,096 nodes; these are regression guards, not universal quality guarantees or latency benchmarks. LSH remains approximate, and representative Recall@K/latency/memory benchmarks across real embedding models and corpus sizes are still required. This is not a distributed vector service. The app includes a panel to add and search stored knowledge.

The core is not yet a trained foundation model and does not autonomously learn model weights. A language-model provider and embedding model must be connected before semantic vector search or generated reasoning is active. The Android build must pass and the app must be tested on a physical device before release.

## Device constraints

The first target device has limited physical RAM, so offline model selection will prioritize small quantized models and CPU-friendly inference. Virtual RAM is not treated as a substitute for physical RAM. Large-scale vector infrastructure must be hosted separately rather than placed on the phone.

## Privacy and security

- Local knowledge is stored in app-private SQLite storage.
- Overlay permission is requested from the user and is optional.
- Online AI integration will be opt-in.
- Provider secrets must never be embedded in the APK.
- Knowledge review and deletion controls are required as the memory interface matures.

## Roadmap

1. Verify the Neural Core foundation, including database migration and indexed recall.
2. Benchmark and tune approximate-nearest-neighbour retrieval (Recall@K, latency and memory) across embedding dimensions and corpus sizes.
3. Connect a language model for reasoning and planning.
4. Integrate the core with the floating assistant and memory interface.
5. Add document ingestion, voice and feedback evaluation.
6. Add optional online AI providers securely.
7. Add device and resource monitoring.
8. Test, document and release the APK.
