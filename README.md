# CarPlay titles, calls and turn arrows in the VW instrument cluster – MIB2 Standard **Delphi 02xx**

[Deutsch](README.de.md)

> [!CAUTION]
> **Tested in exactly one car.** It changes files on your head unit and could leave you with a dead radio. You use it entirely at your own risk.
> Do not install it without working root access (telnet), the original firmware update at hand and a recovery plan you have **tried beforehand**.
> Never operate the head unit or this mod while driving.

## What it does

| Module | Shows in the cluster | How | Risk |
|---|---|---|---|
| `titel` | Track title, artist and album instead of the fixed text "Apple CarPlay" | Java only | medium |
| `anruf` | Call state and caller during CarPlay | Java only | medium |
| `navi` | Turn arrow, distance or bar, street name and, if the app sends them, lanes and side roads of the CarPlay route | Java + a preload library in the iPhone driver process | **high** |

**As far as I could find (December 2026), this is**

- the first public project that brings CarPlay titles, calls or turn arrows to the cluster on a Delphi **02xx** unit. Existing projects cover TechniSat/Preh units or Delphi **08xx** (STD2 Plus).
- the first public project that draws CarPlay turn arrows on the **monochrome** centre display of an **MQB** analogue cluster. On the older PQ platform (Passat B7, TechniSat unit, a different monochrome cluster) [mst2-carplay-navigation-mfd](https://github.com/TsvetomirGT/mst2-carplay-navigation-mfd) did it a few days earlier. Others show them on the digital cockpit or on a small colour display, and Android Auto arrows on the monochrome display.

If you know an earlier one, a pull request with the link is welcome.

**Different head unit?** This package only fits Delphi 02xx. For TechniSat units (software ending in `T`) look at [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) (MQB with the digital Active Info Display) or [mst2-carplay-navigation-mfd](https://github.com/TsvetomirGT/mst2-carplay-navigation-mfd) (PQ with the monochrome display). Whether the first also draws on the monochrome display of an MQB analogue cluster is not documented there. They are not my projects and I have not tested them.

[![Sample drive in the simulator](https://raw.githubusercontent.com/Unzensiert/vw-cluster-nav-symbols/main/demo.gif)](https://unzensiert.github.io/vw-cluster-nav-symbols/)

**[Try the cluster simulator](https://unzensiert.github.io/vw-cluster-nav-symbols/)** ([source](https://github.com/Unzensiert/vw-cluster-nav-symbols)): every symbol this cluster can draw, taken from a real one. Display option 7 of the mod uses most of them.

⭐ **If this saved you some work, a star helps others find it.** The projects it builds on deserve one too, see [Shout-outs](#shout-outs).

## Supported: exactly one firmware

| | |
|---|---|
| Unit | Discover Media, MIB2 Standard, **Delphi** (e.g. 3Q0 035 846) |
| Train | `MST2_EU_VW_P0231D`, MU 0633 |
| HMI | `H25.14.89` STD2Nav_EU |
| Cluster | VW Touran 5T with a monochrome centre display |

The scripts compare checksums and refuse to install on anything else. **Do not remove those checks.** Offsets and class names are specific to this build.

**Not maintained:** I share this as it is. There is no support, issues are switched off, and I do not promise fixes or updates. Fork it and improve it, the licence allows that for non-commercial use.

**Please note:** This is a hobby project. I don't sell anything, I don't code or install this for anyone, and I can't check whether your car is compatible. Compare your version with the table above: if it is not exactly the same, this will not work for you.

## Status (26 December 2026)

What changed: [CHANGELOG.md](CHANGELOG.md).

**Confirmed in the car**

- All three modules start on their own after a restart.
- Titles, pause and source changes; incoming and outgoing calls.
- Arrows with Apple Maps and Google Maps, using the old display (option 4). Left, right, straight on, roundabout, U-turn and destination are drawn correctly.
- The new display (option 7) on one city drive of about 7 minutes with a third-party navigation app: left, right, U-turn and destination were correct, with the distance as a number above 300 m and as a bar below.
- The new driver part: the phone accepts the extended registration on the first attempt. CarPlay worked normally.
- While parked, the cluster draws all the new symbols (slight and sharp arrows, roundabout exits, side roads, fork, exit, lanes): see [CLUSTER-PICTURES.md](CLUSTER-PICTURES.md).
- Bar and lanes together, as test pictures while parked: drawn cleanly with 3 and with 6 lanes.
- Telnet works as root without a password on this 02xx unit once a USB LAN adapter is plugged in.

**Not checked in the car yet**

- **Option 7 with a real route through a roundabout, with lanes, motorway exits, exit numbers, slight or sharp turns and side roads.** The conversion from CarPlay data has only been tested on a PC. The test drive had none of these.
- Apple Maps and Google Maps with option 7, a call through Teams.
- Long-term behaviour. It has only been running for a short time, in one car.
- `uninstall.sh` has never been run on a real unit, only against copies of the original files.
- The published source leaves out one small roundabout rule that is in the test car (licence reasons, see [BUILDING.md](BUILDING.md)). This variant has only been tested on a PC.

**Known quirks**

- **Wrong system time:** in the test car the system time of the unit starts at 1 February 2015 at every start since a restart with the power knob. Normal use is not affected. But three starts in a row that each last under about 2 minutes switch off all three modules until they are enabled again by telnet. See [`paket/navi-mod/JAVA.md`](paket/navi-mod/JAVA.md).
- With an app that recalculates the route often, the cluster shows "follow the road" for up to a second each time. Right after a recalculation the arrow appears early, also above 300 m.
- Below 10 m only the arrow is shown, without number and bar.
- The iPhone sometimes reports a new distance only every few seconds (once after 15 s), so the number can jump.
- Rarely, the caller's name stayed in the cluster after a call. Teams calls are untested.

**Never rely on the arrows while driving.** They may be wrong, late or missing.

## A driver bug that may affect you too

The stock `ipod-drvr-iap2.so` of this firmware handles **one iAP2 packet per USB wake-up**. If two packets arrive for the same wake-up, one is left in the buffer. The unit allows the phone only one unacknowledged packet, so from then on every message waits for the phone's 2000 ms retransmission. I measured exactly that in the car: single messages 2.008 to 2.018 s apart, route data almost a minute late, and track titles 20 to 30 s late.

The library keeps reading after each wake-up until nothing is left. Messages now arrive about 7 ms apart, and titles show up quickly. mst2-cluster-nav describes the same behaviour on TechniSat units and solves it the same way. Details: [`paket/navi-mod/INSTALL.md`](paket/navi-mod/INSTALL.md).

## Safety features

One-shot trial start for every module, crash counters, an SD card kill switch (`kombimod-aus`), fallback to stock identification if the phone rejects the extension, stale route data is not shown as an arrow, and a rollback of the one stock file that is changed (`bundles.properties`).

## Tests on a PC

- 28 tests run the native part in a small ARM interpreter **together with the original driver code**, including rejection by the phone, overflow, random messages and the 2-second bug.
- 145 tests run the Java part against the original HMI classes, including fuzzing.
- The install, update and uninstall scripts run against copies of the original files in bash and mksh.

You need your own firmware files to run them. A few comparison tests are skipped here because they need older builds of the library.

## Contents

| Path | |
|---|---|
| [`CHANGELOG.md`](CHANGELOG.md) | what changed, and what has been checked in the car |
| [`CLUSTER-PICTURES.md`](CLUSTER-PICTURES.md) | **photos of 81 test pictures**: which arrows, lanes and bars this cluster draws |
| [`FINDINGS.md`](FINDINGS.md) | **what I found out**: CarPlay data fields, cluster protocol, arrow codes, driver traps |
| `paket/INSTALL.md` | complete installation from the stock state |
| `paket/titel-mod` | Java bundle (all three modules), installer, tests |
| `paket/navi-mod` | native part, installer, simulator tests, notes on the driver |
| `paket/anruf-mod` | notes for the call module |
| `paket/RECOVERY.md` | recovery steps, **read this first** |
| `paket/CRASH-CHECKLIST.md` | known crash causes and how each is handled |
| `work/` | helper scripts for unpacking and inspecting your own firmware |

The guides are in English. Code comments and the messages printed by the scripts are still in German; the guides explain the important ones.

## Building

There are **no prebuilt binaries** here, and no VW, Delphi or Apple files. You need your own copy of the firmware. See [BUILDING.md](BUILDING.md). Trying it on your own unit: [TESTING.md](TESTING.md).

## Shout-outs

This would not exist without the people who did the hard work first. **Please star their projects:**

- **[tetesh/mst2-delphi-mod](https://github.com/tetesh/mst2-delphi-mod)** – CarPlay and Android Auto on Delphi 08xx, tested in real cars. The route guidance registration, driver hook approach and decoding logic follow this project.
- **[perkthefox/mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav)** by Anton Perk – CarPlay turn-by-turn on TechniSat. The maneuver table here is adapted from it. It also documents the one-packet-per-wake-up behaviour.
- **[MrGame11/mib-std2-AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi)** – Android Auto to the cluster on STD2. It showed how to feed the cluster, including which directions a monochrome cluster draws. It builds on work by [adi961](https://github.com/adi961/mib2-android-auto-vc), [grajen3](https://github.com/grajen3/mib2-lsd-patching) and [andrewleech](https://github.com/andrewleech).
- **[xPaiiN/mst2-carplay-vc](https://github.com/xPaiiN/mst2-carplay-vc)** – CarPlay titles on TechniSat.
- **[Matze89x/mst2d-carplay-aid](https://github.com/Matze89x/mst2d-carplay-aid)** and **[SaulGoodman1337/DelphiMIB2_AppConnectPlus](https://github.com/SaulGoodman1337/DelphiMIB2_AppConnectPlus)** – Delphi findings that helped me avoid known traps.
- **[Robpol86](https://robpol86.com/mib2_comp_media.html)** – telnet documentation. **[luka-dev/jxe2jar](https://github.com/luka-dev/jxe2jar)** – made the Java side readable.

These authors are not involved in this project and have not reviewed or endorsed it. Please do not ask them for support with it.

## How it was made

Built with Claude and Codex, directed and tested by a car owner. Read the code before you trust it. The whole story, including design decisions and wrong turns: [HISTORY.md](HISTORY.md).

**Want to test or improve it?** Fork it and make it yours. [TESTING.md](TESTING.md) has a safe order of steps.

## License

**Non-commercial use only.** Files carry different licences, see [LICENSE.md](LICENSE.md). No warranty, no liability. Not affiliated with Volkswagen, Delphi/Aptiv or Apple. All trademarks belong to their owners. This project does not deal with activation codes or component protection.
