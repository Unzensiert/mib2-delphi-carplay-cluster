# Navi mod, Java part (`kombimod.navi`)

**Runs permanently in the test car (as of 26.12.2026, option 7).** The native part (ring, driver) is not covered here, see `INTERFACE.md`.

Sources: `paket/titel-mod/src/kombimod/navi/`, shared bundle 57 with track titles and call. Own switch `navi`, **off by default**. Switch it on like the other modules: `install.sh navi` (one trial start), then `aktivieren.sh navi`. If the ring is missing, the module sends nothing.

## How the stock navigation feeds the cluster (proven, decompiled)

| BAP LSG 50 | Class in `de.vw.mib.bap.mqbab2.navsd.functions` | reads |
|---|---|---|
| 17 RGStatus | `RGStatus` | 732 (0 off, 1 guidance, 2 calculation), 733 (fault → 0) |
| 18 DistanceToNextManeuver | `DistanceToNextManeuver` | 732, list 741, list 751, unit 1584 |
| 20 TurnToInfo | `TurnToInfo` | only list 744 |
| 21 / 22 destination | `DistanceToDestination`, `TimeToDestination` | 732, lists 749 and 750 / 1110060 respectively, time type 1110059 |
| 23 ManeuverDescriptor | `ManeuverDescriptor` | 732, list 751 |
| 24 LaneGuidance | `LaneGuidance` | 732, 731, list 742 |
| 38 InfoStates | `InfoStates.anN()` | **6 as soon as 3010002 (CarPlay navigation) or 3110002 (Android Auto) is set** |
| 39 ActiveRgType | `ActiveRgType` | 1110044 ≠ 0 → 3 (map image), otherwise the cluster's default (255) |

- Source of the lists: `asl.internal.navigation.bap.HsmTargetBap` and `navbap.api.impl.ASLNavBAPAPIImpl`. 732 is set by the states in `navigation.guidance.main` (`StateGuidanceActiveIdle`, `StateCalculationPrepare` etc.).
- When CarPlay takes over guidance, `asl.internal.carplay.common.CarPlayModeHandling` sets 3010002 to true and calls `stopGuidance(6)` for the stock navigation. InfoStates then reports 6, „Navigation auf mobilem Gerät aktiv“ (navigation active on mobile device).

## Write path

The model is the title mod: no stock class is shadowed, **the HMI data pool is not written to**. Other users of 732/741/751 notice nothing.

1. `RGStatus` observes 732. Via `ServiceManager.serviceManager.dataPool` → `BAPStageObserver` → stage → context, the mod finds the data base `BAPNavSDDataPool` (LSG 50 checked). All functions then come from the public `getStage(n)`. TurnToInfo depends only on a list and could not be found any other way.
2. Only while a CarPlay route is shown, a pass-through `Kontext` sits in front of the stock context in eight stages (17, 18, 20–23, 38, 39). It replaces values in status messages. This way the stock software does not overwrite the arrows, and InfoStates 6 becomes 0.
3. Sending works as in the stock software, via `getPropertyListener(stage).statusProperty(...)`. There, `AbstractBAPDataPool` compares with the last value and sends only changes. RGStatus comes last.
4. Everything runs on the BAP thread (`threadSwitchingTarget`, `BAPActivator` line 134). At most one job is in progress (plus a separate roll-back job when switching off), minimum interval 500 ms (withdrawing is immediate).

**Priority of the stock navigation:** 732 is checked on every message. If it is ≠ 0 (calculation included), stock values pass through, and the worker thread then rolls everything back. When stock guidance ends, CarPlay comes back after a good 2 s.

**Withdrawing** (route finished, recalculation, heartbeat > 5 s, new generation, rejection, 120 s of silence, module off): stock contexts are put back, then `process(-1)` of every stock function. If one of them throws, its empty base value is sent.

**Shutdown:** 20 errors switch the module off for this runtime. As with track titles and call, the watchdog then creates `navi-aus-grund`. The module therefore **stays off after the restart too**, until `install.sh navi` is run again.

**Switching off while the worker thread is stuck:** for navi and call, `stop()` additionally queues a roll-back on the BAP thread itself. From `stop()` on, the context no longer replaces anything.

**Crash protection while showing:** The settling phase (60 s after the start) is usually over before the first route comes. That is why there is a second, persistent counter in the data folder:

- Directly before the first installation into the stages, the worker thread writes `navi-zeigt-busy` (with `sync`). If that fails, nothing is shown. Before that, a read-only job checks whether anything can be shown at all (`Ausgabe.BEREIT`). If the stock navigation is guiding, no marker is created.
- After a total of 60 s of display, `navi-zeigt-busy` and `navi-zeigt-fehl` disappear, and no new marker is created during this start. If the route is withdrawn normally before that, they disappear 5 s later; the next route then sets a new one.
- If the marker is still there at the next start and is younger than 10 min, `navi-zeigt-fehl` counts up. The third time in a row, the watchdog switches `navi` off (`navi-aus-grund`). A single ignition-off during a route switches nothing off.

**Clock jumps:** In all three modules, `laeuft()` only believes a standstill the third time. The settling phase counts 30 passes of 2 s instead of using the system clock. The navi module calculates with its own clock, which advances by at most 2 s per tick.

**Wrong system time (in the test car since 26.12.2026):** Since a restart with the power button, the system time starts again at 1 February 2015, 07:00 UTC at every start. The clock shown to the driver is correct.

Cause (read from the stock software): the start program `RTCTimeSync` fetches the time from the clock of a companion processor. If that delivers nothing valid, it sets 1 February 2015, 07:00 as a fixed fallback. The unit corrects the time while running as soon as a valid one arrives. On 25.12.2026 it was still correct. When it recovers is not known.

Consequences for the mod (reproduced on a PC with the classes from the car, tests `UhrSchutzTest`, `UhrHeuteTest`, `NaviUhrTest`):
- **Normal starts are not affected.** 50 starts of a good minute or longer: all three modules stay on, no counter is left behind. The settling phase counts 30 passes, not the clock. Confirmed in the car: all three modules ran with this time.
- **The 10 minute rule no longer works.** Every start marker that was left behind counts, no matter how many days lie in between. Three starts in a row that end before the settling phase switch off titles, calls and arrows until `install.sh` runs again for each module. A single normal start in between resets the counter.
- **"Short" means:** the unit ran for less than about 1.5 to 2 minutes in total. The only measured value: navi had not settled after 63 seconds of system run time.
- **Navi in addition:** if the unit goes off three times during the first 60 seconds of a display, navi switches itself off. Drives without navigation do not reset this counter, only a display that ran for 60 seconds or ended regularly.
- **The mod is never stopped in an orderly way.** The stock software does not call the stop method of its bundles. A marker that was left behind is therefore no proof of a crash, and without a clock a harmless short start and a crash cannot be told apart.
- Trial start, scripts, driver part and the arrival time in the cluster do not depend on this time.
- If the time changes from wrong to correct between two starts, a marker that was left behind does not count. This is a small gap in the protection.

**Until this is changed:** do not switch the unit off or restart it three times in a row within 2 minutes of switching it on. A remedy has been designed and tested but is not installed (only `Waechter.java`): without a usable clock, the third time only skips that one start, and only the fifth switches off for good.

**Log:** The status line also gives the stock value 3010002 (CarPlay navigation) as „an“ (on) or „aus“ (off), again at every change. It is only read and influences nothing. It is read only while a route is pending.

## What is shown (options 1 to 6; for option 7 see below)

- Arrow from 1000 m before the maneuver (about 28 s at 130 km/h), before that "follow the road". If the distance is missing after a step change, the initial distance of the step counts for up to 5 s; if that is unknown too, the arrow comes immediately. In addition: distance, next street (otherwise the instruction), distance to destination, remaining time or arrival time according to the setting of the stock system.
- Directions only 0 / 64 / 192, everything else is rounded to these. Slight, normal and sharp right therefore look the same. A roundabout exit at 45° points to the side. "Back" (128) becomes the U-turn symbol, also from the 4th roundabout exit on without an angle (for roundabouts with five or more arms this is only an approximation).
- Roundabout types 28 to 46 are shown as a roundabout with the angle direction if the angle is known and not 0. Type 6 ("enter the roundabout") appears as a normal turn arrow.
- 120 s without a status: hidden. The steps stay stored, the next status brings the display back.
- No bar: on H25 the distance counts as invalid as soon as the bar is on (`DistanceToNextManeuver.a`).
- No lane arrows (0x5204 is ignored).
- Unknown step or type: "no information", no guessed arrow.
- After a gap, an inconsistent message or messages dropped by the driver, nothing is shown until a new status comes. If the step index is missing in it, the arrow stays away until the next step change.

## Emoji filter (`kombimod.titel.Text`, applies to all three modules)

Removed are characters outside the BMP and the specified symbol ranges, plus U+2300–23FF (⌚ ⏰ ⏩), which were missing from the specification. They count as white space. Not covered are some older symbols such as ▶ (U+25B6) and ™. If nothing is left: title → "Apple CarPlay", caller → empty name with number, street → empty line, the arrow stays.

## New on 25.12.2026: options, test images, log

- `Option`: six sending variants (seven since 26.12.2026) (table in `INSTALL.md`). Read every 2 s from `/dev/shmem/kombimod-navi-option` (until the restart), otherwise `/extbin/apps/kombimod/navi-option`. If both are missing or contain nonsense: 1. On a change, everything first goes back to stock, then the new variant begins.
- Test images: file `/dev/shmem/kombimod-navi-test`, empty = all in turn, 1 to 6 = one image. At most 6 minutes. A real route and the stock navigation take priority.
- `Bericht`: `/dev/shmem/kombimod-navi.log` (at most 48 KiB per head unit start) and `.stand`, always on. Only states, numbers, metres and counters, no names. „T…“ is the time of reception in the driver in ms: this shows whether messages arrive late.
- State 6 or 1 without a usable step: "follow the road" instead of nothing or "no information" respectively.
- Why it was different before: the model was the stock navigation. It leaves the display type (39) to the cluster, and on H25 the metre value counts as invalid as soon as the bar is on.

## ASSUMPTIONS and what the test in the car showed

1. Confirmed: meaning of the TLV fields in 0x5201/0x5202 as in tetesh.
2. Confirmed for option 4: the mono cluster draws elements 3, 11, 13, 21 and 25 with 0 / 64 / 192 correctly.
3. Both work: arrows appeared with ActiveRgType 0 (options 2 and 4) and also with 255 (option 3).
4. Confirmed: the cluster accepts RGStatus 1 without any involvement of the stock navigation.
5. If the cluster itself switches route guidance off (RG_ActDeact, function 34), this has no effect on the CarPlay display.
6. How smooth the change looks: during a recalculation (state 3, 4, 5), „Navigation auf mobilem Gerät aktiv“ (navigation active on mobile device) can appear briefly. The same applies in state 6 if the distance is still missing after a step change. Both are deliberately left this way.

## New on 26.12.2026: option 7

The basis is the test show in the car: the mono cluster draws element 13 in 45-degree steps (empty at 16, 128 and 240), the roundabout (21) in 22.5-degree steps, side streets for 13 and 21, fork (19), lanes via function 24, and the bar. It ignores a second maneuver.

- `Anzeige.von(stand, 7)`: fine directions from the angle, fork for "keep left/right", exit as 13/32 or 13/224 with a side street straight on, side streets from field 10 of 0x5202, roundabout with the exit angle from field 11.
- Roundabout with angle 0: Apple also reports a real straight on with angle 0. It is only believed if field 10 names other streets and none of them is closer than 10 degrees to 0.
- Exit number (field 13) as „Ausf. 12 “ (short for „Ausfahrt“, exit) before the street name, at most 6 characters from the first digit on.
- Arrow by speed: the speed results from the decreasing distance on the driver clock. Below 60 km/h the arrow comes from 300 m, otherwise from 1000 m. An arrow that has been shown once stays (`pfeilIndex`). Without a measurement, "fast" applies.
- Below 300 m, function 18 sends the bar and declares the number invalid, above that the other way round.
- `Spuren`: hints from 0x5204 stored by number (at most 64). Only the hint from status field 16 is shown, and only if field 18 = 1. After a change to another maneuver, only again once a status with field 16 or 18 has come. More than six lanes: lanes that are not recommended are left out; if a recommended one would be left out, none at all. A recalculation keeps the hints. End of route, new connection and gap delete them.
- `SpurKontext` and `Ausgabe.spurenAn/spurenAus`: the lanes go via the stock function 24. Three errors there switch off only the lanes until the head unit starts again („Spuren abgeschaltet“ (lanes switched off) in the log).
- `Mitschrift`: status fields 2 and 14 to 20 and maneuver field 12 are in the log as numbers, no names except that of the app.
- `Schau`: the test show (`navi-option.sh schau`).

**In the car (26.12.2026):** see `INSTALL.md`, section Status. Roundabouts, lanes, exits, fine directions and side streets have not been driven with a real route yet.

**Known remaining issues**
- If the app often reports a recalculation (states 6, 5, 6, 1; 8 times in 6 minutes on the test drive), "follow the road" is shown for 0.5 to 1 second each time. If a read pass ends exactly in state 5, the display is withdrawn completely for that moment.
- After the start of a route and after a recalculation the measured speed is forgotten. The arrow then comes immediately up to 1000 m.
- If the app issues a new number for the same turn, an arrow that was already shown above 300 m can disappear again until 300 m are reached. Reproduced on a PC, not seen in the car.
- If a new distance first arrives on the old maneuver number, the old arrow can be shown with the new distance for half a second. Reproduced on a PC, not seen in the car.
- Below 10 m the mod sends neither number nor bar.
- Status field 2 (maneuver phase, 1, 2, 3 on the test drive) is not evaluated. It would be a possible trigger for the arrow, but drives on a motorway and with Apple Maps are still missing for that.
- If status field 16 comes shortly before the maneuver change in a message of its own, the lanes are missing for the new maneuver.
- Roundabout directions 80, 112, 144 and 176 have not been seen in the cluster.

## Tests (PC, HotSpot JDK 8 with `-Xverify:all`)

Call: `bash work/test-navi.sh`, log `work/test-navi-ergebnis.txt`. Scripts: `bash work/trocken-navi.sh`.

| Test | Result (verbatim) |
|---|---|
| `TextTest` | `OK (9 tests)` |
| `titel.EinbauTest` | `OK (11 tests)` |
| `WaechterTest` | `OK (15 tests)` |
| `AnrufTest` | `OK (13 tests)` |
| `navi.RouteTest`, including fuzzing of the decoder with 60,000 and the ring reader with 25,000 inputs | `OK (39 tests)` |
| `navi.NaviEinbauTest` | `OK (34 tests)` |
| Dry run bash | 82 OK, update script 37 OK, `Fehler: 0` (errors: 0) |
| Dry run mksh | 82 OK, update script 37 OK, `Fehler: 0` (errors: 0) |

As of 26.12.2026 with 39 classes. mksh is closely related to the pdksh of the head unit, but it is not the same shell. Run the tests one after another: on a busy PC the worker thread does not get its turn for seconds.

Cross-check (`work/mutation-navi.py`, log `work/mutation-navi.txt`): nine places were broken one at a time (priority twice, roll-back twice, send throttle, roll-back in `stop()`, replacing after `stop()`, crash marker not written, marker not deleted after 60 s). `NaviEinbauTest` detects it every time.

`NaviEinbauTest` uses the real classes `BAPNavSDDataPool`, `AbstractBAPDataPool`, all eight functions, `BAPStageObserver`, `ASLDatapoolImpl`, the status classes including `serialize()`, and `FixFormatImpl`. **Simulated** are the dispatcher, the thread switcher, the configuration and the content of the stock lists. The arrival time could only be checked in the fallback case (the system service is missing on the PC).

## Licences

Decoding logic based on tetesh/mst2-delphi-mod (PolyForm Noncommercial), maneuver table based on mst2-cluster-nav (CC BY-NC-SA 4.0), proximity rule based on AAtoKombi (CC BY-NC 4.0). Non-commercial use only, see `LICENSE.md`.

## Changes of 25.12.2026 (navi-mod-neu-3)

- `Ringleser` accepts rings with 48 slots (driver part up to 4149014d) and with 128 slots.
- `Route.stau()`: three consecutive intervals of 2004 to 2030 ms, or 2 to 5 times that (driver clock), mean a backlog. Then "follow the road" without metres and text, until the first different interval comes. Silence or unchanged metres (traffic light) trigger nothing.
- U-turn (type 4, 18, 19, 26) depends only on the driving side, never on the angle.
- `Bericht`: start and end of a backlog, packets fetched later and dropped packets, driving side per maneuver.
