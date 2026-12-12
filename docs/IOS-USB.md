# Install BMCHUSIC on your iPhone over USB

This guide is for the [`ios` branch](https://github.com/BMCH444/BMCHUSIC/tree/ios). You need an iPhone running **iOS 16 or newer**, a USB data cable, an internet connection for signing, and your Apple Account. A free account works for personal testing. You can unplug the phone after installation.

| Your computer | Use this method |
| --- | --- |
| Windows | [Download the unsigned IPA and sign it with Sideloadly](#windows) |
| Mac | [Run the project on your iPhone with Xcode](#mac) |

No jailbreak, App Store listing, TestFlight invite or paid Apple Developer membership is required. This repository is public. The Windows download is a temporary unsigned GitHub Actions artifact accessible to signed-in readers. **Keep your Apple credentials, certificates and signed apps off GitHub.**

## Windows

### 1. Get the app

1. Sign in to GitHub and open [Actions runs for the ios branch](https://github.com/BMCH444/BMCHUSIC/actions?query=branch%3Aios).
2. Open the latest **BMCHUSIC iPhone USB build** with a green check. Scroll to **Artifacts** and download **BMCHUSIC-iPhone-USB**.
3. Right-click the downloaded ZIP and choose **Extract All**. You should see **BMCHUSIC-unsigned.ipa**. Leave the IPA itself intact. The source-code ZIP and the Android APK cannot be installed on iPhone.
4. Optional integrity check in PowerShell from the extracted folder. Compare the result with the SHA-256 printed at the end of the **Build unsigned device app** step of the same run.

   ```powershell
   Get-FileHash .\BMCHUSIC-unsigned.ipa -Algorithm SHA256
   ```

The artifact expires after **7 days**. Save a local copy for renewals. If it expired, the repository owner can open the run and choose **Re-run all jobs** while GitHub allows reruns (normally 30 days). For an older run, push a change under `ios/` on the `ios` branch to build again.

### 2. Sign and install

1. Download [Sideloadly](https://sideloadly.io/) from its official website. Follow the site's current Windows instructions for Apple device drivers, iTunes and iCloud. Sideloadly is a third-party signing tool. Use it only if you trust it with Apple authentication. The Mac method below uses Apple tools directly.
2. Unlock the iPhone, connect it by USB, tap **Trust** on **Trust This Computer?**, then enter the phone passcode.
3. Open Sideloadly. Select your iPhone under **iDevice**. Drag **BMCHUSIC-unsigned.ipa** onto the IPA icon.
4. Use **Apple ID Sideload** signing, enter your Apple Account email, then click **Start**. Complete authentication and two-factor verification if prompted. Keep the phone connected until the tool reports **Done**.
5. Follow [First launch](#first-launch) below. Copying an unsigned IPA to the Files app alone will not install it.

## Mac

1. Install **Xcode 16 or newer** from the Mac App Store. Use a version that supports your iPhone's installed iOS. Open Xcode once and finish installing the iOS components.
2. [Download the ios branch ZIP](https://github.com/BMCH444/BMCHUSIC/archive/refs/heads/ios.zip), unzip it, open the **ios** folder and double-click **BMCHUSIC.xcodeproj**. Alternatively, run these commands in Terminal.

   ```bash
   git clone --branch ios --single-branch https://github.com/BMCH444/BMCHUSIC.git
   cd BMCHUSIC
   open ios/BMCHUSIC.xcodeproj
   ```

3. Open **Xcode → Settings → Accounts** (or **Apple Accounts**). Add your Apple Account.
4. In the project navigator, click the blue **BMCHUSIC** project. Under **TARGETS**, choose **BMCHUSIC → Signing & Capabilities**. Keep **Automatically manage signing** checked and select your **Personal Team**.
5. Change **Bundle Identifier** to a unique value such as `com.yournickname.bmchusic.ios`, replacing `yournickname` with your own letters and numbers. Keep it the same for updates. These settings are local to you.
6. Connect and unlock your iPhone. Tap **Trust** on the phone and allow the connection on the Mac. Choose the **BMCHUSIC** scheme and **your iPhone** in Xcode's top toolbar. Wait for device preparation to finish.
7. Click **▶ Run** or press **⌘R**. If Xcode asks for Developer Mode, follow the steps below and run again. Xcode builds, signs and installs the app. You can stop the debugger and launch BMCHUSIC from the Home Screen.

## First launch

- **Developer Mode required** — Open **Settings → Privacy & Security → Developer Mode** on the phone. Turn it on, restart, unlock and confirm **Turn On**. If the switch is missing, pair with Xcode or attempt the signed install first.
- **Untrusted Developer** — Open **Settings → General → VPN & Device Management**. Under **Developer App**, select your own Apple Account and trust it. Follow any restart prompt. Only trust a profile you recognize. Keep the phone online during verification.
- Open **BMCHUSIC**. For a quick test, tap **Files → Import**, choose a DRM-free MP3 or M4A, and tap the song. Lock the phone and try pause and resume. Then try **Search**, enter an artist and tap **Search** on the keyboard.

## Copy music with a cable

Connect the phone and select it in **Finder** on Mac or **Apple Devices** on Windows. Open **Files → BMCHUSIC** and add songs directly to the app's documents folder. In older iTunes, look under **File Sharing**. Return to the app and tap **Files** to refresh. Keep a backup of your songs. Deleting the app also removes its local copies and favorites.

## Keep it working

- **Free signing lasts about 7 days.** To renew, connect the phone and use **Start** with the same IPA in Sideloadly or **⌘R** in Xcode. Keep the same Apple Account and bundle identifier. Install over the existing app to preserve data. The signing period starts at installation and is independent of the GitHub download expiry.
- **Phone missing** — Unlock it, try a data cable and a different USB port, and confirm the computer can see it in Finder, Apple Devices or iTunes. Update Xcode or the Windows drivers as needed.
- **Signing failed** — In Xcode, check the Personal Team and choose a unique bundle ID. A free account has limits on devices and app IDs. See [Apple's membership comparison](https://developer.apple.com/support/compare-memberships/).
- **Some songs won't play** — This first iPhone version uses signed-out YouTube Music search and direct AAC audio. Restricted songs, incompatible streams or service changes can prevent playback. Tap the mini-player to see the error and open the song in YouTube Music. Favorites save references only. Imported songs work offline.
- **Feature scope** — The iPhone build includes search, local audio, favorites, queue, seek, shuffle, repeat and background controls. Android-only features such as the lyrics video editor, effects studio and Android library migration are outside this first build.

Apple references for [running on a device](https://developer.apple.com/documentation/xcode/running-your-app-in-simulator-or-on-a-device) and [enabling Developer Mode](https://developer.apple.com/documentation/xcode/enabling-developer-mode-on-a-device).
