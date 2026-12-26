# Title mod: CarPlay track titles in the cluster

**Runs permanently in the test car (as of 25.12.2026).** Titles, pause and source changes work, and new titles appear quickly. The everyday test over several days is still outstanding.

**Important on the head unit:** Always start scripts with `/bin/sh`. The head unit does not find `sh` alone. In the examples, the mod card is in `/sdc2`. If it is in `/sdc1`, adjust the path. If the car has only one USB port, you have to swap the iPhone and the USB LAN adapter.

Device: VW Touran 5T, Discover Media MIB2 Standard by Delphi, `MST2_EU_VW_P0231D`, HMI `H25.14.89`, variant `STD2Nav_EU`. On any other version, the install script aborts.

## What the mod does

When CarPlay is the audio source, the stock instrument cluster (from here on: cluster) only shows "Apple CarPlay". The mod replaces this text with title, artist and album.

- **Where the data comes from:** The Delphi program `CarPlay` reads the track data from the iPhone driver and reports it to the HMI over the internal interface `DSICarplay` (attribute 3). The stock VW HMI does not listen there. The mod registers as an additional listener. As a fallback, it reads the PPS file `nowplaying`, as long as nothing has ever arrived over DSI.
- **How it gets into the cluster:** The stock function for the station display in the cluster (BAP AudioSD, function 21) stays unchanged. The mod only places itself between this function and its send path. It changes only a message whose first text is exactly "Apple CarPlay". Everything else passes through unchanged: radio, USB, Bluetooth and Android Auto.
- **Without a title** (pause longer than 3 s with status "stopped", phone disconnected, invalid data) the stock text comes back.
- Texts are shortened to 72 bytes. This is the limit that the stock software itself sets. Umlauts are not cut in half. Emojis and symbols are removed; if the title consists only of these, the stock text "Apple CarPlay" stays.

## What is changed on the device

| File | Change | Stock file? |
|---|---|---|
| `/extbin/apps/hmi/HMI/runHMI.sh` | **none** | yes, stays byte-identical |
| `/extbin/apps/hmi/HMI/config/bundles.properties` | Lateload list `…,71` → `…,71,57`, plus 3 lines for bundle 57 | yes, backup on device and SD |
| `/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/` | new directory with 39 `.class` files (title, call and navi module; navi is off without `install.sh navi`) | no, new |
| `/extbin/apps/kombimod/` | switches, counters, backup | no, new |

**Why this way:** On Delphi units with 08xx, a changed `runHMI.sh` (size or checksum) leads to an "Emergency Update" after a few minutes (tetesh/mst2-delphi-mod, issue 7). That is why it stays untouched. The stock boot class path already contains an entry `$MIBJAR/TestInterface-H25.14.89` without ".jar". This file does not exist in the stock software; the real one is called `TestInterface-H25.14.89.jar`. The mod creates a class directory exactly there.

**Assumptions and what the test in the car showed (25.12.2026):** 1 is confirmed. On 2: no "Emergency Update" came in the first 15 minutes or so, nor after several restarts; the long term is open. 3 is confirmed.

1. The J9 VM accepts a directory in `-Xbootclasspath`. In Java this is standard. For this J9 2.3 there is much to suggest it: the class library of the head unit (`com.ibm.oti.vm.AbstractClassLoader` in `delphi.jxe`) explicitly treats entry type 1 as a directory (path + separator, file via `openFile`) and type 2 as a jar. However, this does not prove the native loading of the classes itself. If the assumption is wrong, the bundle loader does not find the class, reports an error and starts everything else normally (checked in the decompiled loader).
2. H25 does not check `bundles.properties` against `hashes.txt` at runtime. Two Delphi projects change this file on 08xx in the car, with no reported consequences. For H25 this is not proven. So after the installation, watch the unit for 15 minutes with the car parked (see below).
3. `/extbin` is writable when the HMI starts. If it is not, the mod does not start at all. `status.sh` then shows "Datenordner nicht beschreibbar" (data folder not writable).

## Requirements (all must be met, otherwise do not install)

1. **Emergency access tested beforehand:** You got a root shell on the head unit by telnet over USB Ethernet, see `paket/RECOVERY.md`, section "Test the emergency access first". Without working emergency access, **do not install**.
2. Your own original update `MST2_EU_VW_P0231D` is ready (level 3 of the recovery ladder).
3. Car is parked, battery on the charger, ignition on, head unit running.
4. SD card (FAT32) with the folder `titel-mod/`, with the classes built by yourself beforehand. You need `dateien/`, `pruefsummen.txt` and the `.sh` files. The head unit does not need `src/`, `test/` and `bauen.py`.

## Installation (by telnet)

How to set up the connection is described in `RECOVERY.md`. On the head unit:

```sh
ls /sdc1 /sdc2            # where is the card? Below: /sdc2
cd /sdc2/titel-mod
/bin/sh status.sh              # read only: stock state?
/bin/sh install.sh             # checks everything, aborts on any deviation without changes
```

At the end the script reports "FERTIG" (done). It has scheduled exactly **one trial start**.

**Trial start:** Restart the head unit (hold the power button for 10 seconds, or ignition off, open and close the door, wait 2 minutes, ignition on), or do nothing in the telnet shell and wait for the next start. Then:

1. Connect the iPhone by cable, play CarPlay music, look at the cluster (Audio menu).
2. **Let it run for 15 minutes with the car parked.** If a blue "Emergency Update" screen appears or the head unit restarts: run `/bin/sh uninstall.sh` immediately (see "Uninstall").
3. `/bin/sh /sdc2/titel-mod/status.sh` now shows `titel: probe-ok=ok` if the HMI ran for 60 seconds with the mod.

**Switch on permanently** (only after a successful trial start):

```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh titel
```

Switch off without uninstalling: `/bin/sh /sdc2/titel-mod/aktivieren.sh titel aus`.

## Protection mechanisms

| Protection | How |
|---|---|
| Kill switch | Put an empty file `kombimod-aus` on the SD card (root directory). At startup, the mod then does not start. While running, it notices the file within 2 s and rolls itself back. |
| Trial start | After `install.sh` the mod runs exactly once. It becomes permanent only after `aktivieren.sh`, and that only works if the trial start ran for 60 s without a restart of the HMI. |
| Crash counter | Every start that does not survive 60 s counts if the next start follows within 10 minutes. After 3 such starts in a row, the mod switches itself off permanently (`titel-aus-grund`). If the HMI restarts within the same boot before the mod has settled, the mod switches itself off immediately. |
| Error counter | From 20 caught errors on, the mod switches itself off and restores the stock state of the cluster function. |
| Stock behaviour | Every error ends with the stock text. The mod writes nothing into the stock lists of the HMI and does not shadow any stock class. |
| Log | Only in RAM, `/dev/shmem/kombimod.status` (one line). Detailed only with the file `/dev/shmem/kombimod-debug`, at most 64 KiB. No titles, names or numbers. |

## Uninstall

```sh
/bin/sh /sdc2/titel-mod/uninstall.sh
```

The script restores `bundles.properties` byte by byte from the backup (device, otherwise SD card) and verifies the checksum. After that it deletes the class directory and the data folder. If `bundles.properties` is neither in the stock state nor in the mod state, for example after a software update, the script aborts without changes. Only if you are sure: `/bin/sh uninstall.sh erzwingen`.

Without telnet, the SD card with `kombimod-aus` remains as the kill switch. Further levels are described in `paket/RECOVERY.md`.

## What has been checked (on the PC) and what has not

| Checked | Result |
|---|---|
| Compilation against the real classes from `MIBHMI.jxe` and `delphi.jxe` (J9 Foundation library, source level 1.3, class format 46) | no errors |
| Unit tests for text, shortening, umlauts, emoji, PPS parser, fuzzing with 2 × 20,000 random inputs | 9/9 |
| Integration test: **real Delphi bytecode** of `CurrentStationInfo`, `CurrentStationInfo_Status`, `BAPString`, `BAPStageObserver`, `ASLDatapoolImpl` runs on the PC in a simulated environment. Checked: replacing, rolling back, other sources untouched, lengths and stop delay. | 11/11 |
| Watchdog: trial start, crash counter, short trips, kill switch, broken counter files | 15/15 |
| Watchdog with a wrong system time (every start begins in 2015): normal starts, short starts, crash loop, display marker, trial start | 24/24 |
| Call module (`paket/anruf-mod/INSTALL.md`) against real Delphi bytecode | 13/13 |
| Navi module, Java part (`paket/navi-mod/JAVA.md`): ring reader, decoder, fuzzing, integration against real Delphi bytecode | 73/73 |
| Dry run of the scripts against copies of the stock files, with abort cases without changes, byte-by-byte uninstall, deliberately broken `cksum`, wrong gzip format, truncated check list, lock. Since 25.12.2026 also with a `mkdir` that fails in the temp folder, and without `sh` in the search path, as on the head unit | bash and mksh 82 OK each, plus update script 37 OK each / 0 errors (`test/trockenlauf-ergebnis.txt`) |
| Commands available on the head unit, taken from the firmware images (/proc/boot, /ffs, /extbin) | all commands used are present (gzip, cp, mv, rm, mkdir, sync, cat, mount); `cksum` is missing on the head unit, so the checksum is done with gzip |
| Four reviews by Codex with a focus on crash causes | 44 findings, all checked by ourselves: 37 incorporated, 1 refuted, 3 can only be clarified in the car, 3 left as a low residual risk |

**Test show (run and filmed in the car, 26.12.2026):** `navi-option.sh schau` shows 76 numbered images and 5 simulated approaches, `schau 12` holds only image 12, `test-aus` ends it. `navi-option.sh mithoeren` logs what the built-in navigation passes to the cluster. Only while parked.

**Confirmed in the car (25 and 26.12.2026):** On 26.12., `aktualisieren.sh` replaced the 9 changed navi classes, starting from an intermediate version with 38 classes. The way from the published version with 32 classes has only been checked on the PC. `install.sh`, `aktivieren.sh`, `aktualisieren.sh`, `navi-option.sh` and `status.sh` run on the shell of the head unit, the checksums by gzip are correct, all three modules start by themselves after a restart. **Never run on the head unit so far:** `uninstall.sh`. **Earlier, titles often arrived only after 20 to 30 s.** Since the driver part of the navi mod fetches all waiting iPhone packets, they arrive quickly. Without the driver part, the delay can occur again.

## Rebuild (on the PC)

```powershell
python -I paket\titel-mod\bauen.py
```

```powershell
sh paket/titel-mod/test/trockenlauf.sh "$PWD/firmware-dump/p0231d/extbin"
```

License note: our own code. It adopts the idea of the context wrapper from perkthefox/mst2-cluster-nav (CC BY-NC-SA 4.0). Non-commercial use only, see `LICENSE.md`.
