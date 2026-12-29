# Complete guide: new installation from the stock state

Track titles, calls and turn arrows from CarPlay in the instrument cluster. Only for VW MIB2 Standard by Delphi with `MST2_EU_VW_P0231D`, HMI `H25.14.89` STD2Nav_EU. The scripts check this and otherwise stop without changing anything.

**Status 29 December 2026:** All three parts run permanently in a single car (Touran 5T, cluster with a monochrome display), since 26 December with the new display (option 7) and the driver part `aae77805`. In that car they were installed one after the other and with intermediate versions. The procedure here summarises this. In one go, it has only been checked on a PC against copies of the stock files.

**At your own risk.** The head unit can become unusable. Never work on the head unit while driving.

## Before you start

1. Read `RECOVERY.md`. **Test section 0 (emergency access by telnet) on the unmodified head unit.** If it does not work: do not install.
2. Have your own original update `MST2_EU_VW_P0231D` ready.
3. Connect a battery charger, car parked, ignition on, iPhone unplugged.
4. SD card (FAT32): put the folders `titel-mod` and `navi-mod` next to each other in the root directory. Compare the checksums. There must be no file `kombimod-aus` on the card.

In the examples, the card is in `/sdc2`. Every step needs the previous one to have succeeded. If "ABBRUCH" (aborted) appears, stop.

## Restarting the head unit

- **Fast:** Hold the power button for about 10 seconds, until the screen goes dark and the VW logo appears. Proven in the test car (26 December 2026). Reconnect telnet afterwards.
- **Or:** Ignition off, lock the car, wait a good 2 minutes, ignition on.
- Not by telnet: on related Delphi head units, `shutdown` only switches the unit off (not tried ourselves).
- **Short starts are not a problem** (since the version of 29 December 2026). The mod does not count them and does not switch itself off because of them.
- Since 26.12.2026 the system time of the head unit in the test car starts at 1 February 2015 at every start. The mods run normally with it. Details: `navi-mod/JAVA.md`, section "Wrong system time".
- **In return there is no automatic protection against a restart loop.** If the head unit keeps restarting because of the mod, insert an SD card with an empty file `kombimod-aus`. Keep such a card in the car.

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

`install.sh navi` sets option 7: fine arrows, above 300 m the number of metres, below that the bar. The earlier display (only left, right, straight on, always the number of metres) is option 4: `navi-option.sh 4`. Restart the head unit and wait 2 minutes.

**While parked, without iPhone:** `/bin/sh /sdc2/titel-mod/navi-option.sh bild rechts`. An arrow to the right must appear in the "Navigation" view. Then `navi-option.sh test-aus`.

**With iPhone:** Unplug the USB LAN adapter, plug in the iPhone and do not unplug it in between. Check music, a call and charging, then start a route in Apple Maps. Then, without a restart, plug the USB LAN adapter in again and run `status.sh`. Goal: "Treiberzustand" (driver state) 4, "Rueckstau" (backlog) 0 times ("0-mal"), "verworfen" (dropped) 0, no line "Bis zum Neustart aus" (off until the restart).

If everything was fine:

```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh an
/bin/sh /sdc2/titel-mod/aktivieren.sh navi
```

## Updating from the version of 26 December 2026 (option 7)

Only one class changes. Titles, calls, arrows, the chosen option and the driver part stay as they are. Leave `navi-mod` on the card alone.

1. On the card, replace only the folder `titel-mod` (keep `titel-mod/backup`).
2. By telnet:

```sh
/bin/sh /sdc2/titel-mod/aktualisieren.sh
```

3. Restart the head unit. Done.

No trial start and no `aktivieren.sh`. At the end the script names the state of each module ("dauerhaft an" = permanently on). If the old counter had switched a module off, the script switches it on again. On any other version it aborts without changes (list `pruefsummen-alt.txt`).

This is how it ran in the test car on 29 December 2026. The arrow classes there differ slightly (see `BUILDING.md`), so the exact path from the published version has only been checked on a PC.

**From an older version** (25 December 2026, 32 classes, driver part `a80c4b9a`): first follow the steps in this section of the previous version of this repository (commit `ad00d62`), then the steps above. Or run `uninstall.sh`, restart, and install again. Note that `uninstall.sh` has never been run on a real unit.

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
