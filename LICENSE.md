# Licensing

This is a mixed-licence repository. **All of it is for non-commercial use only.** Do not sell it, builds of it, or its installation.

Each file keeps its own licence. The files are published side by side as source code; there are no prebuilt binaries.

| Files | Licence | Based on |
|---|---|---|
| `paket/navi-mod/native/kombinav.c`, `paket/titel-mod/src/kombimod/navi/Route.java` | [PolyForm Noncommercial 1.0.0](LICENSES/PolyForm-Noncommercial-1.0.0.md) | adapted from [tetesh/mst2-delphi-mod](https://github.com/tetesh/mst2-delphi-mod), `src/carplay` ([licence](https://github.com/tetesh/mst2-delphi-mod/blob/main/LICENSE.md), [policy](https://github.com/tetesh/mst2-delphi-mod/blob/main/COMMERCIAL-POLICY.md)) |
| `paket/titel-mod/src/kombimod/navi/Anzeige.java` | [CC BY-NC-SA 4.0](LICENSES/CC-BY-NC-SA-4.0.txt) | maneuver table, fine directions and side roads adapted from [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) by Anton Perk (`Maneuvers.java`); "near the maneuver" idea and distance bar formula from AAtoKombi |
| `paket/titel-mod/src/kombimod/navi/Spuren.java` | [CC BY-NC-SA 4.0](LICENSES/CC-BY-NC-SA-4.0.txt) | own lane handling; two short checks and the field meanings follow [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) by Anton Perk (`Lanes.java`, `docs/LANES.md`) |
| `paket/titel-mod/src/kombimod/titel/Kontext.java`, `titel/Kern.java` (hooking and unhooking), `navi/Kontext.java`, `navi/SpurKontext.java` | [CC BY-NC-SA 4.0](LICENSES/CC-BY-NC-SA-4.0.txt) | context wrapper adapted from [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) by Anton Perk (`NowPlaying.java`) |
| `paket/titel-mod/src/kombimod/navi/Ausgabe.java` | [CC BY-NC-SA 4.0](LICENSES/CC-BY-NC-SA-4.0.txt) | own work; distance bar formula and send order of some options from [AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi) by MrGame11 ([CC BY-NC 4.0](LICENSES/CC-BY-NC-4.0.md)) |
| everything else | [CC BY-NC-SA 4.0](LICENSES/CC-BY-NC-SA-4.0.txt) | own work |

Required Notice: Copyright (c) 2026 tetesh (https://github.com/tetesh), for tetesh's original contributions.

mst2-cluster-nav: Copyright (c) 2026 Anton Perk, CC BY-NC-SA 4.0.

mib-std2-AAtoKombi: MrGame11, CC BY-NC 4.0, itself building on work by adi961, grajen3 and andrewleech.

**Changes:** The decoding logic was rewritten in Java and extended (stale data detection, handling of gaps). The driver hooks were re-derived for a different driver build, capture messages through a different path and additionally drain waiting packets. The maneuver table was fitted to what a monochrome cluster draws (tested picture by picture in a car), and U-turns follow the driving side. Added on top: lane guidance through the stock lane function, angles of the other roads, exit text, arrow timing by speed, handling of recalculations, registration of lane messages and an extended start request. The context wrapper was adapted to the Delphi HMI and extended to eight navigation functions.

If you are one of these authors and something is attributed wrongly or should not be here, please open a pull request, a short note in it is enough. It will be fixed or removed.

The software is provided "as is", without warranty of any kind. You use it at your own risk.
