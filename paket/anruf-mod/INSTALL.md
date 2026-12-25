# Call mod: CarPlay calls in the cluster

**Runs permanently in the test car (as of 25.12.2026).** Normal incoming and outgoing calls and outgoing WhatsApp calls are shown immediately. Teams has not been tested. Observed: in rare cases the name stayed in the instrument cluster (from here on: cluster) after hanging up.

**Important on the head unit:** Always start scripts with `/bin/sh`. The head unit does not find `sh` alone. In the examples, the mod card is in `/sdc2`. If it is in `/sdc1`, adjust the path. If the car has only one USB port, you have to swap the iPhone and the USB LAN adapter.

## Finding: why the stock software only shows "CarPlay"

In the Delphi HMI H25.14.89, the phone controller for the cluster (BAP Telephone) uses different function blocks with CarPlay (`TelephoneBindingFactoryCarPlay`). The two blocks for call state (function 22, `CallStateCarPlay`) and caller info (function 23, `CallInfoCarPlay`) are **empty** there: their `process()` does nothing. The function list still reports both as supported. This matches what we saw in the car: with Bluetooth the cluster shows calls, with CarPlay only "CarPlay". TechniSat H29 has a real CarPlay path for this (`CallLog.java` in mst2-cluster-nav), H25 does not.

The data is available anyway: the Delphi program `CarPlayServices` reports calls over `DSICarplay` attribute 8 (`CallState`: name, number, status, direction). The HMI only uses "call yes/no" from it.

## What the mod does

- It listens in on attribute 8.
- It translates into BAP values: ringing (1), active (2), dialling (3), on hold (5). At most 7 calls. Names are shortened to 99 bytes, numbers to 40 bytes, as the stock software specifies.
- It sends caller info and call state through exactly these empty CarPlay blocks. It never touches the Bluetooth blocks: if they are active, it sends nothing.
- At the end of a call it sends "no call". It does the same when the mod is switched off, but only if something was sent before.
- Names and numbers are not logged anywhere.

## Package

The call mod is **in the same package as the title mod** (`paket/titel-mod/`, classes `kombimod.anruf.*`, same bundle 57). This way `bundles.properties` is changed only once, and the two mods do not shadow anything in common (checklist item 10). It is switched on and off separately:

```sh
cd /sdc2/titel-mod
/bin/sh install.sh anruf        # only a trial start for "anruf"; if the package is already installed, classes are not touched
# restart, make a call over CarPlay, look at the cluster, watch for 15 min
/bin/sh status.sh               # anruf: probe-ok=ok ?
/bin/sh aktivieren.sh anruf     # permanent
/bin/sh aktivieren.sh anruf aus # off again
```

First test the title mod successfully, then the call mod. Kill switch, crash counter, error counter and uninstall are shared, see `paket/titel-mod/INSTALL.md` and `paket/RECOVERY.md`.

## Open questions (can only be clarified in the car)

1. Done: the cluster also shows calls with "connection type 2" (CarPlay) (test 25.12.2026).
2. The CarPlay blocks answer a query from the cluster with an error (stock behaviour, unchanged). If the cluster queries instead of taking the messages that were sent, the display stays empty. This did not occur in the test.
3. The HMI subscribes to attribute 8 itself. The additional subscription can cause the current state to be reported once more. The stock code then only sets the same state again.

## Checked on the PC

13 tests against the real Delphi bytecode: `CallStateCarPlay`, `CallInfoCarPlay`, `BAPTelephoneDataPool`, `CallState_Status`, `CallInfo_Status` and `BAPString`. Checked: incoming, active and ended, outgoing and on hold, invalid data, more than 7 calls, overlong texts, "never called → send nothing", "Bluetooth blocks → send nothing", and the mapping.
