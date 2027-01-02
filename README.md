# LinuxDroid by Sondoyshaus
<img width="1408" height="768" alt="Gemini_Generated_Image_f7d6f8b24440ecd2" src="https://github.com/user-attachments/assets/78f1c636-c002-48db-af35-c4a05ddc91fb" />


Run an Alpine Linux `proot` environment or any other distro with/and an XFCE desktop on Android using `termux-x11` / `LorieView`.

## Status (0.4)

### What's Working
- **Alpine Linux (`proot`):** Container setup and package configuration (`dbus-x11`, `libdisplay-info`, `xrdb`, and XFCE packages).
- **Native Libraries:** Bundled required shared libraries (including `libtalloc.so.2` and `libandroid-shmem.so`), resolving earlier linker (`CANNOT LINK EXECUTABLE`) and missing command (`code 127`) errors.
- **Session Startup Up to X11 Check:** `startxfce4` runs inside Alpine and invokes `xrdb` / D-Bus session startup.

### Known Issues
- **X11 Server Not Auto-Started on `:0`:** `CmdEntryPoint` launch and `ACTION_START` binder connection to `LorieView` are still being wired up. Running `DISPLAY=:0 startxfce4` currently fails with `Connection refused` / `Cannot open display` and exits with code `1` because no X11 server is actively listening on `:0` yet.

## Usage

1. Open the terminal in **LinuxDroid** and enter your Alpine `proot` environment.
2. Remove stale lock/socket files if needed:
   ```sh
   rm -f /tmp/.X0-lock /tmp/.X11-unix/X0
