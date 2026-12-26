# Findings: CarPlay data and the VW cluster protocol

A reference of what we checked, so you don't have to start from zero. It is useful for other MIB2 projects too, not only for this firmware.

**How sure is it?** Statements carry one of these labels, either in the heading or on the line itself:

| Label | Meaning |
|---|---|
| **car** | seen or measured in our test car (VW Touran 5T, monochrome cluster, firmware below) |
| **code** | read from the stock software of this one firmware; other builds may differ |
| **others** | reported by other projects, linked; not verified by us |
| **open** | nobody we know of has shown it |

Firmware: MIB2 Standard Delphi, `MST2_EU_VW_P0231D`, HMI `H25.14.89`. State: 26 December 2026.

Apple's iAP2 specification is not public. All field numbers below come from independent projects and our own observations. Projects copy from each other, so agreement between them is not proof.

## 1. Why the stock cluster shows only "Apple CarPlay" (code, fix confirmed in the car)

| What | Where the data stops | Way out |
|---|---|---|
| Titles | The CarPlay service offers now-playing data (`DSICarplay` attributes 3 and 4). The VW HMI never subscribes. | subscribe, then replace the text of BAP AudioSD function 21 |
| Calls | Attribute 8 carries name, number, state and direction. The two BAP Telephone functions for CarPlay calls (22 CallState, 23 CallInfo) exist but do nothing. | send through these empty functions |
| Route | The iPhone driver does not register for route guidance at all, so the phone never sends it. | extend the registration inside the driver process, see section 2 |

## 2. Getting route data from the iPhone

**Registration (car).** The phone only sends route data if the unit identifies itself with a route guidance component (parameter 30) and lists the messages. The values follow [tetesh/mst2-delphi-mod](https://github.com/tetesh/mst2-delphi-mod); the phone accepted them in our car:

- parameter 30: id 16, name `Instrument Cluster`, maximum text lengths 255, storage for 32 maneuvers and 32 lane hints
- parameter 6 (messages we send): `0x5200`, `0x5203`
- parameter 7 (messages we receive): `0x5201`, `0x5202`

Adding `0x5204` (lanes) to parameter 7 was accepted in [DiPlay](https://github.com/shihabal3amri/DiPlay/pull/1028), and real lane data arrived there (others). mst2-cluster-nav registers it too, but describes lanes with synthetic data in an emulator. In our car the phone accepted `0x5204` in parameter 7 and the start message with the empty fields 1 to 3 on the first attempt (car, 26 December 2026). No lane message arrived on the first short drive, so real lane data is still open for us.

**Messages (others; the basic fields of `0x5201` and `0x5202` confirmed in the car)**

| Message | Direction | Fields |
|---|---|---|
| `0x5200` start | unit → phone | 0 component id, 1 ask for app name, 2 ask whether the app supports guidance, 3 ask for exit info (1 to 3 are empty) |
| `0x5201` status | phone → unit | 1 state, 2 maneuver phase, 3 current road, 4 destination, 5 arrival time, 6 remaining seconds, 7 remaining metres, 10 metres to the maneuver, 13 list of current maneuvers, 14 number of maneuvers, 16 current lane hint, 17 number of lane hints, 18 show lanes now, 19 app name, 20 app supports guidance |
| `0x5202` maneuver | phone → unit | 1 index, 2 instruction, 3 type 0 to 53, 4 road after it, 5 metres between maneuvers, 8 driving side, 9 junction type, 10 angles of the other roads, 11 exit angle, 12 linked lane hint, 13 exit info |
| `0x5203` stop | unit → phone | 0 component id |
| `0x5204` lanes | phone → unit | 1 index, 2 one group per lane (0 position, 1 status, 2 angles, 3 highlighted angle), 3 text |

Sources: [luka-dev](https://github.com/luka-dev/mib2q-carplay-rgi/blob/main/docs/cluster-and-rgi/IAP2_ROUTE_GUIDANCE_TLVS.md), [WaylandAce](https://github.com/WaylandAce/mib2q-carplay-rgi), [elibosley](https://github.com/elibosley/mib2-carplay-cluster), and for lanes [DiPlay issue 6](https://github.com/macheteHot/DiPlay/issues/6).

Good to know:

- Angles are signed degrees: 0 straight on, negative left, positive right.
- Exit info (field 13) is reported to arrive only if the start message contains field 3 (others, [WaylandAce](https://github.com/WaylandAce/mib2q-carplay-rgi)).
- Field 13 of the status can list two maneuvers, the current one and the next.
- We found no field for speed limits or speed cameras.
- One third-party app recalculated often (states 6, 5, 6, 1, eight times in six minutes) and kept issuing new maneuver indexes for the same turn. A display that clears on every recalculation will flicker with such an app (car).
- The same app sent the maneuver phase (status field 2) as 1 far away, 2 from roughly 300 m and 3 from roughly 100 m, and reported 0 m several seconds before the turn (car, one city drive only).
- That app sent no lanes, no angles of other roads and only the angles 90, -90 and -180 (car).

**Maneuver types (others; the names match [Apple's list](https://developer.apple.com/documentation/carplay/cpmaneuvertype), which does not show the numbers)**

| Type | Meaning | Type | Meaning |
|---|---|---|---|
| 0 | no turn | 18 | start with a U-turn |
| 1, 2 | left, right | 19 | U-turn at a roundabout |
| 3 | straight on | 20, 21 | end of road left, right |
| 4 | U-turn | 22, 23 | highway exit left, right |
| 5 | follow road | 24, 25 | destination left, right |
| 6, 7 | enter, leave roundabout | 26 | U-turn when possible |
| 8, 9 | off-ramp, on-ramp | 27 | end of directions |
| 10, 12 | end of navigation, arrived | 28 to 46 | roundabout exit 1 to 19 |
| 11 | start | 47, 48 | sharp left, right |
| 13, 14 | keep left, right | 49, 50 | slight left, right |
| 15 to 17 | ferry on, off, change | 51 to 53 | change highway: by angle, left, right |

## 3. Traps in the Delphi iPhone driver

| Trap | Label | What happens |
|---|---|---|
| One packet per wake-up | car | If two packets arrive for one USB wake-up, one stays in the buffer. Every later message then waits for the phone's 2 s retransmission. This also slows down track titles. Fix: keep reading until nothing is left, but only after the sign-in is complete. |
| Message group `0x52` is unknown | code | Unknown messages are rejected and their receive buffer is not returned. Route data would drain the pool. The group needs an entry in the driver's message table. |
| Sending through the device path | code, effect seen in the car | A process cannot open a path it serves itself, so a request sent that way from inside the driver never leaves. In the car no route data arrived that way. It did with the driver's own send function. |
| Repeated rejection | code | After several refused identifications the driver gives up. Fall back to the stock identification after the first refusal. |

## 4. Writing to the cluster

Navigation goes through the BAP control unit NavSD (LSG 50). Everything in this section is **code** unless marked otherwise.

| Function | Content |
|---|---|
| 17 | guidance on or off |
| 18 | distance to the maneuver, unit, bar 0 to 100 |
| 20 | two texts: road (up to 75 bytes) and signpost (up to 30 bytes) |
| 21, 22 | distance and time to the destination |
| 23 | up to three maneuvers |
| 24 | lanes, at most 6 |
| 38 | info state. The stock value 6, "navigation on mobile device", hides the arrows |
| 39 | display type. Both 0 and 255 showed arrows (car) |

**What a maneuver contains (code):** main element, direction, height level and side roads.

**Direction** is one byte, counter-clockwise, 256 for a full circle:

| 0 | 32 | 64 | 96 | 128 | 160 | 192 | 224 |
|---|---|---|---|---|---|---|---|
| straight | half left | left | sharp left | back | sharp right | right | half right |

From a CarPlay angle, for roundabouts and squares (21 to 24): `round(-angle / 22.5) * 16`, modulo 256 (same rounding as in [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav)). Turns (13, 14) only know 45° steps: `round(-angle / 45) * 32`, modulo 256, and never 128.

### Which pairs the stock software knows (code)

This table comes from the arrow renderer **in the radio**. It gets the same data as the cluster, but the cluster has its own pictures and may draw fewer.

| Element | Meaning | Directions |
|---|---|---|
| 13, 14 | turn, turn on the main road | 0, 32, 64, 96, 160, 192, 224 |
| 15 / 16 | exit right / left | 0, 192, 224 / 0, 32, 64 |
| 17, 18 | service road | any |
| 19 | fork, two ways | 64, 192 |
| 20 | fork, three ways | 0, 64, 192 |
| 21, 22 | roundabout, right-hand / left-hand traffic | all 16 steps |
| 23, 24 | square, right-hand / left-hand traffic | all 16 steps |
| 25 | U-turn | 64, 192 |
| 12 | change lane | 64, 192 |
| 26, 27, 29, 30 | leave roundabout; prepare roundabout, square | any |
| 28 / 31 | prepare turn / prepare U-turn | 0, 64, 192 / 64, 192 |
| 34, 35 | Michigan turn, double turn | 64, 192 |
| 2, 6 to 10 | direction to destination, off-road, off map, no route, calculating, recalculating | all 16 steps |
| 3, 4, 5 | arrived, near the destination, arrived with the destination off the map | 64 = left, 192 = right, otherwise neutral |
| 11 | follow the road | any |

More rules from the same code:

- **Side roads** are raw direction bytes, one per road. At most 16 fit: the field has 17 bytes including the length, and the stock code does not cut it for you. Never send 128, that is your own road. The stock software only keeps them for elements 0, 6, 7, 11 to 16 and 21 to 24.
- **The bar** is used with 3 to 5, 13 to 22, 25 to 27 and 32 to 35. With the bar on, the stock software marks the number as invalid.
- Elements 32 and 33 (ramps) are internal. The cluster receives them as 15 and 16.
- **Height level:** 0 none, 1 up, 2 down. CarPlay has no data for it.
- **Lanes:** direction, side directions, type (1 = normal), line left and right (0 none, 1 solid, 2 dashed), description (0 = lane available, 15 = none), recommendation (0 no, 1 yes, 2 best). The radio only announces a change, the cluster then has to fetch the list.
- There is no switch for monochrome or colour clusters, and the cluster does not report which symbols it knows. You have to look.

## 5. What a monochrome cluster really draws

**All 81 test pictures with stills: [CLUSTER-PICTURES.md](CLUSTER-PICTURES.md)**

| Picture | Our car (**car**) | Elsewhere (**others**) |
|---|---|---|
| Turn 13 with 0, 64, 192 | **yes** | yes, on a [monochrome Skoda](https://github.com/kkrvch/mib-std2-kombibridge/pull/2) |
| Slight and sharp turns 13 with 32, 224, 96, 160 | **yes** | 32 and 224 only in an emulated digital cluster, [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) |
| Turn 13 with 128 or 22.5° steps | no, stays empty | 128 stays empty, [AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi) |
| Follow the road 11 with 0 | **yes**, without the road name | yes, on one [colour cluster](https://github.com/ouyangno54/682-CarPlayKombi) |
| Roundabout 21 | **yes**, 12 of 16 steps tried, 128 included | with the exit direction, on a monochrome Skoda, [AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi) |
| U-turn 25 with 64, 192 | **yes** | yes, [AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi) |
| Arrived 3 with 0, 64, 192 | **yes** | empty on one [colour cluster](https://github.com/ouyangno54/682-CarPlayKombi) |
| Exits, forks, lane change | **yes** | drawn on one [colour cluster](https://github.com/ouyangno54/682-CarPlayKombi) |
| Service road 17, 18 | no, stays empty | empty on one [colour cluster](https://github.com/ouyangno54/682-CarPlayKombi) |
| Side roads | **yes** for 13 and 21, no for 11 | on a [digital cluster](https://github.com/kkrvch/mib-std2-kombibridge/pull/14) |
| Prepare 28, 29, 31 and double turn 35 | **yes** | partly, on a [digital cluster](https://github.com/kkrvch/mib-std2-kombibridge/pull/14) |
| Second and third maneuver | no | ignored by a [digital cluster](https://github.com/kkrvch/mib-std2-kombibridge) |
| Signpost text | after the road text, cut off early | open |
| Lanes | **yes** | on [digital clusters](https://github.com/chrzanowy/mhi2-aid-carplay) |
| Distance, bar, road name | **yes** | yes, [AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi) |

## 5b. Time and shutdown traps in the stock software

- **The system time can fall back to 1 February 2015, 07:00 UTC (car, cause from code).** The first start program fetches the time from the clock of a companion processor. If that is not valid within a quarter of a second, it sets this fixed value. Every start then begins at the same time. In our car this began after a restart with the power knob. The clock shown to the driver stays correct, it comes from the vehicle.
- **The system time can jump while running (code).** The unit sets it as soon as a valid time arrives. Do not measure the distance between two starts, or long intervals, with the system time.
- **Bundles are never stopped in an orderly way (code).** The method that should stop the bundles is empty in this build, and nothing registers a shutdown hook. The Java side simply ends. A missing stop is the normal case and no sign of a crash.
- **Short runs are normal (code).** The unit also starts when it is only woken up briefly, and "off" in standby does not end the Java process.
- **Late bundles start only once the first view is shown (code).** A bundle in the late list is started after the user interface reports that it is ready.

## 6. Dead ends

- **Configuration only.** The message ids can be added in the driver's config file, but the route guidance component cannot (code). Without it the phone is said to refuse the registration (others: [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav), [mst2d-carplay-aid](https://github.com/Matze89x/mst2d-carplay-aid)). We did not try it.
- **Java only.** Without a change in the driver no route data reaches the unit (code).
- **Changing `runHMI.sh`.** Not needed here. On Delphi 08xx a file whose size or CRC32 no longer matches is reported to trigger an "Emergency Update" (others: [tetesh, issue 7](https://github.com/tetesh/mst2-delphi-mod/issues/7)).
- **Blaming the display type.** Our missing arrows had nothing to do with function 39. The data was simply late (car).

The story behind these: [HISTORY.md](HISTORY.md). More details: [`JAVA.md`](paket/navi-mod/JAVA.md), [`NAVI.md`](paket/navi-mod/NAVI.md).

## Corrections welcome

Something wrong, or do you know what your cluster draws? A pull request is welcome. I do not promise to answer quickly. Cover road names and number plates in photos.
