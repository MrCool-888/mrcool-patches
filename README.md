# MrCool Patches

Morphe patches based on [Morphe's patches template](https://github.com/MorpheApp/morphe-patches-template).

MrCool Patches is an independent project and is not affiliated with or endorsed by the developers or publishers of any apps it patches.

## Downloads

Get the Morphe patch bundle from the [latest stable release](https://github.com/MrCool-888/mrcool-patches/releases/latest). Release notes identify the app builds supported by each bundle and any supplied patched APKs. The watch app is also available from [OpenBubbles Wear releases](https://github.com/MrCool-888/OB-wearos/releases/latest).

Add `https://github.com/MrCool-888/mrcool-patches` as a patch source in Morphe Manager, then select the patches you want for your app.

<!-- PATCHES_START -->
> **[v1.14.0-dev.8](https://github.com/MrCool-888/mrcool-patches/releases/tag/v1.14.0-dev.8)**&nbsp;&nbsp;•&nbsp;&nbsp;`dev`&nbsp;&nbsp;•&nbsp;&nbsp;14 patches total
<details open>
<summary>📦 Smart Launcher&nbsp;&nbsp;•&nbsp;&nbsp;6 patches</summary>
<br>

**Package name:** `ginlemon.flowerfree`

**🎯 Supported versions:**

| 6.6 build 034 |
| :---: |
| Universal APK, version code 660340. |

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| [App page background](#app-page-background) | Adjust dim and blur independently of Home under Settings → App page → App page background. |  |
| [Auto-lock home screen editing](#auto-lock-home-screen-editing) | Re-locks editing after 15 minutes or when the screen turns off by default. Change these options in Smart Launcher under Settings → Home screen. | • Re-lock after (minutes)<br>• Re-lock when the screen turns off |
| [Enable Pro](#enable-pro) | Enables app features locked behind the subscription paywall. |  |
| [Fix Galaxy Buds3 Pro widget](#fix-galaxy-buds3-pro-widget) | Fixes widget configuration on Samsung One UI 8.5, keeps the layout in sync, and fits the Disconnected status on one line. |  |
| [Select multiple apps](#select-multiple-apps) | Choose Select multiple from an app’s long-press menu, then tap more icons in the App page or a folder to act on them together. |  |
| [True app hiding](#true-app-hiding) | Adds a switch under Manage hidden apps. While enabled, the App page menu entry is hidden and a 2-second hold on the All apps title opens Hidden apps. |  |

</details>

<details open>
<summary>📦 OpenBubbles&nbsp;&nbsp;•&nbsp;&nbsp;6 patches</summary>
<br>

**Package name:** `com.openbubbles.messaging`

**🎯 Supported versions:**

| 2.0.0 |
| :---: |

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| [Classic reply menu](#classic-reply-menu) | Adds inline replies and a separate swipe direction switch in OpenBubbles Settings → Morphe patches. |  |
| [Export chat](#export-chat) | Saves a chat’s messages and available photos and videos as a ZIP from its conversation settings. |  |
| [RCS chat controls](#rcs-chat-controls) | Shows direct RCS chats as DMs, opens Phone and Meet, and adds message type and bubble color options to Morphe settings. |  |
| [Ready for messages notification control](#ready-for-messages-notification-control) | Adds a setting to hide or show the background connection notification independently of the Wear bridge. |  |
| [Retry iMessage send timeouts](#retry-imessage-send-timeouts) | Automatically resends a timed-out iMessage as a new message once and replaces the failed bubble. Adds a switch in OpenBubbles Settings → Morphe patches. |  |
| [Wear companion bridge](#wear-companion-bridge) | Embeds the Wear companion in OpenBubbles and adds a background notification control. |  |

</details>

<details open>
<summary>📦 Icon Pack Studio&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Package name:** `ginlemon.iconpackstudio`

**🎯 Supported versions:**

| 3.0 build 000 Unrestricted |
| :---: |

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| [Unlock Pro](#unlock-pro) | Unlocks Pro features and Pro community packs, and removes the Get Pro upsell. |  |

</details>

<details open>
<summary>📦 Wallpaper Studio&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Package name:** `net.smartlauncher.wallpaperstudio`

**🎯 Supported versions:**

| 1.0 build 013 |
| :---: |

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| [Unlock Pro](#unlock-pro) | Unlocks Pro features, removes the paywall and disables analytics tracking. |  |

</details>

<!-- PATCHES_END -->

## Patch usage

The Smart Launcher bundle selects [App page background](#app-page-background) and
[Select multiple apps](#select-multiple-apps) by default. Each patch has its own switch under Settings → App page.

### App page background

Open **Settings → App page → App page background**. **Use custom background** defaults
to on. Turn it off to restore the launcher theme without losing your dim and blur settings.
**Dim** and **Blur radius** both start off and follow the launcher theme until switched on.
**Dim** sets an overlay opacity on the App page background. **Dim tint** chooses the
overlay color: Black, Navy, Plum, Forest or White. Black is the default, and choosing a
tint also turns Dim on. While Dim is on, the App page uses Smart Launcher's wallpaper with
the tinted overlay in place of the theme's tint.
**Blur radius** blurs Smart Launcher's wallpaper. With a blurred wallpaper theme it keeps
the theme tint when Dim is off. With a flat or gradient theme, Blur replaces the theme
background with the blurred wallpaper; radius zero shows the unblurred wallpaper.
Blur uses Smart Launcher's wallpaper. If Android blocks wallpaper access, tap **Choose wallpaper image**
in the same dialog to pick the image for Blur. **Use system wallpaper** clears that choice.
If no image is available, the App page shows your wallpaper without blur, and Dim can still darken it.

### Select multiple apps

Under **Settings → App page → Select multiple apps**, turn **Show Select multiple in the app
menu** on or off. It defaults to on. With editing unlocked, long-press an app in the App page
or a drawer folder and choose **Select multiple**. The pressed app is marked. Tap more icons
to add or remove them. In the bar at the top, tap **Add to Home** or **Actions**, or tap **×**
to stop selecting. Turn the switch off to restore the usual long-press menu.

- **Add to Home** copies icons to the current Home page. If the whole selection will not fit, no icons are added.
- **Move to folder** and **New folder** move the selected apps within the drawer. **Move to category** takes them out of their current folders.
- **Hide** asks for confirmation. **Uninstall** opens one Android prompt per package. It works only when every selected app is in the current profile and none is Smart Launcher; otherwise it shows a message asking you to adjust the selection. Cancel a prompt to stop the queue.

### Auto-lock home screen editing

Select the optional patch in Morphe to enable auto-lock by default.
Editing re-locks 15 minutes after you manually unlock it or when the screen turns off, whichever comes first.
Open **Settings → Home screen → Auto-lock home screen editing** to change the timeout (0 disables the timer),
toggle screen-off locking, or turn off auto-lock. Tap **Save** to apply changes immediately.

Turn on **Allow app menus while locked** in the same dialog to long-press an app on the
home screen or in the app drawer, including **All apps** and sorted categories.
Choose **Get details** (App Info), **Play Store**, or **Uninstall**. If the popup shows app
shortcuts, tap its gear to see these actions. Apps in other profiles only get **Get details**.
Icons and widgets stay locked. This switch defaults to off and works even when automatic
re-locking is off.

### Fix Galaxy Buds3 Pro widget

When the Buds widget is in a stack, the patch uses the stack's current dimensions when
the launcher reports a size or refreshes the widget. This keeps a narrow page measurement
from switching a 4×1 stack to the compact layout. Resizing the stack to 1×1 still works.

### Smart Launcher version support

Smart Launcher 6.6 build 034 (universal APK, version code 660340) is the only supported version.
Start with the original APK when changing the patch selection. Morphe can retain extension
classes from an earlier bundle when re-patching an APK.

**Re-signed copies.** The patches include the shared signature-check bypass.
Morphe applied the two new patches separately, together and with the other UI patches
using strict fingerprint validation. Reapplying that set made no further method changes.
The two new features were tested in Waydroid on Android 13, including startup, settings,
background changes and bulk actions. Check them on your phone before using the build as
your daily Home app.

### Icon Pack Studio

Use the universal **3.0 build 000 Unrestricted** APK (version code 300000). Select **Unlock Pro**
in Morphe to unlock Pro features and Pro community packs and hide the **Get Pro** upsell.
[Build 000 validation](docs/VALIDATION-IPS-3.0.0.md)

### OpenBubbles

The watch app is developed separately in [OB-wearos](https://github.com/MrCool-888/OB-wearos).
The OpenBubbles bridge is embedded in the patched phone app; no standalone phone companion is built.
The Ready for messages notification control can be selected without the Wear bridge. Open OpenBubbles
Settings → Morphe patches → Hide ready-to-receive notification to open Android's Background connection
channel settings, then turn that channel off or on. This does not turn off incoming message notifications.
The Wear bridge patch also includes this control for compatibility with existing patched installations.

Select **Classic reply menu** in Morphe to add two switches under **OpenBubbles → Settings → Morphe patches**.
**Classic reply menu** keeps replies in the main chat and opens the keyboard. Android Back cancels the reply and keeps the draft.
**Reverse swipe-to-reply** makes incoming messages swipe left and outgoing messages swipe right, with either reply view.
Both switches default to on. Tap **Restart OpenBubbles** after changing either switch.

The patch also keeps the cursor steady while typing. If Android cancels the keyboard session, tap the message field to reconnect without reopening the chat or losing your draft.

#### RCS chat controls

Tap a chat’s name and choose **Conversation → Archive chat** to hide it in OpenBubbles and on the watch. Restore it from **Settings → Morphe patches → Archived chats**. This archive is local to OpenBubbles. It preserves history and leaves the Google Messages archive and notification settings alone.

One patch covers the inbox, open conversations, chat details and composer. In **OpenBubbles → Settings → Morphe patches → RCS chat controls** you can change these settings.

- **Show message type** is on by default. The empty composer shows RCS, iMessage, SMS or MMS for the current route. On the SMS route, groups, media and a subject indicate MMS. The carrier can still change the final delivery method. Turn this off to restore **Message**.
- **Recover RCS in background** is on by default. If Google reports that another client took over, OpenBubbles waits 12 seconds, then tries its own reconnect action once for that conflict. This can disconnect another app or browser. A distinct conflict is eligible for its own retry immediately. A successful reconnect, including a manual **Use here**, clears the Google Messages warning. If the conflict remains unchanged after the attempt, the original warning returns. This is local session recovery on build 309. It does not provide APNs delivery.
- **Outgoing bubble color** offers native green, blue, purple or teal for RCS. **Follow app theme** uses the same outgoing colors as iMessage for RCS, SMS and MMS. Your RCS reaction badges and the selected emoji in the reaction picker use the same color. Reopen the conversation to refresh existing bubbles and reactions.
- **Your RCS number** lets you identify your own line if it still appears beside the contact. Enter the linked number with its country code, tap **Save RCS number**, then **Restart OpenBubbles**. Clear and save the field to restore automatic detection from the chat’s self flag, an unambiguous self number in other linked conversations or the default SMS line when Android allows it.

Direct RCS conversations show one contact in the header and details. After a switch to iMessage, the phone and watch continue to hide your own phone number using your local account handles, linked line or matching imported DM. This also applies when the other person uses an iMessage email address. RCS groups hide your own line from the title, avatar and member list when it can be identified. These display changes leave the original chat and recipients intact.

For imported RCS pairs without a self marker, the patch remembers whether Google reported a DM or a group during sync. A DM with one identifiable incoming sender shows that sender. For older pairs without this information, automatic detection requires one common non-sender across at least three distinct senders. If a pair remains ambiguous, use **Your RCS number** above.

In an RCS group, tap the **video camera** in the chat header to start a Google Meet meeting. If Meet opens its home screen, choose **New**. Copy the meeting link and return to the chat. Paste it and tap **Add to draft** to invite everyone in the conversation. Review and send the message yourself. No contacts are automatically dialed. The group header omits the phone button.

In an RCS DM or a group member’s call menu, **Google Phone** opens the contact’s number in Google Phone or falls back to the system dialer. **Google Meet** passes the number to Meet when supported. Otherwise, select the contact in Meet. iMessage keeps its FaceTime actions.

#### OpenBubbles compatibility

All six patches target **OpenBubbles 2.0.0, build 20002309** on ARM64 and ARMv7. Check the build number before patching because earlier builds also display 2.0.0. For a 64-bit-only phone, use the ARM64 bundle with its matching architecture and density splits. Older patch releases retain their original build requirements.

#### Export chat

With **Export chat** selected in Morphe, open a chat, tap its name, and choose **Conversation → Export chat**.
Choose where to save the ZIP in Android’s file picker. The archive includes `messages.json` and the photos and videos
OpenBubbles can read or download for that chat. The transcript lists any unavailable media. Messages come from
the phone’s local history, so the export can run while iCloud sync is offline.

The signed single phone APK updates our existing patched installation in place using the same signing key. A stock installation must use its original signer for an in-place update.

#### Wear companion bridge

With OpenBubbles Wear 3.3.0-dev.4 and this updated bridge, the watch can open RCS, SMS and MMS conversations from OpenBubbles build 20002309. Set up RCS on the phone, enable **Settings → Morphe patches → Wear companion bridge**, then sync on the watch. An active iMessage conversation hides the RCS row when the complete participant lists match. With existing Contacts permission, the phone also matches phone numbers and email addresses uniquely linked to the same Android contact. Shared addresses and display names are never used to guess contact links. Archived conversations disappear from the watch after OpenBubbles refreshes its linked inbox. Both histories stay intact. The phone delivers messages through the selected OpenBubbles conversation.

The Wear companion bridge sends watch notifications while the phone is locked and synchronizes dismissal of matching phone and watch notifications. To check the connection, select the Wear companion bridge in Morphe and tap **Send test notification** at the bottom of OpenBubbles Settings → Morphe patches. The test does not send a real message.

The bridge serves each image in a photo collection on demand. OpenBubbles Wear 3.2.0-dev.3 adds the collection viewer.

### Wallpaper Studio

The Wallpaper Studio patch unlocks Pro on **1.0 build 013** (version code 100130),
closes the paywall, and disables Firebase Analytics collection. Play Billing and
stored purchase data are untouched; see
[build 013 validation](docs/VALIDATION-WALLPAPER-STUDIO-1.0.013.md).


## Build

Use JDK 21, Python 3, and Android SDK 35. Follow Morphe's development setup for GitHub Packages
credentials (`gpr.user` / `gpr.key`, or `GITHUB_ACTOR` / `GITHUB_TOKEN` with read:packages).
GitHub Actions uses the template's repository-scoped token. Keep personal credentials out of this repository.

```sh
./gradlew :patches:test :extensions:smartlauncher:widgetTest :extensions:smartlauncher:appPageTest :patches:buildAndroid
```

The bundle is `patches/build/libs/patches-<version>.mpp`. Apply it with Morphe Desktop/Manager.
Add this repository as a patch source in Morphe Manager to receive updates.
Each release includes the combined `.mpp`. Check the release's asset list for any signed APKs and SHA-256 checksums.
Smart Launcher release APKs keep the signing key used by the supplied build 024 APK.
OpenBubbles phone/watch APKs keep their separate, existing shared key.
The public certificate pins are in `apk-signing-certificates.json`; private keys stay local.
The `.mpp` contains patch code, not an APK signing key. When patching manually, select the
key matching that app's installed APK. Using the supplied APKs preserves our per-app signing policy.
The older Manager-signed/MAX-version-code launcher requires its original key/version-code policy.
OpenBubbles and the watch must use the same application ID and signing certificate for Wear Data Layer.
Preserve the existing phone installation's signing key and APK format; do not uninstall or clear data.

## Rebuilding the OpenBubbles extension

The checked-in `openbubbles-wear.mpe` contains the bridge and its added dependencies; the payload audit
excludes stock app classes. A source digest and artifact checksum reject stale or modified binaries.
The original APK, derived host class fixture, signing material, and device data are not stored here.
Changing the bridge requires a local rebuild with JDK 17 and the compile-only stock-derived fixture at
`integrations/openbubbles/work/openbubbles-classes-v52.jar`. Derive it from the
OpenBubbles 2.0.0 build 20002309 base APK using the integration instructions.
It is a developer input and must remain local. See the integration README for extraction and checks.

```sh
cd integrations/openbubbles
./gradlew :protocol:test :bridge:testDebugUnitTest :extension:test :extension:buildExtension
python -m unittest discover -s scripts
python verify-extension.py --refresh
```

Commit the regenerated MPE and `extension-lock.json` together with the source changes.

## Development and releases

Work on `dev`; `feat:` and `fix:` commits use the template's semantic release workflow.
Merge `dev` into `main` without squashing for stable releases. Release metadata and the patch list are generated.
Before uploading APK assets, verify their package names and pinned signing certificates:

```sh
python scripts/verify-apk-signatures.py /path/to/release --java /path/to/java --build-tools /path/to/android-sdk/build-tools/35.0.0
```

Retain the existing Smart Launcher release key for future builds; stop if it is unavailable.
Changing a patch does not require changing an app's signing key. Keep OB's existing key for both phone and watch.
The ordinary bundle build requires no stock app files or other repository checkout.
The isolated `integrations/openbubbles` build keeps the tested bridge dependency/linkage audit.
Its `protocol` source is the same v4 wire contract as OB-wearos; synchronize both copies when changing it.

## Attribution and license

GPL-3.0; see LICENSE and NOTICE. Template: MorpheApp/morphe-patches-template.
The Smart Launcher Pro and signature compatibility patches are adapted from hoo-dles/morphe-patches
(copyright 2026 Hoo-dles), revision `1f9d0da03804edd5a2e8642de6fc964814de9dd4`.
The Icon Pack Studio Unlock Pro patch is adapted from RookieEnough/De-Vanced (GPL-3.0), revision
`724aa1e62eb957b8bd9b1fd8a62101db80990bdb`, which forked ReVanced Patches.
The Buds3 widget fix was developed for this project. The launcher features can be selected independently.
The watch application source belongs in OB-wearos, not this patch bundle.
