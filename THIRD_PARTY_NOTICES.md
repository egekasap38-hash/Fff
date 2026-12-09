# Third-party notices

BlackMan Ad AI remains licensed under GPL-3.0 (see the repository LICENSE).

## Bundled / linked build dependencies

- **YOLO11n skip-button model and adapted detector implementation** — sourced from [madeye/ad-skipper](https://github.com/madeye/ad-skipper), revision 2734cb1b3d4c82dc30d909ec6461f5bc3564f7b5, MIT License. The Java post-processing and JNI bridge in this project are adapted for the com.blackman.adai package. Original copyright and permission notice are in THIRD_PARTY_LICENSES/MAD-EYE-MIT-LICENSE.txt.
- **YOLO training/evaluation materials** — model training workflow and evaluation originate from [madeye/vlm-bench](https://github.com/madeye/vlm-bench), MIT License. Full notice: THIRD_PARTY_LICENSES/VLM-BENCH-MIT-LICENSE.txt.
- **ncnn Android Vulkan prebuilt** — Tencent ncnn release 20260526, BSD 3-Clause License. Full upstream license and third-party notices are in THIRD_PARTY_LICENSES/NCNN-LICENSE.txt. The build downloads the prebuilt package and links it into the local detector.
- **Google ML Kit Text Recognition** — com.google.mlkit:text-recognition:16.0.1; distributed under Google's applicable SDK terms. It is used for on-device OCR.

## Design references (no source files copied)

The following projects were inspected for approaches to accessibility matching, custom per-app rules, screen-coordinate rules, OCR and safe click validation. Their source code is not bundled in this repository:

- [zfdang/Android-Touch-Helper](https://github.com/zfdang/Android-Touch-Helper) — MIT.
- [LGH1996/TapClick](https://github.com/LGH1996/TapClick) — GPL-3.0.
- [GuoXiCheng/SKIP](https://github.com/GuoXiCheng/SKIP) — GPL-3.0.
- [kunkai2002/splash-clean](https://github.com/kunkai2002/splash-clean) — GPL-3.0.

The app's own source remains GPL-3.0. Retain this notice and the referenced license files when redistributing builds.


## Embedded Wireless ADB implementation

- **ADB pairing and protocol implementation** — adapted from [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku), Apache License 2.0. The Android pairing flow uses the upstream SPAKE2/TLS design and ADB protocol implementation, adapted for the BlackMan Ad AI package. Modified source files are under `app/src/main/java/moe/shizuku/manager/adb/` and `app/src/main/cpp/adb_pairing.cpp`. The Apache-2.0 license text is included at `THIRD_PARTY_LICENSES/SHIZUKU-APACHE-2.0.txt`.
- **BoringSSL** — `io.github.vvb2060.ndk:boringssl:20250114`, used for SPAKE2 pairing.
- **Conscrypt** — `org.conscrypt:conscrypt-android:2.5.2`, used for TLS key export during ADB pairing.
- **Bouncy Castle** — `org.bouncycastle:bcpkix-jdk18on:1.80`, used for the local ADB client certificate.

The ADB pairing code is modified for this app and remains distributed under the applicable Apache-2.0 terms. The overall project remains GPL-3.0; third-party licenses remain in force for their respective components.
