# Safe Environment

**Safe Environment** is a powerful Xposed module designed to hide sensitive device states and bypass modern application integrity checks. It allows you to run apps that normally restrict usage on rooted devices, emulators, or environments without official Google Play Services.

## 🚀 Features

### 1. Environment Hiding
- **Root Hider**: Conceals the `su` binary and common root management files, directories, and execution attempts.
- **Developer Options Hider**: Masks the status of Developer Options and ADB debugging by intercepting system settings.

### 2. Deep Emulator Hiding
A minimalist, technical approach to bypass emulator detection without relying on specific brand spoofing.
- **CPU Architecture Redirection**: Intercepts `os.arch` and `Build` properties to report `aarch64` (ARM 64-bit) instead of `x86_64`, tricking Flutter and Unity apps.
- **Proc & Kernel Concealment**: Blocks access to `/proc/cpuinfo`, `/proc/version`, and other system files that leak emulator-specific traces (QEMU, VirtualBox, LDPlayer).
- **System Command Hijacking**: Intercepts shell commands like `uname` to ensure consistent ARM architecture reporting.
- **Boot Integrity Spoofing**: Reports a `locked` bootloader and a `green` verified boot state to satisfy basic security checks.

### 3. License & Integrity Bypass
Sophisticated protection layers inspired by *FuckGoogleLicense*, optimized for stability.
- **Triple-Layer PairIP Bypass**: Uses a combination of `ActivityThread` spoofing, `Instrumentation` redirection (with proper Context attachment), and `ClassLoader` interception to resolve `ClassNotFoundException` in apps protected by Google Play Integrity.
- **LVL Bypass**: Forces a valid `LICENSED` state for apps using the standard Google Play License Verification Library.
- **GMS & Installer Spoofing**: Reports that Google Play Services are authentic and forces installation source to `com.android.vending`.

## 🛠️ Requirements
- Android 9.0+ (API 28+)
- **LSPosed** (Zygisk) or **NPatch/LSPatch**.
- Recommended: **x86_64** emulator images for maximum compatibility with modern apps.

## 📥 Installation
1. Build the APK and install it on your device/emulator.
2. Enable the **Safe Environment** module in your Xposed Manager.
3. Select the target applications in the module's scope.
4. **Important**: Always **Force Stop** and **Clear Cache** of the target application before launching it for the first time with the module.

## ⚠️ Disclaimer
This project is for educational and research purposes only. Bypassing license checks or integrity protections may violate the Terms of Service of specific applications. Use it responsibly.

## ⚖️ License
This project is licensed under the **GNU General Public License v3.0**. See the [LICENSE](LICENSE) file for details.
