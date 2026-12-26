# Recovery ladder for the head unit (Touran 5T, Delphi MIB2 Standard, P0231D)

Levels from the most harmless to the most involved. Always start with the lowest level that fits. Proven facts and assumptions are marked separately.

**Basic rule: Do not install anything without emergency access that was tested beforehand (section 0).**

**Important on the head unit:** Always start scripts with `/bin/sh`. The head unit does not find `sh` on its own. In the examples, the mod card is in `/sdc2`. If it is in `/sdc1`, adjust the path. If the car has only one USB port, you have to swap the iPhone and the USB LAN adapter.

**Emergency access proven (one test car, December 2026):** Telnet to 192.168.1.4 works as root without a password, immediately after plugging in the adapter. Test menu and developer mode were not needed. The access survives restarts. Missing Telnet without the adapter is not an emergency. FTP rejects root without a password, so transfer files by SD card.

## Restarting the head unit (not an emergency)

- **Fast:** Hold the power button for about 10 seconds, until the screen goes dark and the VW logo appears. Proven in the test car (26 December 2026). Reconnect Telnet afterwards.
- **Or:** Ignition off, lock the car, wait a good 2 minutes, ignition on.
- Not by Telnet: on related Delphi head units, `shutdown` only switches the unit off (not tried ourselves).
- **Only restart when the head unit has been running for more than 2 minutes.** A mod part that ran for less than 60 seconds counts as a failed start. After three failed starts in a row, it switches itself off.
- Since 26.12.2026 the system time of the head unit in the test car starts at 1 February 2015 at every start. The mods run normally with it. **But because of this every start that is too short counts, even with days in between: three times in a row under 2 minutes, and titles, calls and arrows switch themselves off** until `install.sh` runs again. Details: `navi-mod/JAVA.md`, section "Wrong system time".

## 0. Test the emergency access first (without the mod, on the unmodified head unit)

### Hardware

| Part | Note |
|---|---|
| USB Ethernet adapter **for the head unit** with chipset **ASIX AX88772A/B** | Edimax EU-4208 (AX88772B), works. **No** Realtek RTL8152/8153 on the head unit. |
| Adapter **on the computer** | any, the chipset does not matter here. |
| LAN cable | directly head unit adapter ↔ Mac adapter |
| Computer | with Telnet (see below) |
| Diagnostic tool | VCDS, OBDeleven or OBD11, for control unit 5F (developer mode) |
| Battery charger | Head unit and ignition stay on for a long time, the battery voltage must not collapse (crash cause 17: interrupted installation) |
| SD card FAT32 | for mod files and kill switch. At least 8 GB for level 3. |

### Set up Telnet on the Mac (once)

macOS has not included Telnet since 10.13:

```sh
brew install inetutils
```

Fixed address for the USB LAN adapter: **System Settings → Network → (USB LAN adapter) → Details → TCP/IP**. "Configure IPv4: Manually", IP address `192.168.1.10`, subnet mask `255.255.255.0`, leave Router empty.

### Procedure

**In the test car, steps 3 to 6 were enough.** Steps 1 and 2 come from Robpol86 (Delphi 08xx, US unit) and were not needed here.

Source: <https://robpol86.com/mib2_comp_media.html>

1. With the diagnostic tool, switch on **developer mode** in control unit **5F** (adaptation "Developer Mode" or, in German, "Entwicklermodus", set to active). Write down the old value first.
2. Restart the head unit. In the test menu (green engineering menu, according to Robpol86 reachable after enabling developer mode), switch on **Ethernet**.
3. Plug the Edimax adapter into the USB port of the head unit (centre console), LAN cable to the Mac.
4. On the Mac, in the terminal:
   ```sh
   ping 192.168.1.4
   telnet 192.168.1.4
   ```
   According to Robpol86, log in as `root` without a password.
5. Success: the command prompt of the head unit. Check, but do not change anything:
   ```sh
   echo $PATH
   type mkdir sync cat chmod gzip mv
   ls /extbin/apps/hmi/HMI/ /sdc1 /sdc2
   mount
   gzip -c -n < /extbin/apps/hmi/HMI/runHMI.sh > /tmp/k.gz && gzip -lv /tmp/k.gz
   gzip -c -n < /extbin/apps/hmi/HMI/config/bundles.properties > /tmp/k.gz && gzip -lv /tmp/k.gz
   rm /tmp/k.gz
   ```
   If `type` reports "not found" for a command, enter `PATH=$PATH:/ffs/bin:/ffs/sbin; export PATH` before anything else and check again.

   The head unit has **no `cksum`** (finding of 22 December 2026 from the firmware images), hence the detour via `gzip`. The second line of each output contains the checksum (column `crc`) and the size (column `uncompressed`). Expected (stock state): runHMI.sh `a0645886` and `12815`, bundles.properties `c18faf62` and `8685`. If the package is already on the card, `/bin/sh /sdc2/titel-mod/status.sh` shows the same more conveniently. If the values differ, do not install. Find out why first.
6. End Telnet (`exit`). Developer mode may stay on while you are testing the mods. Afterwards, set it back to the value you wrote down.

If step 4 does not work: **do not install.**

Windows instead of Mac (only as a supplement): enable the Telnet client under "Windows Features", set the adapter IPv4 to 192.168.1.10/24, then `telnet 192.168.1.4`.

## 1. SD kill switch (without Telnet)

Applies to the title, call and navigation mods. For the driver part of the navigation mod, wait a few seconds after inserting the card, then unplug the iPhone and plug it in again.

1. On the Mac, put an **empty file** `kombimod-aus` into the root directory of a FAT32 SD card:
   ```sh
   touch /Volumes/<CARD>/kombimod-aus
   ```
2. Insert the card into the head unit. If the mod starts at the next start of the HMI, it gives up immediately. If it is currently running, it reverts itself within about 2 s, and the cluster shows "Apple CarPlay" again.
3. Leave the card inserted until level 2 is done.

This only works if the HMI starts and loads the mod. The kill switch does not undo a change to `bundles.properties`.

## 2. Uninstall via Telnet

**Note:** `uninstall.sh` has never been run on a real unit, only against copies of the original files.

If Telnet works (section 0), use the script:

```sh
cd /sdc2/titel-mod        # or /sdc1, see "ls /sdc1 /sdc2"
/bin/sh uninstall.sh
```

If the script is missing or does not run, do the same steps by hand. Enter each line separately:

**1. Switch off the driver part of the navigation mod** (does no harm if it is not installed):

```sh
mount -uw /extbin
rm -f /extbin/apps/kombinav/an /extbin/apps/kombinav/probe /extbin/apps/bin/mm-ipod
sync
```

The stock system only has `/extbin/apps/usr/bin/mm-ipod`. Do **not** delete that file. The folder `/extbin/apps/kombinav` may stay, it has no effect without the start script.

**2. Check the backup and restore it:**

```sh
gzip -c -n < /extbin/apps/kombimod/backup/bundles.properties.orig > /tmp/k.gz && gzip -lv /tmp/k.gz
```

Expected `crc` = `c18faf62`, `uncompressed` = `8685`. Otherwise use the backup from the SD card: `/sdc2/titel-mod/backup/bundles.properties.orig`.

```sh
cp -p /extbin/apps/kombimod/backup/bundles.properties.orig /extbin/apps/hmi/HMI/config/bundles.properties
gzip -c -n < /extbin/apps/hmi/HMI/config/bundles.properties > /tmp/k.gz && gzip -lv /tmp/k.gz
rm /tmp/k.gz
rm -rf /extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89
rm -rf /extbin/apps/kombimod
sync
```

Then restart the head unit. `runHMI.sh` was never changed by the title mod, so it does not have to be restored.

If only the HMI does not start (screen black, Telnet works): level 2 is enough. Restart after `cp` and `rm`.

## 3. Reflash by SD card with the original update

Source of the files: your own original update `MST2_EU_VW_P0231D`. Have it ready beforehand (4.63 GiB unpacked, 1,676 files, largest 224 MiB, so it fits on FAT32).

1. Unpack the archive on the Mac (e.g. with "The Unarchiver" or `7z x`). **The contents of the top level** go into the root directory of an empty FAT32 card (≥ 8 GB): the file `metainfo2.txt` and the folders `STD2Nav_EU_VW`, `STD2Plus_EU_VW`, `STD2_EU_VW`, `ALPS_BT_CU`. Proven by the archive listing: `metainfo2.txt` is in the root of the archive.
2. Battery charger on, ignition on, doors closed.
3. Insert the card into the head unit. Start the update in the menu: **Menu/Setup → System information → Software update** (usual on MIB2 Standard; exact name in your language not checked). Alternatively in the engineering menu under "Software update". Select SD as the source, confirm the update.
4. Do not interrupt it. It can take more than an hour.

What this does (according to `metainfo2.txt`, proven): `EXTBIN_APPS.bin` is written to `/extbin/apps_bak/` (`DeleteDestinationDirBeforeCopy = "True"`). In addition, there are the system images EMB, STDB, STDF etc. **Assumption:** This completely replaces `/extbin/apps` including `bundles.properties`, and your own directories in it disappear as well. Whether `/extbin/apps/kombimod` is also deleted is not proven.

Requirement: The HMI must run far enough for the menu to be reachable. **Open:** Whether Delphi units without a running HMI have a forced update mode (e.g. when starting with the card inserted, or via the blue "Emergency Update" screen that appeared in the 08xx projects) is not reliably documented in public.

## 4. Last resort

**Assumption:** Workshops also install the software by SD card or USB. They use diagnostics only for coding and component protection. A reflash via OBD is not realistic, because around 4.6 GiB over the vehicle bus would take too long.

If the head unit neither starts far enough for an SD update nor is reachable via Telnet, what remains is:

- a **repair service** that writes the memory of the head unit directly, or
- a **replacement unit** (mind component protection and coding).

**Your own ways to recover are Telnet (level 2) and the SD update (level 3).** OBD is only for coding, for example developer mode.

## Which level does each mod component need in the worst case?

| Component | What can go wrong | Worst case | Level |
|---|---|---|---|
| Title mod, Java classes (`TestInterface-H25.14.89/`) | Error in the mod | The mod switches itself off (error counter, trial start, crash counter). Cluster shows "Apple CarPlay". | 1, otherwise 2 |
| Title mod, `bundles.properties` | H25 does check the file after all (open) and reacts like 08xx does for runHMI.sh, with "Emergency Update"/EMB | Head unit starts into the emergency update | 2 if Telnet still works, otherwise 3 |
| Title mod, class directory is not accepted by J9 | Bundle does not start, error message in the log | Stock behaviour | none needed, 2 only for cleaning up |
| Navigation mod, driver part (`bin/mm-ipod`, `kombinav/`) | iPhone rejects it, or the iPhone driver crashes | CarPlay fails. Whether the head unit restarts in this case is open (never happened in testing). Kill switch and short-run counter take effect the next time the iPhone is plugged in. | 1, otherwise 2 |
| Navigation mod, Java part (same bundle) | wrong arrows or no arrows | Module switches itself off, stock display | 1, otherwise 2 |
| Call mod (`kombimod.anruf`, same bundle) | Cluster reacts unexpectedly to the call messages sent by the mod itself (works in the test car; rarely the name stayed after a call) | Call display wrong or empty; delete the switch `anruf-an` or use the kill switch | 1, otherwise 2 |
