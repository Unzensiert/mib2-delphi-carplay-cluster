# Interface driver part (C, in mm-ipod) → Java (kombimod.navi)

File `/dev/shmem/kombinav.ring` (RAM). The driver part writes, Java only reads. All numbers are **big endian**, unsigned.

## Header (offset 0, 64 bytes)

| Offset | Type | Content |
|---|---|---|
| 0 | 4 bytes | `KNV1` |
| 4 | u32 | generation: +1 on every new identification (iPhone plugged in again) |
| 8 | u32 | lastSeq: highest sequence number written, 0 = nothing yet |
| 12 | u32 | herzschlag (heartbeat): +1 per second as long as the driver process is alive |
| 16 | u32 | zustand (state): 0 loaded, 1 group 30 registered, 2 accepted by the iPhone, 3 start (0x5200) sent, 4 route data arriving, 5 rejected by the iPhone or SD kill switch (extension off), 6 error |
| 20 | u32 | slots = 128 (versions up to 4149014d: 48; Java accepts both) |
| 24 | u32 | slotgroesse (slot size) = 2048 |
| 28 | u32 | dropped messages |
| 32 | u32 | pid |
| 36 | u32 | nachgeholt (fetched later): packets that were only processed because of the extra reading |
| 40 | u32 | highest number of extra calls for one wake-up |
| 44 | u32 | how often the limit of 32 calls was reached |

File size 4096 + slots × 2048 bytes.

## Slot for sequence number s (s ≥ 1): offset 4096 + ((s-1) % slots) × 2048

| Offset | Type | Content |
|---|---|---|
| 0 | u32 | seq |
| 4 | u32 | generation |
| 8 | u32 | time in ms (monotonic, lower 32 bits) |
| 12 | u16 | msgid: 0x5201, 0x5202, 0x5204 (lanes, registered from driver part aae77805 on) |
| 14 | u16 | len: length of the payload (0..2016) |
| 16 | len bytes | Payload: iAP2 parameters from the first TLV on, without the 6 bytes of message header. TLV = u16 length (incl. 4), u16 ID, data |
| 2040 | u32 | CRC-32 (zlib) over offset 0 .. 16+len |
| 2044 | u32 | seq (copy) |

## Reading rules for Java

- Read the header every ~250 ms, then every new sequence number in order. Only use a slot if both seq match and the CRC is correct.
- If lastSeq is more than slots - 1 ahead: gap. Read the oldest slots that still exist, keep the maneuver cache, but only display fresh data.
- generation changed, herzschlag unchanged for > 5 s, file missing or header invalid: discard the route state and withdraw the cluster display.
- The driver part does NOT check the content of the payload. Java must check every length itself.

In addition, the driver part writes the state as a text line to `/dev/shmem/kombinav.zustand` on every change (only for `status.sh`). Also `/dev/shmem/kombinav.start`: one line "Schritt Fehlernummer Versuche" (step, error number, attempts) about the start request (step 1 not ready, 2 in progress, 3 error, 4 sent and acknowledged, 5 USB or lock error). And `/dev/shmem/kombinav.pakete`: the three numbers from offset 36 to 44 (only on change, at most every 5 s).
