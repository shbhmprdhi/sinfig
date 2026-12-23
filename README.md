# Sinfig • cellular signal finder

Set Jio as your data SIM. Hold the phone still and tap Set zero on a fresh signal report. Rotate slowly in place. +6 dB means received reference signal power increased by 6 dB from zero. Watch the sample age. The modem can pause updates. Pause at each angle for at least two seconds and wait for a new reading before judging it.

## Finding and returning to a direction

Hold in portrait until three fresh reports arrive after settling. Moving more than 4° from the sampling pose restarts collection. The app ranks each group by median RSRP, then median SINR and RSRQ when reported. It stores one record each for NR and LTE while open. Repeat at several angles. The modem may take time to send new reports.

Tap **Lock best direction** to freeze a copy of the current best. Follow the green arrow, adjust tilt, then raise or lower the right edge to match lean. Guidance accepts a difference of 4° on each axis. This tolerance does not guarantee compass accuracy. Check live power again once aligned. **Unlock and follow best** returns to the best for the currently reported network technology. The lock and best readings survive reopening. Clear saved angles when moving locations. The reference resets when switching between NR and LTE. Cell changes, reflections, your grip and network conditions can also change RSRP. This measures overall reception, not individual antenna gain or tower direction. No internet, location or analytics.

Build with bash build.sh, JDK 17 and Android SDK 36. Public main builds publish signed test APKs through GitHub Actions. Each build uses a new key. Uninstalling clears saved poses.
