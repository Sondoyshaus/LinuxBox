# LinuxDroid by Sondoyshaus
1. `python3 fetch_proot.py`
2. Open the folder in Android Studio (JDK 17), let Gradle sync, run on an arm64 phone.
3. Tap a distro to download it, tap again to open. Long-press deletes.

Limits: command line only; no systemd, kernel modules or Docker. "root" is simulated.
The session ends when you leave the terminal screen with Back. targetSdk 28 means sideloading,
not Google Play. Arch may need `DisableSandbox` in /etc/pacman.conf and `pacman-key --init`.
PRoot is GPL-2.0 and Termux's terminal libraries have their own licences; check them before sharing builds.

Version 0.2 (paused for public updates until 2028).
Built with help from Gemini (other updates) and Claude (2028+ updates).