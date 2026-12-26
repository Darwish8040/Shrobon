# Third-party licenses

Shrobon uses the following build tools and libraries. Their copyrights remain
with their respective authors.

| Component | License |
| --- | --- |
| Android Gradle Plugin | Apache License 2.0 |
| Kotlin and the Kotlin Compose compiler plugin | Apache License 2.0 |
| AndroidX Core, Activity, Lifecycle, Navigation, DataStore, Compose, and test libraries | Apache License 2.0 |
| Material 3 for Compose | Apache License 2.0 |
| Oboe realtime audio library | Apache License 2.0 |
| DeepFilterNet source and official DeepFilterNet3 model | MIT or Apache License 2.0 |
| Tract ONNX inference runtime and Rust DSP dependencies | Their respective open-source licenses, pinned by `native/deepfilter-bridge/Cargo.lock` |
| GTCRN | [MIT](app/src/main/assets/GTCRN-LICENSE.txt) |
| ONNX Runtime | [MIT](app/src/main/assets/ONNXRUNTIME-LICENSE.txt) |
| JUnit 4 | Eclipse Public License 1.0 |

DeepFilterNet is pinned to source commit
`d375b2d8309e0935d165700c91da9de862a99c31`. The bundled official
`DeepFilterNet3_onnx.tar.gz` model is 7,983,136 bytes with SHA-256
`c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616`.
The upstream combined, MIT, and Apache notices are preserved in
`third_party/deepfilternet/`.

## Nira

The learned parameters in `nira_quality.onnx` come from the supplied Quality model. The repository MIT license does not grant rights to those parameters. See [model provenance](docs/nira-integration.md).
