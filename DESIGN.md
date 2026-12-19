# Design

## Architecture

CameraTransfer is a single-module Kotlin + Jetpack Compose Android app built around a **zero-Android-dependency** pure-Kotlin optical & erasure-coding engine in `codec/`.

```text
app/src/main/java/com/karuhundeveloper/cameratransfer/
├── AirGapApp.kt             Restores saved optical profile
├── MainActivity.kt          CAMERA permission, SAF pick/save, lifecycle stop
├── codec/                   Pure Kotlin (ZERO Android imports, JVM unit-testable)
│   ├── GaloisField.kt       GF(2^8) primitive poly 0x11D
│   ├── ReedSolomon.kt       Systematic RS encoder + BM/Chien/Forney decoder
│   ├── Crc32C.kt            Castagnoli CRC-32C (0x82F63B78)
│   ├── PayloadEnvelope.kt   AGS1 envelope: optional Deflate + AES-256-GCM + SHA-256
│   ├── TransferProfile.kt   ROBUST / BALANCED / TURBO presets
│   ├── MatrixPacket.kt      16 B header + symbol + 4 B CRC-32C
│   ├── RobustSoliton.kt     SplitMix64 PRNG + Robust Soliton degree CDF
│   ├── FountainEncoder.kt   Shuffled systematic pass + rateless LT parity
│   ├── FountainDecoder.kt   On-the-fly GF(2) Gaussian Elimination + back-sub
│   ├── ColorPalette.kt      4-color & 8-color YCbCr-weighted palettes
│   ├── MatrixLayout.kt      7x7 finders, TL notch, 4-edge calib swatches, interleaving
│   ├── MatrixEncoder.kt     RS encode + byte interleave + cell bit-pack
│   ├── Homography.kt        DLT 3x3 solver (8x8 Gaussian elim w/ partial pivoting)
│   ├── FinderDetector.kt    Integral adaptive threshold + 1:1:3:1:1 + quad rotation
│   ├── ColorCalibrator.kt   Edge-swatch sampling + inverse-distance glare compensation
│   ├── MatrixDecoder.kt     End-to-end single-frame optical decoder
│   └── OpticalLoopback.kt   Synthetic perspective/glare/tint/drop end-to-end verifier
├── core/
│   ├── AppState.kt          Process-wide StateFlow for UI & analyzer
│   ├── TransferLog.kt       Memory-only ring buffer (100 entries)
│   ├── FileGateway.kt       SAF OpenDocument / CreateDocument helper
│   └── Prefs.kt             Saves only selected TransferProfile
├── camera/
│   ├── YuvFrameConverter.kt Zero-Bitmap rotated Y-plane + lazy RGB sampler
│   └── OpticalFrameAnalyzer.kt CameraX ImageAnalysis analyzer
├── ui/
│   ├── AirGapRoot.kt        Navigation, sheets, loopback runner, snackbars
│   ├── HomeScreen.kt        Dual Send/Receive cards, profile pill, session card
│   ├── SendSetupSheet.kt    SAF picker, Deflate/AES toggles, live time estimate
│   ├── TransmitScreen.kt    Full-screen max-brightness matrix streamer
│   ├── ReceiveScreen.kt     CameraX viewfinder, quad overlay, live block coverage
│   ├── ReconstructedSheet.kt Passphrase unlock, stats, SAF save
│   ├── HistoryScreen.kt     RX/TX/Loopback log + Transfer Inspector
│   ├── Sheets.kt            Menu, How-it-works, Clear dialog
│   ├── Components.kt        AirGapMark, ProfileSegmentedPill, BlockCoverageStrip
│   └── theme/Theme.kt       Cool slate-paper / obsidian-navy + Optical Indigo
└── util/Format.kt           Byte, duration, rate, timestamp formatters
```

## Honest algorithm note

The erasure code is a **Raptor-family Systematic LT Fountain Code with GF(2) Gaussian Elimination** (pure Kotlin, zero external patent-encumbered LDPC/RaptorQ dependencies). Overhead is typically **0–5%** even for small block counts (`K`).

## Visual identity

Distinct from sibling app `ToneDrop` (warm paper + acoustic teal):
- **Light**: matte neutral studio paper `#F5F5F2`, surface `#FFFFFF`, accent **Signal Vermilion** `#D1431B`
- **Dark**: obsidian carbon `#0C0D0F`, surface `#15161A`, accent **Signal Vermilion** `#F06A3E`
- Vivid calibrated RGB/CMY colors appear **only** inside the optical barcode matrix itself.
