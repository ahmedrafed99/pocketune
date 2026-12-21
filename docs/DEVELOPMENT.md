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

The APK is written to `app/build/outputs/apk/release/`. Without the signing variables below it is signed with a
debug key, so Android won't install it over a released version. Uninstalling first **deletes the downloaded songs**.

To run the end-to-end test you also need `ffmpeg`, Python 3 and a running emulator that allows `adb root`
(an image without Google Play):

```bash
python tools/smoke_test.py app/build/outputs/apk/release/app-release.apk
```

## Demo video

A short video of the app with made-up songs (`tools/demo_content.py`), recorded on an emulator on a Windows PC
(GitHub's has no graphics card, so it stutters). Needs `ffmpeg` and Pillow. Pushing to the `demo-video` branch
builds the APK for it (`.github/workflows/demo.yml`).

```bash
python tools/emulator.py setup                # once; several GB
python tools/emulator.py start                # leave running
gh run download <run-id> -n demo-apk -D build/demo/apk
python tools/demo_video.py build/demo/apk/app-release.apk build/demo/raw
python tools/demo_edit.py build/demo/raw build/demo/pocketune-demo.mp4
```

## Where things are

Sources are in `app/src/main/java/app/pocketune/`.

| Folder | What it holds |
|---|---|
| `download/` | yt-dlp setup and self-update, the download queue and its background service |
| `library/` | Saved songs, cover pictures, the user's playlists (`Playlists`), synced online links (`SyncedLinks`) and trimming |
| `remote/` | PC control: a small MCP server, its tools, and the confirmations asked on the phone |
| `player/` | Playback (Media3 ExoPlayer), notification and lock screen controls, bass and reverb processing |
| `effects/` | Effect presets |
| `media/` | Copying audio between files without re-encoding |
| `ui/` | The single activity and its screens |
| `update/` | Fetching and installing new app versions |
| `util/` | Saved settings, notifications, change signals |

Layouts, colours and icons are in `app/src/main/res/`.

Things to know before changing code:

- **The app ID is `app.pocketune`.** Changing it makes Android treat the result as a different app.
- **Saved data must stay readable.** Users update in place, so a new version has to load what older ones saved
  (`library.json` and the settings in `util/Prefs.kt`; synced links are saved under the older key `playlists`).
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
