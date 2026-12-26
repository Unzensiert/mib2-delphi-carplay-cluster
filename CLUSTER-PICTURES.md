# What the monochrome cluster can draw, in pictures

We sent 81 numbered test pictures to the cluster and filmed the result, so you don't have to.

**Test car:** VW Touran 5T (2016), analogue cluster with a monochrome centre display, MIB2 Standard Delphi `MST2_EU_VW_P0231D`. Filmed on 26 December 2026, parked. The stills are cropped, straightened and contrast-enhanced, nothing was drawn in.

**How to read it:** `13/64` means main element 13, direction 64 in the NavSD function 23 (ManeuverDescriptor). Direction is one byte, counter-clockwise: 0 straight on, 64 left, 128 back, 192 right. See [FINDINGS.md](FINDINGS.md) for the protocol. The text line in each still is our own label. German words there: *Zahl* = number, *nur Balken* = bar only.

Green = drawn, orange = drawn but something is missing, red = arrow area stays empty.

> [!NOTE]
> This shows what **this one cluster** draws. Other clusters may differ. Display option 7 of the mod uses most of these symbols. Driven with a real route so far: left, right, U-turn, arrived, number and bar. The same page with all single symbols is in [vw-cluster-nav-symbols](https://github.com/Unzensiert/vw-cluster-nav-symbols).

**Want to play with them?** [Open the simulator](https://unzensiert.github.io/vw-cluster-nav-symbols/) ([source and single PNG files](https://github.com/Unzensiert/vw-cluster-nav-symbols)).

## The short version

- **Works:** slight and sharp turns, all roundabout directions we tried (12 of 16), side roads, exits, forks, lane changes, "prepare" symbols, double turns, U-turns, destination left and right, **and lanes**.
- **Stays empty:** turns in 22.5° steps, turn "back" (13/128), service roads (17, 18).
- **Ignored:** second and third maneuver, side roads with "follow the road" (11).

## Turns

![Turns](images/cluster/01-turns.png)

Only 45° steps. In-between values such as 16 or 240 leave the arrow area empty, so round before you send.

## Roundabout

![Roundabout](images/cluster/02-roundabout.png)

Here the 22.5° steps work, and so does 128. We did not try 80, 112, 144 and 176, nor element 22 for left-hand traffic.

## Side roads

![Side roads](images/cluster/03-side-roads.png)

Side roads are raw direction bytes. They are drawn for turns and roundabouts, but not for element 11.

## Exits, forks, lane change

![Exits, forks, lane change](images/cluster/04-exits-forks.png)

15/192 looks like a slight right turn and 16/64 like a slight left turn. For a real exit symbol use 15/224 and 16/32.

## Prepare, U-turn, destination

![Prepare, U-turn, destination](images/cluster/05-special.png)

4/0 looks the same as 3/0. 31/192 was not tried.

## Lanes

![Lanes](images/cluster/07-lanes.png)

The numbers are the recommendation of each lane, from left to right.

| Recommendation | What you see |
|---|---|
| 2 (best) | solid arrow |
| 1 (possible) | outlined arrow |
| 0 (no) | the lane, but **without** an arrow |

- Three, four and six lanes were drawn. The main arrow shrinks a little to make room.
- A lane with two directions shows only its main direction.
- Lane type 1 with description 0 and type 0 with description 15 look the same.
- The lanes come from the stock lane function 24. For the test it read our list instead of the one from the built-in navigation.

## Other symbols

![Other symbols](images/cluster/06-other.png)

- **Different layout:** elements 11, 2 and 10 do not show the road name. The cluster shows the distance to the destination and the arrival time instead.
- **Signpost text** (second text of function 20) is added after the road text, separated by a slash. There is room for only about 16 to 20 characters in total, then it is cut off. An exit number is easier to read at the start of the road text.
- **Recalculating (10)** has no symbol of its own, only a small arrow.
- **Ramp up and down** (height level) works, but CarPlay does not send this.

## Distance and bar

![Approach](images/cluster/08-approach.png)

- 100 % is a full bar. It empties from the bottom to the top. Here 100 % stands for 300 m.
- Bar and number can be shown together, but they almost touch.
- **Bar and lanes together work.** Seen on 26 December 2026 with 3 and with 6 lanes and no number: drawn cleanly, nothing overlaps.
- The number never goes below 50 m, that is the rounding of the stock software. Send the metres as text if you need finer steps.

## Which symbol for which CarPlay maneuver?

A suggestion based on these pictures. Driven so far: types 1 and 2 (left, right), 4 (U-turn) and 12 (arrived). The rest has **not been driven yet**.

For highway exits the mod uses 13/32 and 13/224 with a side road straight on instead, so you can see the motorway continue.

| CarPlay type | Meaning | Symbol |
|---|---|---|
| 1, 2, 20, 21 | left, right | 13/64, 13/192 |
| 3 | straight on | 13/0 |
| 49, 50 | slight left, right | 13/32, 13/224 |
| 47, 48 | sharp left, right | 13/96, 13/160 |
| 13, 14 | keep left, right | 19/64, 19/192 |
| 22, 23 | highway exit left, right | 16/32, 15/224 |
| 8 | off-ramp | 15/224 or 16/32, by angle |
| 52, 53 | change highway left, right | 12/64, 12/192, or the fork |
| 28 to 46 | roundabout exit | 21 with the exit angle in 22.5° steps |
| 4, 18, 26 | U-turn | 25/64, 25/192 in left-hand traffic |
| 12, 24, 25 | arrived, on the left, on the right | 3/0, 3/64, 3/192 |
| other roads (field 10) | | side roads |

## Have a different cluster?

Fork this and add your own photos, with your cluster type and firmware. Cover road names and number plates.
