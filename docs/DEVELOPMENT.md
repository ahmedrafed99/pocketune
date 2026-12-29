# Developing Pocketune

An Android app (Kotlin, plain Android views) that saves audio from links with yt-dlp and plays it offline.

## Quick start

No Android tools are needed on your computer. Edit the code, then:

```bash
git push origin main
gh run watch          # follow the build
```

GitHub Actions tests it and publishes a release, which the app offers as an update.
**Every push to `main` that changes more than `.md` files ships to users.** Work on a branch for anything unfinished.

## Building locally (optional)

Needs JDK 17, the Android SDK (platform 35) and Gradle 8.10.2. There is no Gradle wrapper in the repository.

```bash
gradle testReleaseUnitTest            # unit tests (sound effects, PC control server)
gradle assembleRelease                # phone APK (arm64)
gradle assembleRelease -Pabi=x86_64   # emulator APK
```

Without Gradle installed, `python tools/build_local.py` fetches it and builds the emulator APK; pass Gradle
arguments to run something else.

The APK is written to `app/build/outputs/apk/release/`. Without the signing variables below it is signed with a
debug key, so Android won't install it over a released version. Uninstalling first **deletes the downloaded songs**.

To run the end-to-end test you also need `ffmpeg`, Python 3 and a running emulator that allows `adb root`
(an image without Google Play):

```bash
python tools/smoke_test.py app/build/outputs/apk/release/app-release.apk
```

## Developing on your phone

Try changes on a real phone, without an emulator or a release. `tools/dev.py` builds the app, installs it as
**Pocketune Dev** and opens it. It sits beside the released app with its own songs (empty at first, so add one or two
to test with), and never updates itself.

You need Python 3, the Android SDK and a JDK (see [Building locally](#building-locally-optional)).

### One-time setup

1. Put the phone and the computer on the same network. The computer's own hotspot works.
2. On the phone, unlock Developer options (**Settings → About phone**, tap **Build number** 7 times), then turn on
   **Developer options → Wireless debugging**.
3. Create `.env` at the repository root (it is git-ignored):

   ```
   PAIR_ADDRESS=
   PAIR_CODE=
   PHONE_ADDRESS=
   ```

4. Fill it in from the Wireless debugging screen:

   | Line | Where it is on the phone |
   |---|---|
   | `PAIR_ADDRESS`, `PAIR_CODE` | **Pair device with pairing code**: the IPv4 address with its port, and the 6 digits. Keep it open until paired |
   | `PHONE_ADDRESS` | **IP address & Port** on the main screen. Its port differs from the pairing one |

   `PHONE_ADDRESS` can stay empty if the network lets adb find the phone by itself (mDNS). A computer's hotspot may not.

### After each change

```bash
python tools/dev.py
```

### If it fails

| What you see | What to do |
|---|---|
| `No single phone found` | Check Wireless debugging is on. Its port changes when it is turned off and on: update `PHONE_ADDRESS` |
| `Can't reach PAIR_ADDRESS` | Keep the pairing popup open and copy its values again. Check both are on the same network: a phone on the computer's Windows hotspot normally has an address starting `192.168.137.` |
| The network won't connect them | Use a cable: turn on **USB debugging**, plug the phone in, tap **Allow** and run the script again |

## Where things are

Sources are in `app/src/main/java/app/pocketune/`.

| Folder | What it holds |
|---|---|
| `download/` | yt-dlp setup and self-update, the download queue and its background service |
| `library/` | Saved songs, file import, cover pictures, the user's playlists (`Playlists`), and trimming |
| `remote/` | PC control: a small MCP server, its tools, and the confirmations asked on the phone |
| `player/` | Playback (Media3 ExoPlayer), notification and lock screen controls, bass and reverb processing |
| `effects/` | Effect presets |
| `media/` | Copying audio between files without re-encoding, such as out of a video |
| `ui/` | The single activity and its screens |
| `update/` | Fetching and installing new app versions |
| `util/` | Saved settings, notifications, change signals |

Layouts, colours and icons are in `app/src/main/res/`.

Things to know before changing code:

- **The app ID is `app.pocketune`.** Changing it makes Android treat the result as a different app.
- **Saved data must stay readable.** Users update in place, so a new version has to load what older ones saved
  (`library.json` and the settings in `util/Prefs.kt`).
- **File names identify songs.** Downloads are named `site-id.ext`, which is how songs already saved are skipped.
- **Use the player from the main thread only.**
- **The end-to-end test taps the screen by text and description.** If you rename or move a button, update
  `tools/smoke_test.py` in the same change.

## Release pipeline

`.github/workflows/release.yml`, on each push to `main`:

1. Runs the unit tests.
2. Builds an emulator APK and runs `tools/smoke_test.py` on Android 14.
3. Builds the phone APK and publishes release `v<run number>` (shown in the app as `1.<run number>`).

A failure at any step means nothing is released. A newer push cancels a run still in progress.

To build and test a branch without releasing it: `gh workflow run release.yml --ref <branch>`.

If a run fails:

```bash
gh run view <id> --log-failed
gh run download <id> -n screenshots   # what the emulator was showing
```

**To undo a bad release,** revert the commit and push. Android won't install a lower version number, so the fix
has to go out as a new release.

## Signing key

Every release must be signed with the same key, or phones can't update without uninstalling.

| Where | What |
|---|---|
| Repository secret `KEYSTORE_B64` | The PKCS12 keystore, base64 encoded (key alias `pocketune`) |
| Repository secret `KEYSTORE_PASSWORD` | Its password |
| `secrets/` on the owner's computer | The only other copy. It is git-ignored: **back it up and never commit it** |

To sign a local build the same way, set `KEYSTORE_FILE` to the keystore's full path and `KEYSTORE_PASSWORD`.

## How updates reach the phone

The app asks the GitHub API for the latest release when it is opened (not while music plays, and at most every
5 minutes). If the version is newer it downloads the APK, then offers to install it (with "Wi-Fi only" on and no
Wi-Fi it asks before downloading). The repository name comes from `GITHUB_REPOSITORY` at build time, so a fork updates from its own releases, provided the repository is
public.
