**An unofficial copy of [SideStore](https://github.com/SideStore/SideStore) 0.7.0** that:
- signs in again after Apple's change of 25 December 2026 (error -20970)
- keeps **Apple Health** working for apps that use it, on free Apple accounts
- reads the pairing file that iLoader adds

It has worked on one iPhone with iOS 27.2.1. It isn't made or supported by the SideStore team, and other phones may behave differently.

## Before you start
- **Back up your apps' data.** Never delete an app to fix a problem here: deleting it also deletes its data.
- You need a computer with [iLoader](https://github.com/nab138/iloader) **2.4.8 or newer**, a cable, a passcode on your iPhone, and the **LocalDevVPN** app on your iPhone.
- Use the **same Apple account** in iLoader and SideStore. If you already have apps installed this way, use the account that installed them.
- Never share your password or 6-digit code with anyone, in a chat or in an issue here.

## Install
1. Download **SideStore-health.ipa** below, on your computer.
2. Turn off any VPN on the iPhone. Connect it with the cable, unlock it, and tap **Trust**.
3. In iLoader, sign in and select your iPhone.
4. Choose **Import IPA** and pick the file. Don't use iLoader's own SideStore buttons: they install a different copy.
5. In iLoader, press **Manage Pairing File**, then **Place** next to SideStore.
6. If iPhone says the developer isn't trusted, open **Settings → General → VPN & Device Management** and trust it. If it asks for Developer Mode, turn it on in **Settings → Privacy & Security**.

## Set up sign-in (do this before signing in)
1. Open SideStore. In **Settings → User Customizations**, turn **On-Device Anisette** off. It restarts, so open it again.
2. In **Settings → Anisette Servers**, choose **Jkcoxson** and turn **Enable Auto Rotation** off.
3. In **Settings → User Customizations → Anisette Client Configuration**, set **Serial Number** to `C02000000000` (C02 and nine zeros), then tap **Save Overrides**.
4. Back in **User Customizations**, tap **Reset adi.pb**, keep **Keep header customizations** ticked, and tap **Reset & Sign Out**.
5. Close SideStore, open it again, and sign in **once**. Enter the 6-digit code quickly.

## Install and refresh apps
1. Unplug the cable, then turn on LocalDevVPN.
2. In **My Apps**, tap **+** and choose an app file, or press **Refresh All**.
3. Refresh every few days. With a free account, apps stop opening after 7 days.

## If something goes wrong
Change one thing, then sign in **once**. Too many attempts could lock your Apple account, so if it fails twice, wait until the next day.

| What you see | What to do |
|---|---|
| **-20970** | You're using a SideStore without the sign-in fix. Install the file from this page over it. |
| **-22410** "Try again" | Do all of "Set up sign-in" again, then sign in once. |
| **-29004** "environment mismatch" | Check the serial number above is saved, then **Reset adi.pb** and sign in once. |
| **401 or 503** | Do "Set up sign-in" again. If it still fails, wait a few hours or try another network. |
| **Asks for a pairing file, or says there is none** | VPN off, cable in. In iLoader: **Delete Stored Pairing**, unplug and reconnect, tap **Trust**, then **Manage Pairing File → Place**. Close and reopen SideStore. |
| **Still no pairing file** | Look in SideStore's **Settings → Pairing File Management**: "Remote Pairing File" should say **Configured**. If not, try **Wireless Pairing** on that page. |
| **iLoader doesn't show the iPhone** | Unlock it, use the cable, tap **Trust**, then press **Refresh** in iLoader. |
| **Refresh or install fails** | Check that LocalDevVPN is on and Wi-Fi is connected, then try again. |
| **Asks to revoke a certificate** | Stop first. Saying yes can stop apps you already installed from opening until you install them again. Don't delete them. |
| **App stopped opening after 7 days** | Don't delete it. Refresh it in SideStore, or install it again over the top. |
| **A second copy of an app appears** | Don't delete either one until you've checked which one has your data. It usually means a different Apple account was used. |

The sign-in steps come from what worked on that one iPhone and from [other users' reports](https://github.com/SideStore/SideStore/issues/1862). Apple can change this at any time.

**Still stuck?** Open an issue in this repository with the error number, your iOS version and the step you were on. Hide your Apple account email in pictures.

## Source and licence
Built from SideStore commit [`a6cb0e7`](https://github.com/SideStore/SideStore/tree/a6cb0e7) with the patches in [`tools/sidestore-healthkit`](https://github.com/kassemiero1/WATEEN/tree/main/tools/sidestore-healthkit). SideStore belongs to its authors and is shared under the GNU AGPL 3.0 licence, which also covers this copy.
