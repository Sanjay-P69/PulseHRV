# Strap night recording that connects every time (proposed, not yet approved)

## Story
As the owner, I want the night recorded from the moment I wear the strap, so that I never need a second app.

## Evidence (read from the phone, 1 Jan 2027)
- 31 Dec: night recording started by itself at 22:00; no beats until 22:24:56; normal until the owner stopped it at
  22:44. He then used Polar Sensor Logger (22:44 to 07:48, no gaps). Whether the strap was worn from 22:00 is not known.
- Recording inside the H10's memory worked: 1200 beats, 22:26 to 22:44, collected to the phone.
- 30 Dec night: beat intervals add up to 573 of about 613 connected minutes, but the app counts 460 minutes, because
  beats are placed by arrival time and arrive in bunches.
- 28 Dec: 16 breaks, strap silent for 121 min (older build).
- `strap_night_auto` is now false: nothing starts at 22:00.
- Polar Sensor Logger is built on the Polar BLE SDK (seen in its APK). Same Bluetooth permissions as ours, and it is
  not exempt from battery optimisation either, so exemption is not the difference.
- Not established: why nothing arrived 22:00 to 22:25. The app keeps no connection log.

## Plan
1. Live heart rate and RR through the Polar BLE SDK for Polar straps (already included); others: scan, then connect.
2. One shared strap connection; no 5-minute gaps between tries at night.
3. Connection diary: each attempt and result, shareable.
4. Also record in the H10's memory every night and collect in the morning.
5. Place beats by their intervals, not arrival time; count coverage from that.
6. Show plainly whether the 22:00 start is on; warn when the strap is not connected 10 minutes after it.
7. Import a Polar Sensor Logger RR file to recover 31 Dec.

Dropped: asking for unrestricted battery use.

## Acceptance (on the phone)
- Strap worn: "Connected" within 30 s. Morning: at least 98% of minutes. Battery used overnight at most 15%.
