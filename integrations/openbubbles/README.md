# OpenBubbles bridge build

This isolated build owns the phone transport, protocol, Java patch helpers, and host-linkage audit.
It uses the tested Android Gradle Plugin 8.9.2 / Kotlin 2.1.20 toolchain with JDK 17, Android SDK 35,
build tools 35.0.0, and Python 3. The top-level patches template uses JDK 21 independently.

Use the stock **OpenBubbles 2.0.0, version code 20002309** base APK to derive the fixture.
The verified API 29 ARM64 and ARMv7 packages share the same base APK with SHA-256
`7fea82811efd343163687e09492b2dd8fa9756da7c9a30ae706f60144f41d909`.
Google Play also serves an API 32 ARM64 base with SHA-256
`c8d32737f143c3e4e1a441fd9932ad5571bee347207c4fa2a5790c50a27b922b`.
All six DEX files match across these variants. Keep each base with its matching configuration splits.

Use dex-tools 2.4 `d2j-dex2jar` against that base APK to generate a class JAR, then
`d2j-class-version-switch 8 input.jar work/openbubbles-classes-v52.jar` to produce `work/openbubbles-classes-v52.jar`.
Archive byte hashes can differ if a converter embeds different ZIP timestamps; validate the original APK
and use the same converter/options when reproducing the recorded fixture.
These files are compile-only, ignored developer inputs. Do not commit or upload them with this project.

Run the tests and build commands in the repository README. `prepare-embedded.py` chooses only missing
dependency classes and rejects host/platform class overlap, unresolved members, conflicting definitions,
and unsupported resource integration. The stock classes are never merged into the MPE.
The template build uses the checked-in MPE and checks its source digest and checksum.
After any bridge/protocol/build-source change, rebuild and run `python verify-extension.py --refresh`.
The full Android helper tests require the local host fixture; ordinary CI runs the patch-structure tests,
earbuds harness, source-lock check, and Python audit tests without that fixture.

The `protocol` module is the same v4 contract as OB-wearos. Synchronize both copies on wire changes.
