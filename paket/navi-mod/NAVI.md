> **Historical document.** This is the first analysis from the night of 21/22 December 2026, before anything was built. The navi mod exists and has been running in the test car since 25 December 2026, see `INSTALL.md`. The sections on what is finished, what is missing and what we recommend are superseded. Some working files named below are not published. In particular:
> 1. **Toolchain:** `arm-none-eabi-gcc` (freely available) is enough, a QNX licence is not needed.
> 2. **Buffer loss:** With an entry in row 0x52 of the message table, the driver returns the buffer itself (checked in the simulator with the real driver code).
> 3. **Installation path:** a start script in the search path before `mm-ipod`, without changing `iap2.cfg`, `procman_core.cfg` or the driver. `mm-ipod` is started by the MediaHandler process (see `CRASH-CHECKLIST.md`, no. 2).
>
> The findings about the driver itself still apply.

# Navi mod (CarPlay turn arrows in the instrument cluster): analysis and assessment

**Result: HIGH RISK, only with a test bench or emergency access. No installable navi mod was built that night.** For the reasons, see below. That is why there is no `install.sh` in this folder. This is intentional.

As of 21/22.12.2026, firmware `MST2_EU_VW_P0231D`, iPhone driver `lib/ipod-drvr-iap2.so` (731,311 bytes, with a complete symbol table). Examined with Python and Capstone. Ghidra 12.2 could not be started: it requires JDK 25, only JDK 21 was approved. The disassemblies are in `work/dis-*.txt`, the tool is in `work/xref.py` and `work/dis.py`.

## What would be needed

For an iPhone to send CarPlay turn data, the head unit must do three things (models: mst2-cluster-nav on TechniSat, tetesh/mst2-delphi-mod on Delphi 08xx):

1. Report a **route guidance component (group 30)** in the iAP2 identification, and register the messages 0x5200/0x5203 (send) and 0x5201/0x5202/0x5204 (receive).
2. After the connection, send **0x5200 StartRouteGuidanceUpdates**.
3. **Receive the incoming 0x5201/0x5202 without damaging the driver**, evaluate them and write them to the cluster.

## Findings in the Delphi driver (proven in the binary code)

| Finding | Address / evidence | Meaning |
|---|---|---|
| Message table `iap2_ctrl_msg_table`, 256 rows × 12 bytes: {name, subtable, count} | 0xab070 (`.data`) | same as TechniSat |
| Row **0x52 is empty** (0/0/0). Only 0x1d, 0x41, 0x4c, 0x4e, 0x50, 0x68, 0xa1, 0xaa, 0xae, 0xda, 0xea, 0xff are in use | `work/tab.py` | The driver does not know route guidance |
| `link_handle_reply`: if the count is 0, "Invalid packet" is logged, return value 0x16 | 0x10854, branch at 0x108f4 → 0x1091c | |
| `transport_recv_pkt` returns the receive buffer (`packet_recvlist_push`, 0x1dad8) only if processing returns ≤ 0 | 0x20050–0x20064 | **Every received 0x52xx message loses one receive buffer.** When the list is empty, iAP2 stands still ("Device timed out" in mst2-cluster-nav). |
| `ident_info_recvmsgs` / `ident_info_sendmsgs` read `[ident] recvmsgs/sendmsgs` from `iap2.cfg` (strtok, strtoul) and accept any IDs | 0xbf4c, 0xc5dc; config query at 0xc4dc | Registration is possible via configuration |
| The driver does not know a route guidance component (group 30), no matching string | string search | Possible **only by a code change** in the building of the identification |
| "Exhausted Identify attempts - terminate." | `link_handle_iap2pkt`, 0x12414 | After repeated rejection the driver terminates itself (crash cause 6) |
| Diagnostic log with payload data (`print_packet`, "--?-- [msgid=…]", " CTRL[") only at verbosity > 3 | 0x1eaf8; condition `[link+0x48] > 3` at 0x1ffe0 | The read path of mst2-cluster-nav (reading the log) would need a higher log level |
| Java side: `ASLNavBAPAPI` differs from TechniSat H29, e.g. `updateBapDistanceToDestination(int,int)` instead of three parameters. Data pool lists 751 and 838 in `HsmTargetBap` | decompiled | The `Datapool.java` of mst2-cluster-nav could not be compiled as it is (crash cause 4) |

## Assessment of the paths

### Path 1: configuration only (copy of `iap2.cfg` with `[ident]`) and a separate process

Check as requested: **cannot be done safely.**

- Without group 30, the iPhone rejects an identification with route messages. This is how Apple describes it. The projects mst2-cluster-nav and Matze89x treat it the same way. After several rejections the driver terminates itself, and CarPlay fails. With Matze89x (Delphi 08xx, exactly this config path), the blue "Emergency Update" screen came about 90 seconds after connecting. The cause is not proven there.
- If the iPhone did send anyway, the driver would lose one buffer per message (see above). Route guidance sends continuously, so the failure would come within minutes.
- `iap2.cfg` is listed in `hashes.txt`. Whether H25 checks it at runtime is unknown.

### Path 2: code change in the driver process (`mm-ipod` loads `ipod-drvr-iap2.so`)

This would need (a) a row 0x52 in the table with its own subtable, or an interception in `link_handle_reply`, so that buffers are returned; (b) an addition to the identification (group 30, switched off after the first rejection); (c) a way out (file in `/dev/shmem`).

- **No build possible:** This needs an ARM cross compiler for QNX 6.5 (`arm-unknown-nto-qnx6.5.0eabi-gcc`). It is not freely available (QNX SDP with licence) and was not approved. A host build with ASan/UBSan checks only the logic, not the installation.
- **Unknown consequences of a crash:** In which start group `mm-ipod` runs, and whether a crash restarts the whole head unit, is written in `procman_core.cfg` or in the system images EMB/STDB. In this package they are compressed and could not be evaluated. `procman_core.cfg` is on the proven AP protection list: change → "EMB".
- tetesh (Delphi 08xx) does exactly this by preload into `mm-ipod`, confirmed in the car. Addresses, driver version and HMI differ from H25.

### Path 3: Java alone

Not possible: without a driver change, no route data arrives in the head unit.

## What is finished and what is missing

| Building block | Status |
|---|---|
| Maneuver table CarPlay → cluster (path B, 54 types, only directions 0/64/192 on the mono cluster) | available in `offline-test/carplay_to_aakombi.py`, 33 tests green (previous night) |
| Location of all required places in the Delphi driver | proven (table above) |
| Java write path into the cluster for H25 | not built. The stock path is mapped (`HsmTargetBap`, lists 751/838, `ASLNavBAPAPI` with H25 signatures). |
| Native driver part | not built: no toolchain |
| Protection mechanisms (checksums, trial start, kill switch, boot loop breaker) | pattern available in the title mod (watchdog, install.sh), reusable |

## Recommendation

1. First check the title mod in the car. It shows whether the installation path (class directory, bundle 57) works on H25 at all.
2. Approach navi only with a **second head unit as a test bench**, or after an update to P0883D. For that version there is a project confirmed in the car, tetesh/mst2-delphi-mod. According to mib-helper, P0883D is the last possible update for your head unit. The update itself carries its own risk (bricks reported with PLUS-02xx, search result only).
3. On the everyday car, make **no** config change in `iap2.cfg` (path 1).
