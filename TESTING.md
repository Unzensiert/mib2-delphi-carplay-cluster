# Testers wanted

It runs in exactly one car so far. Reports from other units with the same firmware are very welcome. A spare or bench unit is safer than your daily car.

## Requirements

- Exactly `MST2_EU_VW_P0231D` / `H25.14.89` STD2Nav_EU
- Working root shell, checked **before** installing anything
- The original firmware update on an SD card, and a stable power supply
- You have read the guides completely. The scripts print German messages; the guides explain the important ones

## Order

1. Root access only, nothing installed. Does telnet work on your unit? **This alone is already a useful report.**
2. `titel` (Java only), then watch the unit for 15 minutes
3. `anruf`
4. `navi`, last, following `paket/navi-mod/INSTALL.md`

Stop at the first surprise and report it.

## What to report

Open an issue with: unit part number, software train, HMI version, cluster type, iPhone model and iOS version, which step you reached, the output of `status.sh`, photos of the cluster.

**Remove your VIN, serial numbers, phone numbers, addresses and any activation data first.**

Please do not ask for paid work, coding, installation or a compatibility check of your car. There is none of that here.

Please do not open issues about activation, SWaP/FEC codes or component protection. This project does not deal with them.
