# How this came together

What we built, why we built it this way, and what went wrong on the way. The code was written with Claude, reviewed with Codex, and tested by the car owner. All car tests took place in December 2026 in one VW Touran 5T.

## Why

With CarPlay active, this cluster only ever showed "Apple CarPlay". The head unit already receives titles, calls and could receive route data, but the HMI of this firmware does not pass them on. Other projects had solved parts of this for different units, so the idea was to do the same for the older Delphi 02xx.

## Design decisions

| Decision | Reason |
|---|---|
| `runHMI.sh` stays untouched | On Delphi 08xx, a file whose size or CRC32 no longer matches is reported to trigger an "Emergency Update" after a few minutes. We use a class path entry that exists in the stock file but points to nothing. |
| No stock class is replaced | We wrap the context of single cluster functions and put the original back afterwards. If the mod fails, the stock text returns. |
| Two parts for navigation | A small C library in the iPhone driver process only copies messages into a RAM file. All interpretation happens in Java, where errors can be caught. |
| One trial start for everything | A bad version should not be able to load a second time on its own. It becomes permanent only after a successful trial. |
| Exact checksums before every step | Offsets are only valid for one build. Anything else is refused. |
| Tests with the original code | The driver runs in a small ARM simulator and the Java part runs against the real HMI classes, because every test in the car is slow and risky. |
| Source only | You need your own firmware files to build and test, and the licences of the projects we build on differ. |

## Iterations

**1. PC only (22 December).** First public version. Everything passed on the PC, nothing had been near a car.

**2. First contact with the unit.** Telnet worked right after plugging in a USB LAN adapter. The first installation stopped safely, because the shell on the unit differs from what we assumed: `/tmp` cannot hold directories and `sh` is not in the search path. The scripts were changed, and the test environment now imitates both.

**3. Titles and calls work.** Both ran at the first real start. One oddity remained: new titles sometimes took 20 to 30 seconds. We could not explain it yet.

**4. The phone accepts us, but sends nothing.** The extended registration was accepted, yet no route data arrived. Our library asked for it through the driver's own device path. A process on this system cannot open a path that it serves itself, so the request never left. Opening it read-only, our first idea, would not have helped either. The library now calls the driver's send function directly.

**5. Data arrives, but no arrows.** Our first suspect was the display type we sent to the cluster. A photo of the factory navigation showing an arrow disproved the simple version of that theory. Instead of guessing further, we built six variants, test pictures that need neither phone nor route, and a log. Within minutes the car showed that the cluster draws our arrows correctly. Variant 4 looked best and became the default.

**6. The arrow that stood still.** On a real route an arrow appeared, very late, and then froze while the car kept moving. The log gave it away: messages arrived one at a time, about 2.009 seconds apart, never faster.

The reason is in the stock driver. It handles one packet per wake-up and leaves the rest in the buffer. Since the unit allows only one unacknowledged packet, every message then waits for the phone to repeat itself after 2 seconds. One collision is enough to cause this, and it does not recover on its own. In the simulator the original driver code produced the same rhythm at 2.006 seconds.

**7. The fix.** The library now keeps reading until nothing is left. An independent review of the first draft found two serious flaws before it got near the car: it could have deadlocked on a lock that the stock code leaves held after an empty read, and it could have interfered while the connection was being set up. Both cases are now excluded and tested.

**8. Everything runs.** In the next test, messages arrived about 7 ms apart and 23 maneuvers took less than 0.2 seconds instead of close to a minute. The log counted exactly one rescued packet, during the sign-in. That single packet would have slowed down the whole session. Titles have been quick since then, which also solved the mystery from step 3.

## What we learned

- Measure in the car early. Time stamps in the log solved in one drive what theories had not.
- Build a way to test each half on its own. The test pictures separated "the cluster cannot draw it" from "the data is late".
- A simulation only counts once the old version fails in it the same way as in the car.
- Let someone else attack the design before it runs in a real car.

## Still to do

- Several days and weeks of normal use, and reports from other cars.
- `uninstall.sh` on a real unit.
- Slight and sharp arrows, exits, side roads and lanes: the cluster can draw them ([pictures](CLUSTER-PICTURES.md)), but the mod still only sends left, straight and right.
- An independent rewrite of the roundabout rule that is missing here (see [BUILDING.md](BUILDING.md)).

Want to take one of these on? Fork the project. [TESTING.md](TESTING.md) has a safe order of steps.
