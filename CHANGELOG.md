# Changelog

Newest first. "In the car" always means the one test car (Touran 5T, monochrome cluster).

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
