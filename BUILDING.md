# Building

Nothing from the firmware is included. You need your own `MST2_EU_VW_P0231D` update.

Expected layout (all ignored by git):

| Path | Content |
|---|---|
| `firmware-dump/p0231d/extbin/` | files from `EXTBIN_APPS.bin` (a gzip tar): `lib_ipod-drvr-iap2.so`, `cfg_iap2.cfg`, `hmi_HMI_runHMI.sh`, `hmi_HMI_config_bundles.properties` |
| `work/ex2/` | `usr_bin_mm-ipod`, `bin_MediaHandler` (same archive) |
| `work/ex3/` | `lib_ipod-transport-usbdevice.so` (same archive, `apps.tmp/lib/`) |
| `work/MIBHMI.jar`, `work/delphi.jar` | from `vwjxe.ifs`: unpack with `work/ifsx.py` and `work/split.py`, convert with [jxe2jar](https://github.com/luka-dev/jxe2jar) |
| `tools/jdk8/` | JDK 8 (path is set in `paket/titel-mod/bauen.py`) |
| `tools/armgcc/` | [Arm GNU Toolchain](https://developer.arm.com/downloads/-/arm-gnu-toolchain-downloads) 15.2.rel1, `arm-none-eabi` |

Then:

```sh
python -I paket/titel-mod/bauen.py
python -I paket/navi-mod/bauen_nativ.py
```

Both scripts write the checksums of the result into `gemeinsam.sh` and `gemeinsam-nativ.sh`. With the toolchain above you should get `libkombinav.so` with CRC-32 `aae77805`, 10364 bytes, exactly the library that runs in the test car. The 39 Java classes should match `paket/titel-mod/pruefsummen.txt`. The navigation display classes differ slightly from the car: a small roundabout rule was left out here for licence reasons, so a few roundabouts show a plain turn arrow instead of the roundabout symbol. This variant has only been tested on a PC.

For the SD card, copy `paket/titel-mod` and `paket/navi-mod` including the generated `dateien/` folders. `src/`, `native/` and `test/` are not needed on the unit.

Tests: `work/test-navi.sh`, `work/trocken-navi.sh`, `paket/navi-mod/test/alle.sh`, `paket/navi-mod/test/trockenlauf_nativ.sh`. Tests that compare with older builds of our own files (`test/alt*`) are skipped. To run the update test, build the previous commit and copy its `dateien/kombimod/navi/*.class` to `paket/titel-mod/test/alt-navi/`.

The previous driver library (`a80c4b9a`, 10144 bytes) comes out of the previous commit in the same way. Keep it in a folder `navi-mod-alt` next to `navi-mod` on the SD card as the way back, see `paket/INSTALL.md`.

The scripts were developed on Windows with Git Bash. Other systems need small path changes.
