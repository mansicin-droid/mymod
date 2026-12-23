# Third-Party Notices

This project is designed for personal integration with:

1. **MTS Exolve Android Voice Demo** (`https://github.com/mtsexolve/android-voice-demo`)
   - Exolve Voice SDK is distributed via GitHub Packages (`https://maven.pkg.github.com/mtsexolve/mobile-voice-sdk`).
   - Do not commit GitHub tokens or SIP credentials; supply `EXOLVE_TOKEN` via GitHub Actions Secrets.
   - Preserve the upstream repository's license and SDK terms when bundling `com.exolve:voicesdk`.

2. **Tailscale for Android** (`https://github.com/tailscale/tailscale-android`)
   - Licensed under BSD-3-Clause (retain upstream `LICENSE` and copyright notices when embedding `libtailscale` / Go core).
   - No mock or stub VPN service is included in this repository.
