# AGENTS.md — GAN 16 UI Android Smart Cube Trainer

## Project Mission
Build a flagship-grade native Android Rubik's Cube training app ("CubeFlow") designed specifically for the **GAN 16 ui Maglev MAX (Minions Edition)** smart cube (BLE encrypted protocol + 360° high-frame-rate gyroscope + custom translucent Minions color scheme).

## Non-Negotiable Architecture & Tech Stack
- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (overridden strictly by `DESIGN.md` Apple Flat tokens).
- **Min/Target SDK:** `minSdk = 26`, `targetSdk = 35`, Kotlin 2.x, Gradle Kotlin DSL.
- **3D Rendering:** Native OpenGL ES 3.0 (`GLSurfaceView` hosted in Compose `AndroidView`). Do NOT use heavy external 3D engines or WebView/Three.js.
- **DI:** Clean manual dependency injection (`AppContainer` in `Application`) to avoid KSP/Hilt annotation-processor breakage.
- **Persistence:** Room DB (solves, move replays, SRS algorithm stats) + Jetpack DataStore Preferences (color schemes, calibration, settings).
- **Networking:** OkHttp + Kotlinx Serialization (GitHub Releases API for auto-update).
- **UI Language:** Vietnamese (`values/strings.xml` default Vietnamese) with an optional English toggle (`values-en/strings.xml`).

## Critical Engineering Rules
1. **Strict Separation of Cube Logic vs. Visual Colors:**
   - Core cube state, scramble generator, move parser, CFOP analyzer, and algorithm engine MUST operate exclusively on canonical face IDs (`U, D, F, B, L, R`).
   - Custom color schemes (including GAN 16 UI Minions) apply ONLY in the 3D renderer and UI hint layer.
2. **BLE Protocol Accuracy:**
   - NEVER invent BLE service UUIDs, characteristic UUIDs, or encryption keys.
   - Port the GAN Gen2/Gen3/Gen4 decryption (AES-128-CBC with MAC-derived key/IV), move event parser, facelet state sync, battery parser, and quaternion gyro parser directly from `docs/ble-reference/` (from `poliva/smartcube-web-bluetooth`).
3. **Hardware Abstraction & Testability:**
   - Define a clean `SmartCubeConnection` interface (`moves: Flow<CubeMoveEvent>`, `gyro: Flow<Quaternion>`, `facelets: Flow<String>`, `battery: StateFlow<Int?>`, `connectionState: StateFlow<ConnectionState>`).
   - Provide BOTH `GanBleCubeConnection` (real Android BLE) and `MockGanCubeConnection` (virtual cube + test simulator).
4. **Quaternion & Touch Math:**
   - Never fight touch input against gyro input. Always compose:
     `finalRotation = userCameraOrbit * gyroCalibrationOffset * slerpedLiveGyro`
5. **Verification Gate:**
   - Before concluding ANY task or phase, run `./gradlew assembleDebug testDebugUnitTest` and fix all compilation or unit-test failures.


## Release workflow
After each completed code change, run the verification gate above, review the diff, commit the project changes and push to main on nhphung0/gan16-cube-trainer. The Release APK workflow increments the patch version, signs and publishes automatically. Do not create a manual tag. Monitor the run, fix failures and verify the published APK, checksum and update path before reporting the release. Keep local credentials and signing files out of Git.
