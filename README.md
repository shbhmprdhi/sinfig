# Sinfig

A handheld cellular signal finder for Android 12–16. Set Jio as the mobile data SIM. Stay in one spot and rotate slowly, pausing at each angle. Keep the screen facing you when upright. The compass uses magnetic north. Saved directions describe your handset pose at this spot, not a tower bearing.

Android may report only LTE or withhold quality metrics. Signal reports can lag. Compare several downloads under similar conditions before trusting a peak. Optional tests contact speed.cloudflare.com and use mobile data. No location collection or analytics.

## Build

Run bash build.sh with JDK 17 and Android SDK 36. GitHub Actions builds on main for this public repo only. Each test APK uses a fresh signing key. Uninstall the previous build before installing a new one (this clears saved readings).
