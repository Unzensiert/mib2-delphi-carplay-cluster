# Trying it on your own unit

It runs in exactly one car so far. If you try it on another unit with the same firmware: a spare or bench unit is safer than your daily car.

## Requirements

- Exactly `MST2_EU_VW_P0231D` / `H25.14.89` STD2Nav_EU
- Working root shell, checked **before** installing anything
- The original firmware update on an SD card, and a stable power supply
- You have read the guides completely. The scripts print German messages; the guides explain the important ones

## Order

1. Root access only, nothing installed. Does telnet work on your unit? **This alone tells you whether the rest is possible.**
2. `titel` (Java only), then watch the unit for 15 minutes
3. `anruf`
4. `navi`, last, following `paket/navi-mod/INSTALL.md`

Stop at the first surprise.

## Sharing what you found

I do not collect reports, and issues are switched off. If you get it running on another unit or adapt it, publish that in your own fork, so the next person can find it.

**Remove your VIN, serial numbers, phone numbers, addresses and any activation data first.**

There is no paid work, coding, installation or compatibility check of your car here.

This project does not deal with activation, SWaP/FEC codes or component protection.
