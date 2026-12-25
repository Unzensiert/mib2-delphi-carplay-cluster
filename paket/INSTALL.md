# Complete guide: new installation from the stock state

Track titles, calls and turn arrows from CarPlay in the instrument cluster. Only for VW MIB2 Standard by Delphi with `MST2_EU_VW_P0231D`, HMI `H25.14.89` STD2Nav_EU. The scripts check this and otherwise stop without changing anything.

**Status 25 December 2026:** All three parts run permanently in a single car (Touran 5T, cluster with a monochrome display). There they were installed one after the other and with intermediate versions. The procedure here summarises this. In one go, it has only been checked on a PC against copies of the stock files.

**At your own risk.** The head unit can become unusable. Never work on the head unit while driving.

## Before you start

1. Read `RECOVERY.md`. **Test section 0 (emergency access by telnet) on the unmodified head unit.** If it does not work: do not install.
2. Have your own original update `MST2_EU_VW_P0231D` ready.
3. Connect a battery charger, car parked, ignition on, iPhone unplugged.
4. SD card (FAT32): put the folders `titel-mod` and `navi-mod` next to each other in the root directory. Compare the checksums. There must be no file `kombimod-aus` on the card.

In the examples, the card is in `/sdc2`. Every step needs the previous one to have succeeded. If "ABBRUCH" (aborted) appears, stop.

## Stage 1: Track titles

```sh
/bin/sh /sdc2/titel-mod/status.sh
/bin/sh /sdc2/titel-mod/install.sh
```

Restart the head unit, plug in the iPhone, play music, watch for 15 minutes while parked. If `status.sh` then shows `titel: probe-ok=ok` and everything ran normally:

```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh titel
```

## Stage 2: Calls

```sh
/bin/sh /sdc2/titel-mod/install.sh anruf
```

Restart the head unit, make a phone call through CarPlay, check, then:

```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh anruf
```

## Stage 3: Arrows (high risk)

Only when stage 1 has run for several days without problems. iPhone unplugged, USB LAN adapter plugged in:

```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh probe
/bin/sh /sdc2/titel-mod/install.sh navi
```

`install.sh navi` sets option 4 (arrow and number of metres, no bar). Restart the head unit and wait 2 minutes.

**While parked, without iPhone:** `/bin/sh /sdc2/titel-mod/navi-option.sh bild rechts`. An arrow to the right must appear in the "Navigation" view. Then `navi-option.sh test-aus`.

**With iPhone:** Unplug the USB LAN adapter, plug in the iPhone and do not unplug it in between. Check music, a call and charging, then start a route in Apple Maps. Then, without a restart, plug the USB LAN adapter in again and run `status.sh`. Goal: "Treiberzustand" (driver state) 4, "Rueckstau" (backlog) 0 times ("0-mal"), "verworfen" (dropped) 0.

If everything was fine:

```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh an
/bin/sh /sdc2/titel-mod/aktivieren.sh navi
```

## Switching off and uninstalling

| What | How |
|---|---|
| Off immediately, without telnet | Insert an SD card with an empty file `kombimod-aus`, unplug the iPhone and plug it in again |
| Only one part off | `/bin/sh /sdc2/titel-mod/aktivieren.sh titel aus` (or `anruf aus`, `navi aus`), then restart |
| Remove the driver part | `/bin/sh /sdc2/navi-mod/uninstall-nativ.sh` |
| Remove everything | `/bin/sh /sdc2/titel-mod/uninstall.sh`, then `/bin/sh /sdc2/navi-mod/uninstall-nativ.sh` |

The uninstall has been checked byte by byte on a PC, but `uninstall.sh` has never been run on the head unit.

## Details

`titel-mod/INSTALL.md`, `anruf-mod/INSTALL.md`, `navi-mod/INSTALL.md`, `CRASH-CHECKLIST.md`.
