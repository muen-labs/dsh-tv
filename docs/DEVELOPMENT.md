# Development notes

Setup is in the [README](../README.md). This page covers the parts you need when changing the code.

## Repository layout

| Path | Purpose |
| --- | --- |
| `android/tv-assistant/` | The TV app: control bridge, assistant overlay, pairing and settings |
| `host/whale_voice.py` | The daemon: pairing, speech recognition and the DSH voice session |
| `host/dshtv.py` | Command-line control of the TV (`launch`, `key`, `text`, `ui`, `screenshot`, `state`) |
| `host/playbooks/`, `host/tv-apps.json` | What the assistant knows about individual apps |
| `host/tv-accessibility.sh` | Turns on the accessibility service without disabling others |
| `plugin/` | MCP tools and the DSH settings pane |
| `skills/android-tv/` | Reusable agent skill for Android TV work |
| `DESIGN.md` | Design tokens, screen specs and focus rules |

## Building the TV app

There is no Gradle. `build.sh` runs `aapt2`, `javac`, `d8`, `zipalign` and `apksigner`, and signs
with a debug key that it creates if there isn't one.

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk
bash android/tv-assistant/build.sh
```

It needs a token from `WHALE_TOKEN` or `.auth/whale.token`. `WHALE_HOST` sets the computer's
address; by default it uses this machine's.

## Building the DSH settings pane

```bash
cd plugin/ui
npm ci
node build.mjs
node tools/verify.mjs            # also runs in CI
node tools/verify-host.mjs       # needs .auth/whale.token and a running daemon
node tools/preview.mjs --png     # renders each state to an image
```

`install-ui.sh` links the pane into DSH; add `--copy` to install a copy instead.

## Showing a screen without speaking

The app accepts intent extras, so you can open any state over `adb`. The first launch on an
unpaired TV always opens pairing; run the command again to get past it.

On `com.jp.dshtv/.WhaleActivity`:

| Extra | Shows |
| --- | --- |
| `--es ask "…" --es reply "…"` | An exchange with your own text |
| `--ez demo true` | A built-in example exchange |
| `--ez thinking true` | The thinking state |
| `--ez suggest true --es suggest_title "…" --es suggest_reason "…"` | A suggestion card |

On `com.jp.dshtv/.MainActivity`:

| Extra | Effect |
| --- | --- |
| `--es set_token "…"` / `--ez clear_token true` | Sets or clears the bridge token. With no token, the bridge accepts any request |
| `--ei set_port 8765` | Changes the bridge port |
| `--ez start_service true` | Starts the bridge |

The README image was made on an Android TV emulator over the system Settings screen:

```bash
adb shell am start -a android.settings.SETTINGS
adb shell "am start -n com.jp.dshtv/.WhaleActivity --es ask 'Open YouTube' --es reply 'Opening YouTube for you now.'"
```

`adb shell input keyevent` doesn't go through the accessibility key filter, so use a real
remote to test key forwarding.
