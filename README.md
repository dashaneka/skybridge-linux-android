# SkyBridge

Use your own Linux assistants from an Android phone. This independent preview of the rjnish app includes chat, attachments, activity, downloads, phone actions and model selection. Each person runs their own copy. There is no shared login or hosted bridge.

## Let your AI agent set up SkyBridge

Copy the entire block below into **Codex, Antigravity or another agent that can run commands on your Linux computer**. The agent handles the computer setup. You sign in privately if needed and pair your own phone.

```text
Set up SkyBridge on this Linux computer for my Android phone.
Please do the setup for me and explain any steps I need to take in plain language.

Use the official preview release at
https://github.com/dashaneka/skybridge-linux-android/releases/tag/v1.0.0

1. Check my Linux distribution, OpenSSL, and either uv or Python 3.11+
   with venv and pip. Check for Codex CLI and Antigravity CLI (agy).
   Prefer an installed assistant. If neither is installed, ask which
   one I want and help install it from its official source.
2. Download SkyBridgeLinux.zip from that release. Verify its SHA-256
   against the GitHub release asset digest before extracting it into
   a new folder under my home directory. Preserve existing installs.
   Review setup.sh and run sh setup.sh --check as my regular user.
   Resolve missing dependencies and confirm which assistants were found.
3. Ask before making system-wide changes. Never run SkyBridge as root,
   expose it to the public internet, replace an existing pairing, or
   read or share credentials. Let me handle any sign-in privately.
4. Start sh setup.sh in a separate interactive terminal visible only
   to me, without capturing or logging its output. Leave it open.
   If you cannot do this, give me one command with the correct folder
   to run myself. Keep the pairing code out of this chat.
5. Give me the Android download link
   https://github.com/dashaneka/skybridge-linux-android/releases/download/v1.0.0/SkyBridge.apk
   Guide me through installing it, joining the same trusted Wi-Fi,
   entering the computer address and comparing all five groups on
   both screens. Only if they match, have me enter the temporary
   code directly on my phone. Never ask me to send it to you.
6. Help me send a test message from the phone. Tell me how to stop
   and restart SkyBridge, and clearly flag anything still unverified.
```

## Set up manually

1. Install and sign in to **Codex CLI** or **Antigravity CLI** on your Linux computer. Make sure you can run it from a terminal. A desktop icon alone isn't sufficient.
2. Download **SkyBridgeLinux.zip** and extract it. Open a terminal inside the folder containing setup.sh and run `sh setup.sh`. Leave that window open. First launch downloads dependencies.
3. Install **SkyBridge.apk** on Android. Use the same trusted Wi-Fi as your computer. Enter the computer address shown in the terminal.
4. Compare all five groups on both screens. If they match, enter the temporary eight-digit code on your phone. If they differ, stop. Never send anyone your pairing screen or code.
5. Pick a model and start a chat. Use Ctrl+C on Linux to stop the bridge. Run `sh setup.sh` again to reconnect.

Share only the original downloads. Never send the installed folder, your home directory, your account details or your pairing code.

## Requirements and help

- Android 8+ on arm64 or x86_64. This preview uses Android's development signing identity. Keep the same signing identity for updates. Use dedicated release signing before production distribution.
- Linux with OpenSSL 1.1.1+ and either uv or Python 3.11+ with venv and pip. Run as your own user. No root access or systemd required. Internet is needed for setup and cloud assistants.
- Run `sh setup.sh --check` to list detected executables. SkyBridge checks PATH and common user install locations. It looks for agy or antigravity-cli, codex, cursor-agent and opencode. Detection does not check account access. Versions must support their respective CLI protocols, including Codex app-server and agy models. Cursor and OpenCode support is experimental. Optional tools, local models and provider features depend on what you have installed.
- If a phone cannot connect, check Wi-Fi isolation and firewall settings. Allow TCP 18787 only from your phone on your trusted network. Use `sh setup.sh --host YOUR_PRIVATE_IPV4` to select the correct Wi-Fi or Tailscale address. Do not forward this port publicly.
- Stop the bridge first to change pairing. Run `sh setup.sh --pair` for another code. Codes expire after five minutes or five attempts. One phone can be paired at a time. Run `sh setup.sh --forget` to revoke it immediately while stopped. If your computer address or certificate changes, reset SkyBridge app storage on Android (removes local preferences and drafts) and pair again. The certificate renews after about a year.
- The default workspace is ~/SkyWorkspace. The computer keeps chats, uploads, connection state and the local TLS key under ~/.skybridge. Keep this folder private. Your Android app keeps the pairing token in app-private storage.

## Trust and privacy

A paired phone has powerful access to your Linux account, including home files, assistant sessions and actions through your installed tools. The workspace is a starting directory, not a sandbox. Use a dedicated Linux account for isolation. Only pair your own device. Do not use a shared server. Your agents use their existing local sign-ins. Cloud providers may receive prompts, files and tool results and may charge for usage. Review your provider's settings and permissions before use.

## Build and test

From the repository root, run `sh setup.sh --check`, then `(cd server && ../.venv/bin/python -m unittest test_retry test_portable)`. The portable test uses simulated tools, an isolated home and a loopback HTTPS server.

For Android, install JDK 17, Android SDK 36 and set ANDROID_HOME. In android run `./gradlew :app:testDebugUnitTest :app:assembleRelease`. The preview APK is under app/build/outputs/apk/release. No signing keys, account files or workstation configuration belong in this repository.

Font and icon notices are in android/app/src/main/assets.
