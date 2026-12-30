# Pocketune

A small Android music player that saves audio from YouTube and other links and plays it offline.

[![Watch the 20-second demo](docs/demo.jpg)](docs/demo.mp4)

## Install
Open the [latest release](https://github.com/ahmedrafed99/pocketune/releases/latest) on your phone,
download `pocketune.apk` and open it.

## Use
- **Add a song:** share a video to Pocketune, or copy its link and tap **+**.
- **Part of a video:** tap **+** and paste the link. A preview opens by itself: mark the start and end, then download. Only that part is kept.
  The whole audio is downloaded first, then cut.
- **Files on the phone:** tap **+**, then **Import files from this phone**. Videos are kept as sound only.
- **Playlist links:** paste a public or unlisted playlist link. Later, open the playlist and tap **Check for new songs**, then pick which ones to download. Nothing is checked or downloaded on its own.
- **Playlists:** make your own on the **Playlists** tab. Long-press a song for a tooltip: rename it, move it (playlists or artist), or delete it.
- **Song page:** tap a song to play it and open its page. Tap a tag there to set it, or the pencil to change anything else.
- **Artists:** the **Artists** tab groups your songs by artist; open one to play or shuffle it. A song with several artists, typed with commas between them, is listed under each. To move songs under an artist, open the artist and tap **+**, or long-press one song and tap the folder.
- **Tags:** each song can have a language, a genre and a category. Set them on the song's page, or ask Claude
  to do it. The **Tags** tab groups your songs by them, and search finds them.
- **Effect:** tap the pill on the player to turn it on or off. The **⋯** beside it adjusts that song's own effect, tries presets on it without losing it, renames the song and trims it.
- **PC control:** turn it on in the menu, tap **Copy setup info** and paste it into Claude Code on a PC on the
  same Wi-Fi. This is needed once: the PC finds the phone by the name `pocketune.local`, so it keeps working when
  the network changes. Claude can then search and download songs and manage playlists. It never deletes songs on its own:
  songs in a playlist named **To delete** are removed with it, after you confirm on the phone.
  While Claude is at work the screen glows, and a little creature acts out what changes. Claude can also take
  screenshots of Pocketune (never of other apps) while it is open.
- **Menu ⋯:** PC control, updates, background playback, Wi-Fi only downloads (on by default), storage used.

## Change the app
Edit the code (for example with Claude Code on the web) and push to `main`. It is built, tested on an
emulator and released automatically. The app downloads the update and offers to install it.
See the [developer guide](docs/DEVELOPMENT.md) for building, testing, signing and releases.

The signing key is stored in the repository secrets, and its backup in the git-ignored `secrets/` folder.
Keep that backup: without the same key, a new version can't be installed over the old one.
