# CameraTransfer

Strictly offline Android screen-to-camera file transfer using **Fountain Codes (Zero-ACK Erasure Coding)**, **per-frame color calibration**, and **real-time perspective homography**.

Send real files (configs, keys, images, documents, encrypted archives, small APKs/binaries) from Phone A's screen to Phone B's camera with **no Wi-Fi, no Bluetooth, no NFC, and no cables**.

## Screenshots

| Light | Dark |
| :---: | :---: |
| <img src="docs/screenshots/home-light.png" width="260" alt="CameraTransfer Light theme" /> | <img src="docs/screenshots/home-dark.png" width="260" alt="CameraTransfer Dark theme" /> |

## How it works

1. **Zero-ACK Fountain Codes (`codec/FountainEncoder.kt`, `FountainDecoder.kt`)**
   Systematic Luby Transform (LT) code with a Robust Soliton degree distribution and on-the-fly **GF(2) Gaussian Elimination** solver. Even when the camera loses 30–75% of frames from shake, reflections, or rolling shutter, the file reconstructs 100% intact once rank reaches `K`.
2. **Real-Time Perspective Homography (`codec/FinderDetector.kt`, `Homography.kt`)**
   Pure-Kotlin adaptive thresholding + 1:1:3:1:1 finder detection resolves all 4 corner anchors and solves a 3×3 DLT perspective transform every frame with automatic 0°/90°/180°/270° rotation detection.
3. **Per-Frame Color Calibration (`codec/ColorCalibrator.kt`, `ColorPalette.kt`)**
   Repeated palette swatches along all 4 outer edges compensate continuously for screen brightness, white balance drift, Night Shift, and uneven glare gradients using inverse-distance spatial weighting in chroma-weighted YCbCr space.
4. **Inner Protection & Integrity (`codec/ReedSolomon.kt`, `Crc32C.kt`, `PayloadEnvelope.kt`)**
   Byte-interleaved Reed-Solomon over GF(2^8) repairs localized glare spots inside each frame. CRC-32C rejects any residual damaged packet before touching the Fountain solver. Optional Deflate compression and AES-256-GCM passphrase encryption (PBKDF2WithHmacSHA256) wrap every transfer alongside a plaintext SHA-256 hash.

## Optical profiles & honest transfer times

Calculated directly from `MatrixLayout` + `TransferProfile` (`1 MB = 1,048,576 B`, before Deflate compression):

| Profile | Palette | Grid | Payload / frame | Target FPS | Rate (0% loss) | Rate (35% drop) | 100 KB (0% / 35% drop) | 1 MB (0% / 35% drop) | Single-stream max (`K ≤ 2,048`) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| **Robust** | 4 colors (2 b/cell) | 32×32 | 100 B | 10 FPS | **0.98 KB/s** | 0.63 KB/s | ~1m 42s / ~2m 37s | ~17.5m / ~26.9m | ~200 KB |
| **Balanced** | 4 colors (2 b/cell) | 44×44 | 272 B | 14 FPS | **3.72 KB/s** | 2.42 KB/s | ~27s / ~41s | ~4.6m / ~7.1m | ~544 KB |
| **Turbo** | 8 colors (3 b/cell) | 48×48 | 512 B | 15 FPS | **7.50 KB/s** | 4.88 KB/s | ~13s / ~21s | ~2.3m / ~3.5m | ~1.00 MB |

*(Real-world speed depends on camera autofocus, screen glare, and ambient lighting. With **Deflate compression** enabled, text/JSON/code/logs shrink 3–5× so transfers finish much faster — e.g. a 1 MB text file often sends in under a minute on Turbo. Multi-group chunking for files beyond `2,048` blocks is not implemented yet.)*

## Privacy & strict air-gap guarantees

- `AndroidManifest.xml` declares **only `CAMERA`** — no `INTERNET`, no `ACCESS_NETWORK_STATE`, no Bluetooth, no NFC, no broad storage permissions.
- Files are read/written exclusively through Android's Storage Access Framework (`OpenDocument` / `CreateDocument`).
- Camera stops immediately in `onStop()`.
- Transfer logs stay in memory only and never persist file contents or passphrases.

## Build & test

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

Package name: `com.karuhundeveloper.cameratransfer`
