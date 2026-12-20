# Pocketune

A small Android music player that saves audio from YouTube and other links and plays it offline.

## Install
Open the [latest release](https://github.com/ahmedrafed99/pocketune/releases/latest) on your phone,
download `pocketune.apk` and open it.

## Use
- **Add a song:** share a video to Pocketune, or copy its link and tap **+**.
- **Synced links:** paste a public or unlisted playlist link. The **sync** button at the top later fetches only new songs.
- **Playlists:** make your own on the **Playlists** tab. Long-press a song to add it, or to delete it from the phone.
- **Effect:** tap the pill on the player to turn it on or off. Its **⋯** edits presets, renames the song and trims it.
- **Menu ⋯:** synced links, updates, background playback, Wi-Fi only downloads (on by default), storage used.

## Change the app
Edit the code (for example with Claude Code on the web) and push to `main`. It is built, tested on an
emulator and released automatically. The app then offers the update.
See the [developer guide](docs/DEVELOPMENT.md) for building, testing, signing and releases.

The signing key is stored in the repository secrets, and its backup in the git-ignored `secrets/` folder.
Keep that backup: without the same key, a new version can't be installed over the old one.
