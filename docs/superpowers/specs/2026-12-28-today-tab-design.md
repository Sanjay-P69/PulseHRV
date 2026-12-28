# Today tab: time-of-day design (agreed with the owner on mocks, 28 Dec 2026)

**Story:** As Dad, when I open the app I want to see how I am doing and what to do now,
so that I don't have to hunt through boxes.

**Status:** design agreed on mocks. App code not yet approved. The earlier `wip:` commit
on this branch predates this design and does not match it.

## Boxes, in base order
1. **Latest reading**: state, one sentence, HRV, Energy, range line, then 3/7/30-day columns
   directly below (no separator or words between), caption "Average HRV around this time".
2. **Recovery and sleep**: verdict, four figures, small sleep graph, workout advice (morning only).
3. **Last 7 mornings**: columns, with a dashed line of the usual for *that weekday*
   (Mondays against Mondays) over the last 3-4 weeks. Use what exists if less; no earlier
   reading for a weekday means no dot.
4. **Progress of the day**: today plus 3, 7, 30-day average lines by hour, on every tab of it.
5. **Today's readings**: table of the five latest (now, 3, 7, 30 days, state).
   Mark: up/down if more than 3 ms from the 7-day figure, else "about the same".
6. **Breathing**.

One-sentence advice sits above box 1. Boxes not needed at that time fold to one line.

## By time of day
| Time | Open | Folded |
|---|---|---|
| 4 am-1 pm | 1, 2, 3 | 4, 5, 6 |
| 1-5 pm | 1, 4, 5 | 2, 3, 6 |
| 5-10 pm | 1, 6 (if HRV low), 4 | 5, 2, 3 |
| 10 pm-4 am | 1, "wind down" line, strap night status | the rest |

**Low HRV** = at least 3 ms below the 7-day average for that hour, resting. The breathing
card can appear any time after 1 pm. Not during or just after exercise.

## Other situations
- No reading today: "Take reading" button first; yesterday's marked as old.
- Watch not synced: strap sleep if present, marked "waiting for watch".
- No sleep recorded: one line, no score or workout advice.
- Weak signal: keep the last good reading and say why.
- Low 3 mornings running: suggest rest, and a doctor if unwell.
- Under 15 days of data: "not enough days yet" for the 30-day figure.

## Also agreed earlier the same day
- History tab gets the same latest box, readings table and sleep graph.
- Reading button uses watch, strap or both, whichever is connected.

## Sources
Published descriptions only: ouraring.com/blog/new-oura-app-experience,
whoop.com/us/en/thelocker/the-all-new-whoop-home-screen,
the5krunner.com/2022/06/28/garmin-morning-report
