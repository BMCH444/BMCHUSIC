<div align="center">

<img src="Logo.png" alt="Rivo logo" width="140" />

# Rivo

A light, simple music player for YouTube Music on Android.

</div>

Rivo was called BMCHUSIC until version 1.4.0. It installs over it: your account, downloads, playlists and settings stay.

## What it does

- Search YouTube Music and play in the background, with a queue, shuffle, repeat, song radio and AutoPlay.
- Likes, playlists and history from your YouTube Music account, if you sign in.
- Downloads for listening offline, and the audio files already on the phone.
- Lyrics that follow the song, with translation. Tap a line to jump to it.
- Turn part of a song and its lyrics into a short video, tall or square, to share.
- Sleep timer, battery saver and even loudness between songs.
- Home screen widgets and Android Auto.
- Light and dark themes in quiet blues, in 18 languages, right to left included.

Crash reports stay on the phone. Settings can be saved to a file and read back.

## Building

`./gradlew :app:assembleDevDebug` builds the app, with a different package name so it can sit next to the released one. `./gradlew :shared:jvmTest :sharedUi:jvmTest :app:testDevDebugUnitTest` runs the tests.

The package name (`com.bmch.bmchusic`), the `Music/BMCHUSIC` folder and the `BMCHUSIC-` prefix of the release files keep the old name on purpose. Changing them would cut off people who already have the app.

## Credits and licence

Rivo is a fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and contributors, under the [GNU General Public License v3.0](LICENSE). The typeface is Readex Pro, under the [SIL Open Font License](sharedUi/src/commonMain/composeResources/files/OFL-ReadexPro.txt).
