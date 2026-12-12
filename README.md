# DeepSeek TV Assistant

**Press a button on your Android TV remote, say what you want, and Whale-chan does it.**
She opens apps, moves around menus, types, searches and reads the screen, then tells you
what she did.

<img src="docs/screenshots/whale-chan-assistant.png" width="720" alt="Whale-chan on the TV, answering the request “Open YouTube” with “Opening YouTube for you now.”">

[![build-apk](https://github.com/muen-labs/dsh-tv/actions/workflows/build-apk.yml/badge.svg)](https://github.com/muen-labs/dsh-tv/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-3366FF)](LICENSE)
[![Platform: Android TV 8.0+](https://img.shields.io/badge/Android%20TV-8.0%2B-00E096)](#what-you-need)
[![Status: alpha](https://img.shields.io/badge/status-alpha-FF3D71)](#project-status)

The TV app is the microphone, the screen and the remote. The thinking happens in
[DeepSeek Harness](https://github.com/deepseek-ai/deepseek-harness) (DSH) on a computer in
your home. Speech is transcribed on that computer, so **your voice recordings never leave
your network**.

> **This is an alpha for people comfortable with `adb` and a terminal.** It has been tested
> on two TV boxes. It is not affiliated with or endorsed by DeepSeek, Google or any TV
> maker. You bring your own DSH install and API key; no keys, accounts or content are included.

## What it can do

- **Control any app.** It presses the same buttons you would and reads the screen to see
  where it is, so apps don't need voice support.
- **Follow up.** One ongoing DSH session remembers what you said earlier.
- **Pair by QR code.** Scan the code on the TV with your phone, or approve it inside DSH.
  There's no address or token to type with a remote.
- **Stay out of the way.** Whale-chan appears over whatever you're watching, and Google
  Assistant keeps its own mic button.

## How it works

![Architecture: the TV sends audio to a daemon on your computer, which transcribes it, asks DSH, and sends commands back to the TV](docs/architecture.svg)

1. The TV records what you say and sends it to the daemon on your computer.
2. The daemon transcribes it locally and passes the text to DSH.
3. DSH decides what to do and sends key presses, text or app launches to the TV, checking
   the screen as it goes.
4. Whale-chan shows the reply and speaks it.

## What you need

| | |
| --- | --- |
| **TV** | An Android TV or Google TV device with Android 8.0 or later, and network debugging turned on |
| **Computer** | A Mac that stays awake on the same network, with Python 3.10+ and Node 22. Linux may work but is untested |
| **DSH** | [DeepSeek Harness](https://github.com/deepseek-ai/deepseek-harness) with the `dsh` command available, plus a DeepSeek API key |
| **Tools** | `adb`. To build the app yourself: JDK 17 and the Android SDK (build-tools and a platform) |

Tested on the onn. 4K Pro and onn. 4K Plus (Android 14) with a Mac. Other Android TV boxes
should work, and Fire TV might. Apple TV, Roku, webOS and Tizen won't.

## Set it up

Replace `<tv-ip>` with your TV's address throughout.

### 1. Prepare the computer

```bash
git clone https://github.com/muen-labs/dsh-tv.git
cd dsh-tv
python3 -m venv .venv && . .venv/bin/activate
pip install qrcode
(cd host && npm install sherpa-onnx-node@1.13.8)
```

The daemon uses the SenseVoice speech model that DSH downloads for its own voice input, so use
voice input in DSH once first. To use Whisper instead (Apple silicon only), run
`pip install mlx-whisper` and add `--stt whisper` when you start the daemon.

Create the shared token, and save your DeepSeek API key without leaving it in your shell
history:

```bash
mkdir -p .auth && chmod 700 .auth
python3 -c 'import secrets; print(secrets.token_hex(16))' > .auth/whale.token
read -rs KEY && printf '%s' "$KEY" > .auth/deepseek.key && unset KEY   # paste the key, press Enter
chmod 600 .auth/*
```

Tell the daemon which TV to control:

```bash
cp host/config.example.json host/config.json
```

Edit `host/config.json`: set `host` to `<tv-ip>`, `serial` to `<tv-ip>:5555`, and `token`
to the contents of `.auth/whale.token`.

### 2. Install the TV app

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk
bash android/tv-assistant/build.sh

adb connect <tv-ip>:5555
adb -s <tv-ip>:5555 install -r -g android/tv-assistant/TVAssistant.apk
ADB="$(command -v adb)" bash host/tv-accessibility.sh <tv-ip>:5555
```

The last command turns on the accessibility service that presses buttons for you. It adds
to the services you already use. **Don't set `enabled_accessibility_services` by hand**:
that replaces the whole list and switches your other services off.

Now lock the TV's control port with your token:

```bash
adb -s <tv-ip>:5555 shell am start -n com.jp.dshtv/.MainActivity \
  --es set_token "$(cat .auth/whale.token)" --ez start_service true
```

> **Don't skip this.** Until a token is set, any device on your network can control the TV,
> take screenshots and record from its microphone through port 8765.

### 3. Start the daemon and pair

```bash
python3 host/whale_voice.py --serve --port 8766
```

Open **DeepSeek TV** on the TV and choose to pair. Scan the code with your phone, check that
both codes match, and approve. [More about pairing](docs/PAIRING.md).

### 4. Optional extras

**Give Whale-chan her own remote button.** Use an app such as Button Mapper or
tvQuickActions to open `com.jp.dshtv/.WhaleActivity`.

**Add the DSH settings pane.** See the daemon's status, find TVs and approve pairing from
DSH → Settings → **DeepSeek TV**:

```bash
(cd plugin/ui && npm ci && node build.mjs)
./plugin/install.sh desktop
./plugin/install-ui.sh desktop
```

Restart DSH afterwards. [More about the plugin](plugin/README.md).

## Using it

Open Whale-chan and try:

- “Open YouTube”
- “Turn the volume down”
- “Open Settings and go to Display”

| Button | What it does |
| --- | --- |
| **OK** | Sends your request right away instead of waiting for you to stop talking |
| **Back** | Cancels |
| **Keyboard icon** | Lets you type instead of talking |
| **Gear icon** | Opens settings and pairing |

## Privacy and security

| What | Where it goes |
| --- | --- |
| Your voice | From the TV to your computer, where it's transcribed. It goes no further |
| Your words as text, and what's on the TV screen when the assistant checks it | To DSH, and from there to the model provider |
| Searches the assistant makes | Ordinary web requests from your computer |
| Tokens and your API key | In `.auth/` and `host/config.json` on your computer, which git ignores. The TV stores the pairing token |

This project has no telemetry, and nothing is sent to its authors.

- Traffic between the TV and your computer is **not encrypted**, so use a network you trust.
- **Never forward ports 8765 or 8766 to the internet.**
- The assistant can press any button on your TV, including ones that buy things. Keep
  purchase PINs turned on.

To report a vulnerability, see [SECURITY.md](SECURITY.md).

## Troubleshooting

| Problem | What to try |
| --- | --- |
| **Could not reach the Mac** | Check that the daemon is running, the address on the pairing screen is right, and both devices are on the same network |
| **Accessibility: Disabled** | Run `host/tv-accessibility.sh` again. Reinstalling the app can turn the service off |
| **Whale-chan can't hear you** | Allow microphone access for the app, then check the daemon's output for errors |
| **She replies, but nothing happens on the TV** | Run `python3 host/dshtv.py state`. If it fails, check the address and token in `host/config.json` |
| **The pairing request doesn't show up in DSH** | Codes expire after 5 minutes, so start again. You can also approve from your phone |

For TV logs, run `adb logcat -s DshtvBridge WhalePairing WhaleOverlay`.

## Project status

Pairing, voice and app control work on both test boxes. Finding and playing a specific title
in Stremio is [still unreliable](https://github.com/muen-labs/dsh-tv/issues/1).

Planned: finding the computer automatically, separate tokens for each TV, a wake word, and
more languages.

**The most useful thing you can do is try it on another TV box** and
[report how it went](https://github.com/muen-labs/dsh-tv/issues/2). To work on the code,
start with [CONTRIBUTING.md](CONTRIBUTING.md) and the
[development notes](docs/DEVELOPMENT.md).

## More documentation

- [Speech recognition](docs/VOICE-STT.md)
- [How it learns to use each app](docs/APP-KNOWLEDGE.md)
- [Suggestions and taste memory](docs/PERSONALIZATION.md)
- [Design system](DESIGN.md)

## Credits

Whale-chan's art and animation come from
[1tryout/dsh-whale-pixel-pet](https://github.com/1tryout/dsh-whale-pixel-pet) (MIT) and
[Er1c0v0/dsh-whale-pet](https://github.com/Er1c0v0/dsh-whale-pet) (CC BY 4.0). Speech
recognition uses SenseVoiceSmall through sherpa-onnx, with Whisper as a fallback. See
[THIRD-PARTY.md](THIRD-PARTY.md) for the full list.

Also by us: [Projector OSD](https://github.com/muen-labs/projector-osd), which puts an Android
projector's picture menu on your TV remote. If this project is useful to you, you can
[buy us a coffee](https://ko-fi.com/muenlabs).

[MIT License](LICENSE)
