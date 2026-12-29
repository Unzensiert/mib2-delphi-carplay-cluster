# Changelog

Newest first. "In the car" always means the one test car (Touran 5T, monochrome cluster).

## 29 December 2026: short starts no longer switch the mod off

### Changed

- **The counter over several starts is gone** (`Waechter.java`, one class). Before, three starts in a row that ended before the mod had settled switched off titles, calls and arrows for good. With the wrong system time described below, harmless short starts were enough. Now a marker that was left behind is only deleted, never counted.
- **`aktualisieren.sh`** updates from the previous published state (option 7, 39 classes). It replaces only this one class, needs no trial start, keeps all settings, and switches modules back on that the old counter had switched off. On any other state it stops without changes.

### What this means

- **There is no automatic protection against a restart loop any more.** If the unit keeps restarting because of the mod, insert an SD card with an empty file `kombimod-aus`, or use telnet. Keep such a card in the car.
- Still there: the kill switch, the trial start of a new installation, switching off when the HMI restarts within the same boot before the mod has settled, and switching off after too many errors of its own.

The mod has been running in my car every day for several days without problems. This update is now installed there too: it ran without errors, and all three modules were on after the restart.

## 26 December 2026, later: checks after the first drive

No change to the code that runs in the car. New tests and documentation only.

### Checked in the car

- **Bar and lanes together.** Option 7 sends the distance bar and the lanes at the same time below 300 m. Two test pictures while parked showed that the cluster draws this cleanly, with 3 and with 6 lanes, nothing overlaps.

### Checked on a PC only

- In those test pictures arrow, bar and lanes are byte for byte what option 7 sends on a real route with the same data. One difference remains: the test pictures used the display type of the stock software, option 7 sets it itself.
- With the same data the stock software sends the same bytes for bar and lanes as option 7. The stock code has no rule that suppresses one of them.

### Found: the system time of the unit can fall back to 2015

- In the test car the system time has started at 1 February 2015, 07:00 UTC at every start since a restart with the power knob. The clock shown to the driver is correct. Cause, read from the stock software: a start program sets this fixed fallback when the clock of a companion processor delivers nothing valid.
- Normal use is not affected. But the rule "a failed start only counts if the next start follows within 10 minutes" no longer works. Three starts in a row that each end before the mod has settled, about 2 minutes after switching on, switch off titles, calls and arrows until they are enabled again by telnet. One normal start in between resets the counter.
- The stock software never stops its bundles in an orderly way. A start marker that was left behind is therefore no proof of a crash.
- 24 new tests cover this situation. A remedy has been designed and tested but is not installed and not published yet.

### Still not checked in the car

Roundabouts, motorway exits, slight and sharp turns and lanes on a real route with Apple Maps, a call through Teams, and `uninstall.sh` on a real unit.

## 26 December 2026: display option 7 (finer arrows, lanes, exits)

### New

- **Display option 7**, the default for new installs. The old display stays available as option 4 (`navi-option.sh 4`).
  - Turn arrows in 45 degree steps, so slight, normal and sharp turns look different.
  - Roundabout symbol with the exit direction in 22.5 degree steps.
  - Fork symbol for "keep left" and "keep right".
  - Motorway exit drawn as a slip road while the motorway continues.
  - Side roads of the junction, if the app sends them.
  - Lane guidance through the stock lane function of the cluster, if the app sends lanes.
  - Exit number in front of the street name.
  - The arrow appears from 300 m at low speed (below about 60 km/h) and from 1000 m at higher speed.
  - Above 300 m the cluster shows the distance as a number, below 300 m a bar instead.
- **Driver part** (`libkombinav.so`, CRC-32 `aae77805`, 10364 bytes): additionally registers lane guidance and asks the phone for exit information. Every third attempt uses the old, simpler request, in case a phone does not like the new one.
- **Test show** (`navi-option.sh schau`): 81 numbered test pictures, shown while parked. This is where [CLUSTER-PICTURES.md](CLUSTER-PICTURES.md) comes from.
- **Update script** (`aktualisieren.sh`): updates from the previously published state. It only replaces the navigation classes and refuses any other starting state.
- If the lane display fails three times, only the lanes are switched off until the next restart of the unit. The arrows keep running.
- The RAM log now records more message fields as numbers. It still contains no street names.

### Unchanged

Titles, calls and the base classes. 19 classes are byte-identical to the previous state.

### Checked in the car

- The phone accepts the extended registration: route data arrived on the first attempt, no rejection, no backlog, nothing dropped. CarPlay, music and charging worked normally.
- One city drive of about 7 minutes with option 7 and a third-party navigation app. Left, right, U-turn and destination were correct. The number was shown above 300 m and the bar below.
- The test show was filmed while parked. The cluster draws slight and sharp arrows, roundabout exits, side roads, the fork, the exit, lanes and the bar.
- The update script and the trial start of the new driver part.
- Restarting the unit by holding the power knob for about 10 seconds.

### Not checked in the car yet

- **Option 7 with a real route through a roundabout, with lanes, motorway exits, exit numbers, slight or sharp turns and side roads.** The cluster can draw all of them (test show). The conversion from CarPlay data has only been tested on a PC, the lanes with one real capture from Apple Maps. During the test drive the app sent no lanes and no side roads.
- Apple Maps and Google Maps with option 7. Both were driven with the old display only.
- Roundabout directions 80, 112, 144 and 176 have never been seen on the cluster.
- The published source still leaves out one small roundabout rule that is in the car (licence reasons, see [BUILDING.md](BUILDING.md)). This variant, and the update from the previously published state, have only been tested on a PC.

### Noticed during the test drive

- The app recalculated the route often, 8 times in 6 minutes. Each time the cluster showed "follow the road" without text for 0.5 to 1 second. Once the display disappeared completely for half a second.
- Right after the start of a route and after every recalculation the measured speed is forgotten, so the arrow appears immediately, also above 300 m. With such an app the 300 m rule applies only sometimes.
- Below 10 m only the arrow is shown, without number and bar. The app sometimes reported 0 m several seconds before the turn.
- After the restart with the power knob the system clock of the unit was at 1 February 2015 and was still not set 10 minutes later. The mod ran normally. With a wrong clock the crash counters become stricter in normal use, and there is one gap if the clock changes between two crashes. Details: [`paket/navi-mod/JAVA.md`](paket/navi-mod/JAVA.md), "Clock jumps".

### Possible, reproduced on a PC only, not seen in the car

- If the app issues a new maneuver number for the same turn, an arrow already shown above 300 m can disappear again until 300 m are reached.
- If a new distance first arrives on the old maneuver number, the old arrow can be shown with the new distance for half a second.

## 25 December 2026: first version that runs in a car

Titles, calls and turn arrows (left, right, straight on, roundabout, U-turn, destination). Fix for the one-packet-per-wake-up behaviour of the stock driver. See [HISTORY.md](HISTORY.md).
