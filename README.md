# EasyWalk

An Android app for recording walks and enjoying them afterwards. It is made for people who do not use
many apps: one big button starts a walk, one big button ends it. English and German.

**Install:** scan this code with an Android phone (Android 8 or newer), or open
[EasyWalk.apk](https://github.com/hofheinz/EasyWalk/releases/latest/download/EasyWalk.apk) on it. Then open the downloaded
file and confirm that the browser may install apps. [Steps in German](https://github.com/hofheinz/EasyWalk/releases/latest)

<img src="docs/install.png" width="220" alt="QR code for downloading the app">

The newest state of the main branch, which may have rough edges, is in the
[preview](https://github.com/hofheinz/EasyWalk/releases/tag/preview).

## What it does

- Records the walk with the phone's GPS, also while the screen is off.
- Lets people add the beginning later if they pressed Start late: they tap on the map where they set out. That part is
  drawn as a dashed line, and its time is estimated from their speed on the rest of the walk.
- Shows the walk on a detailed map. Dragging along the hill profile moves a dot along the path, and *Walk it again* goes
  along the whole walk in 15 seconds.
- Shares a walk as a picture with the whole route, the mountain, the distance and the time.
- Draws the hills of each walk as the mountain that was climbed, with a flag on the highest point, and tells how many floors
  of stairs that would be. A height difference of 25 m is already a full mountain, and a flat walk stays low.
- Stores the map of an area on the phone, up to 20 km wide, for walks without internet.
- Counts the metres climbed over all walks and compares them with real landmarks, from Cologne Cathedral
  (157 m) to Mount Everest (8,849 m).
- Has a weekly goal for the time on foot, one hour to begin with. Every minute counts, in as many walks as one likes.
- Picks one thing to celebrate after each walk. Half an hour is good, an hour is a serious achievement. It never says that
  a walk was shorter or slower than before.
- Counts weeks and not days ("In 9 of the last 10 weeks"), does not point out a missed week, and welcomes people back
  after a break.
- Asks after a walk how the user feels, for one optional tap, and later shows how often walking helped.
- Tells one new thing that research says about walking after each walk. There are 50 of them. Those that were shown can be
  read again under *Progress*, together with their background and source. All of them are in
  [docs/good-to-know.md](docs/good-to-know.md). **A doctor has not checked them yet.**
- Gives medals with up to three stars, such as *Lucky Streak* or *Home Turf*. They reward going out, variety and curiosity,
  and never speed. Some are measured by the person's own usual walk or own weekly goal, so that they suit everybody. A star
  that was earned stays, and a series that has ended is not mentioned. The rules are in
  [Medals.kt](app/src/main/java/io/github/hofheinz/easywalk/core/Medals.kt).
- Notices a forgotten recording, asks after 20 minutes without movement, and ends the walk after an hour.

Walks, answers, medals and collected cards are stored on the phone. There is no account and no server. If the user has switched on Android's own
backup, they are part of it, so that they move to a new phone.

## Maps and elevation

| Where | Map | Source |
|---|---|---|
| Germany | Official topographic map with contour lines, footpaths and farm tracks | [basemap.de](https://basemap.de) / BKG, CC BY 4.0 |
| Switzerland | National map | [swisstopo](https://www.swisstopo.admin.ch) |
| Elsewhere | OpenStreetMap with hill shading | [OpenFreeMap](https://openfreemap.org), © OpenStreetMap contributors |
| Elevation, everywhere | Laser scans of the national mapping agencies: 1 m or finer in Germany, 2 m or finer in Switzerland, 30 m or finer elsewhere | [Mapterhorn](https://mapterhorn.com/attribution) |

None of them needs a key. To show a map, the phone asks these servers for the tiles of that area. A walk
leaves the phone only as a picture that the user shares.

A stored area holds the same maps and the heights, about 50 MB for 15 × 15 km. `MapServer` gives the map library
addresses that exist only inside the app. That way a stored map is still found when a server changes its own addresses,
which OpenFreeMap does with every update.

Heights come from the elevation data and not from GPS, whose heights can be off by tens of metres.

## Working on it

Needs JDK 21 and the Android SDK.

```
./gradlew :app:assembleDebug                                      # build
./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true     # tests; pictures of all screens in app/build/screens
```

| Folder | Content |
|---|---|
| `app/…/core` | GPS filter, climb, goals, highlights, medals and encouragement. Plain Kotlin without Android |
| `app/…/data` | Database, collected cards and medals, elevation tiles, map addresses and stored areas |
| `app/…/record` | The recording service |
| `app/…/ui` | Screens, charts and the map |
| `smoketest` | A walk recorded on an emulated phone, as a separate program |

Texts are in `app/src/main/res/values` (English) and `values-de` (German). The German texts avoid "ß" so
that they suit Switzerland as well.

Every push to `main` runs the tests, records walks on an emulated phone with and without internet, and then replaces
the preview. To hand the current preview to testers, open *Actions → Release → Run workflow* on GitHub.

**Signing.** Android only accepts an update with the right key. The first versions were signed with
`app/preview.keystore`, which is public. The private key is in the repository secret `EASYWALK_SIGNING_KEY`, and
`app/signing.lineage` proves that it takes over from the public one, so the app can be updated and keeps its walks. Keep a
copy of the private key in a safe place: without it, nobody can update the installed apps any more. Each build tests the
change of keys on emulated phones with a key of its own.

The font is [Overpass](https://fonts.google.com/specimen/Overpass), under the
[SIL Open Font License](licenses/Overpass-OFL.txt).
