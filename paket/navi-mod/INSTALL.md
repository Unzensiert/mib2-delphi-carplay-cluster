# Navi mod: CarPlay turn arrows in the instrument cluster

**HIGH RISK, because the driver part hooks into the reception of all iPhone data.** It runs permanently in the test car (as of 26 December 2026), but it has only done so for a short time and only in a single car. Only for: Touran 5T, Delphi MIB2 Standard, train `MST2_EU_VW_P0231D`, HMI H25.14.89 STD2Nav_EU. The scripts refuse any other version.

## Status 26 December 2026

**Confirmed in the car**
- Arrows, distance and street appear, also on their own after a restart. With the earlier display (option 4), tested with Apple Maps and Google Maps.
- Test show filmed while parked: the cluster draws diagonal and sharp arrows, roundabout with the exact exit, side streets, fork, exit, lanes and the bar.
- New driver part `aae77805`: the iPhone accepts the extended identification (driver state 4 at the first attempt, no rejection, backlog 0, dropped 0). CarPlay ran normally.
- New display (option 7): one drive in town of about 7 minutes with a third-party navigation app. Left, right, U-turn and destination were correct. Above 300 m the number of metres was shown, below it the bar.
- The driver part fetches packets that were left behind. Since then, messages arrive about 7 ms apart instead of 2 s. CarPlay, music, calls and charging worked normally during this.
- Update from an older version with `aktualisieren.sh`, and a restart with the power button. In the test car, the script started from an intermediate version with 38 classes. The script in the repository expects the last published version of 25 December 2026 with 32 classes. The path from 32 classes is only checked on the PC.
- **Bar and lanes together** (test pictures while parked, 26.12.2026): drawn cleanly with 3 and with 6 lanes, nothing overlaps. Shown on a PC: arrow, bar and lanes in these pictures are byte for byte what option 7 sends on a real route.

**Not yet driven in the car with option 7**
- Roundabout, lanes, motorway exits and exit numbers, slight and sharp arrows, side streets. The cluster can draw them (test show). The conversion is only checked on the PC, the lanes with a real recording from Apple Maps. Whether the iPhone delivers them like this on the road is open: no lane message came on the test drive.
- Apple Maps and Google Maps with option 7.
- A call through Teams.

**Noticed on the test drive** (from the log)
- The app recalculated often, 8 times in 6 minutes. Each time "follow the road" without text was shown for 0.5 to 1 second. Once the display disappeared completely for half a second.
- At the start of the route and after every recalculation the measured speed is forgotten. The arrow then comes immediately, even above 300 m. With an app that recalculates often, the 300 m rule therefore applies only sometimes.
- The distance number is rounded to 100 m. Below 10 m only the arrow is shown, without number and bar. The app sometimes reported 0 m as early as 9 seconds before the turn.
- Distances from the app stood still while the car was stopped and jumped afterwards. That comes from the app.
- With an app that reports this much, the log in RAM only lasts for about 15 minutes of guidance per start of the unit. Restart the unit before a test drive.

**Open**
- Long-term test over several days, uninstall with `uninstall.sh` on the head unit.
- The iPhone sometimes reports distances only every few seconds, once there were 15 s in between. The number of metres then jumps. The reason is not known.

## The 2-second bug in the stock driver

`ipod-drvr-iap2.so` processes exactly one packet per USB wake-up. If two packets arrive for one wake-up, one is left behind. Because the head unit allows the iPhone only one unacknowledged packet, every message after that waits for the iPhone's retransmission after 2000 ms. This slows down everything that comes over this connection, including track titles. Measured in the car, reproduced in the simulator with the real driver code, and fixed by fetching the leftover packets. mst2-cluster-nav describes the same behaviour for TechniSat units.

**Important on the head unit:** Always start scripts with `/bin/sh`, the head unit does not find `sh` alone. In the examples, the mod card is in `/sdc2`. If it is in `/sdc1`, adjust the path. If the car has only one USB port, you have to swap the iPhone and the USB LAN adapter.

## What it does

1. **Driver part** (`libkombinav.so`): tells the iPhone when it is plugged in that there is a cluster for turn instructions, and reads the route data as it passes through.
2. **Java part** (module `navi` in the title mod package): turns this into arrow, distance and street in the cluster.

**No stock file is changed for the arrows part.** The only new items are `/extbin/apps/bin/mm-ipod` (start script) and `/extbin/apps/kombinav/`. The head unit finds the start script before the original, and the script always starts the original.

## Requirements

1. Emergency access by telnet tested (`paket/RECOVERY.md`, section 0).
2. **The title mod has been running in the car for several days without problems.** It proves that this way of installing works on your head unit.
3. The folders `titel-mod` and `navi-mod` are **next to each other** on the SD card.
4. Car parked, ignition on, battery charger connected. iPhone unplugged.

## Step by step

Every step has its own test. Only continue when it works.

**1. Install the driver part, still switched off**
```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh
```
The script first checks on the head unit whether the library can be loaded. Then plug in the iPhone: CarPlay must run completely normally. Unplug the iPhone.

**2. Trial start of the driver part, once**
```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh probe
```
Plug in the iPhone and use CarPlay for 5 minutes: music, a phone call, start navigation. The cluster does not show arrows yet. Do not unplug the iPhone during this, the trial start is valid for one plug-in only. Then:
```sh
/bin/sh /sdc2/titel-mod/status.sh
```
The line **"Treiberzustand"** (driver state) shows how far it got (table below). **4 is the goal**, for this a route must be running on the iPhone. If it still says "Probestart noch nicht verbraucht" (trial start not used yet), the mod was not running at all. After unplugging, the original automatically applies again.

Only continue with step 3 if CarPlay ran cleanly and the state was 2, 3 or 4.

**3. Driver part permanently on**
```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh an
```

**4. Switch on the Java part**
```sh
/bin/sh /sdc2/titel-mod/install.sh navi
```
Restart the head unit, plug in the iPhone, start a route in Apple Maps, and watch for at least 2 minutes **while parked**. Then do a short test drive, ideally with a passenger. Only then:
```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh navi
```

## Options: how the route is reported to the cluster

You can switch by telnet within seconds, without a restart and without new files:

```sh
/bin/sh /sdc2/titel-mod/navi-option.sh            # shows the current choice
/bin/sh /sdc2/titel-mod/navi-option.sh 2          # option 2 permanently
/bin/sh /sdc2/titel-mod/navi-option.sh wechsel    # all in turn, 30 s each, the number is shown before the street name
/bin/sh /sdc2/titel-mod/navi-option.sh bild rechts 2   # while parked: trigger an arrow immediately, without iPhone
/bin/sh /sdc2/titel-mod/navi-option.sh test       # while parked: all test images, 7 minutes
/bin/sh /sdc2/titel-mod/navi-option.sh schau      # while parked: test show with 81 numbered images, schau 12 = only image 12
/bin/sh /sdc2/titel-mod/navi-option.sh test-aus
```

| Option | Modelled on | Display type (39) | Route guidance (17) | Bar |
|---|---|---|---|---|
| 1 | previous mod, order as in mst2-cluster-nav | as stock | last | no |
| 2 | AAtoKombi (Android Auto) | fixed 0 = arrows | first | yes, with number of metres |
| 3 | stock navigation | as stock | first | yes, without number of metres |
| 4 | like 2 | fixed 0 | first | no |
| 5 | like 2, in three steps with a pause of a good 1 s each | fixed 0 | after the view | yes |
| 6 | like 2, arrow always instead of only from 1000 m | fixed 0 | first | yes |
| 7 | **new display**, default since 26 December 2026 | fixed 0 | first | below 300 m instead of the number of metres |

On the PC, for four turns, option 3 is byte-identical to what the real stock code sends for the same turn (functions 17, 18, 20 to 23, 38, 39). Only option 7 sends lanes (24), via the stock function. The mod does not send destination info (46).

**Option 7** shows more than the others: slight and sharp arrows, roundabout with the exact exit, fork for keep left or keep right, motorway exit with the motorway continuing, side streets, lanes and the exit number before the street name. The arrow comes from 300 m in town and from 1000 m when driving fast. Above 300 m the number of metres is shown, below it the bar. Back to the old display: `navi-option.sh 4`.

**Test images only while parked.** A real CarPlay route and the built-in navigation always take priority.

## How far did it get?

`/bin/sh /sdc2/titel-mod/status.sh` shows the "Treiberzustand" (driver state) since the head unit started:

| State | Meaning |
|---|---|
| 1 | Extension offered to the iPhone |
| 2 | iPhone has accepted it |
| 3 | Head unit has asked for route data |
| 4 | **Route data is arriving** |
| 5 | iPhone has rejected it or the SD kill switch is active. CarPlay runs as stock. |
| 6 | Extension did not fit into the identification. CarPlay runs as stock. |

Below it is the line **"Start-Anfrage"** (start request). It shows how far the request for route data got:

| Display | Meaning |
|---|---|
| (line missing) | Not tried yet. The attempt comes about 2 s after state 2. |
| "Verbindung zum iPhone noch nicht bereit" (connection not ready yet) | The driver has not released the connection yet. New attempt every 5 s. |
| "Senden laeuft gerade (bleibt das stehen: haengt)" (sending in progress; if this stays, it is stuck) | If this stays, sending is stuck. |
| "Senden fehlgeschlagen, Fehler …" (sending failed, error …) | With error number. 260 = iPhone did not answer in time. |
| "Senden fehlgeschlagen, USB-Verbindung gestoert (Hinweis: Fehler …)" (sending failed, USB connection disturbed) | Usually the iPhone was just unplugged. The error number is only a hint. |
| "gesendet, iPhone hat den Empfang bestaetigt" (sent, iPhone has confirmed receipt) | Belongs to state 3. If it stays like this, the iPhone is not delivering data: is a route running? |

The line **"Nachgeholt"** (fetched later) counts packets that the stock driver would have left behind. **"Rueckstau"** (backlog) should be 0 times ("0-mal"), **"verworfen"** (dropped) 0.

All values are only in RAM and are gone after a restart of the head unit. Street names are not stored there. "navi: Treiberzustand -1" (navi: driver state -1) is normal as soon as the iPhone is unplugged: the driver has then ended, and the Java part no longer gets a sign of life.

## Switching off and uninstalling

- **Without telnet:** put an empty file `kombimod-aus` on the SD card, insert it, wait a few seconds, unplug the iPhone and plug it in again. To switch on again: delete the file or remove the card, and restart the head unit.
- **Only arrows off:** `/bin/sh /sdc2/titel-mod/aktivieren.sh navi aus`
- **Remove the driver part:** `/bin/sh /sdc2/navi-mod/uninstall-nativ.sh`
- **Remove everything:** `/bin/sh /sdc2/titel-mod/uninstall.sh`. This also switches off the driver part. Afterwards, run `uninstall-nativ.sh` to remove what is left.
- **By hand:** see `paket/RECOVERY.md`, level 2.

## Protection against crashes

- If the iPhone rejects the extension, the head unit identifies itself as stock on the next attempt (automatic, immediate).
- Three starts of less than about 20 seconds in a row: no mod until the head unit is restarted. This also happens if you quickly replug the iPhone three times. The arrows are then missing until you restart the head unit.
- The driver part does not evaluate anything, it only copies. Errors in the evaluation happen in Java and are caught there.
- The Java part counts crashes while it hooks itself into the HMI and in the first 60 seconds of the display, and switches itself off after three. If the head unit crashes repeatedly later, for example at the end of a route, please switch it off by hand.
- The trial start is valid only for exactly this library. After an update of the driver part, run `install-nativ.sh probe` again, do one drive with the iPhone, then `install-nativ.sh an`. This is how it went in the test car on 26 December 2026 (driver part `a80c4b9a` to `aae77805`).
- If the iPhone rejects the extended identification, `status.sh` shows "Bis zum Neustart aus" (off until the restart), and `install-nativ.sh an` refuses. Then go back to the previous driver part in the folder `navi-mod-alt`. This folder is not in the repository. Create it yourself for the way back: a copy of `paket/navi-mod` from the previous commit with the library built there (`libkombinav.so`, CRC-32 a80c4b9a, 10144 bytes).
- If the lane display fails three times, the Java part switches off only the lanes until the next start of the head unit. The arrows keep running, and the log says "Spuren abgeschaltet" (lanes switched off).
- If the iPhone driver crashes anyway, as far as we currently know CarPlay is gone until you plug in again. Whether the head unit restarts in this case is **not confirmed**.

## What you see and what you do not see

- Option 7: arrows in 45-degree steps, roundabout with exit direction, fork, exit, side streets, lanes. The arrow appears from 300 m in town and from 1000 m when driving fast, before that "follow the road" with distance.
- Options 1 to 6: arrows only for left, straight on, right and U-turn. Slight, normal and sharp look the same. The arrow appears from about 1000 m (option 6: always). No lanes.
- If CarPlay does not know the next step yet, for example in a car park, "follow the road" appears without distance.
- Lanes, side streets and exit numbers only appear if the app sends them. On the test drive, none of them came.
- The cluster draws only the next maneuver. It ignores a second one behind it.
- If the built-in navigation is guiding, it has priority.
- Apps must deliver the data. In the test, Apple Maps and Google Maps showed arrows.

**Do not rely on the arrows on the road until you have checked them on routes you know.**

## Build and tests (PC)

Results from 26 December 2026: 28 of 28 simulator tests, dry run with bash and mksh 55 OK each. Whole chain 11/11 (as of 25 December 2026). `takt_alter_stand_zeigt_rueckstand` reproduces the 2-second bug, `takt_neuer_stand_ohne_rueckstand` checks the fix. Some tests compare with older versions of the library (`test/alt/`). These are not in the repository, and without them these tests are skipped.

`python -I bauen_nativ.py` builds the library. Tests: `test/alle.sh` (simulator with the real driver), `test/trockenlauf_nativ.sh`, `test/kette.py` + `test/Kette.java` (whole chain).

Based on: tetesh/mst2-delphi-mod (PolyForm Noncommercial 1.0.0), mst2-cluster-nav (CC BY-NC-SA 4.0), AAtoKombi (CC BY-NC 4.0). Non-commercial only, see `LICENSE.md`.
