# Core features

With BiciRadar you can:

- See the nearest station.
- Find stations with available bikes.
- Find stations with free docks.
- Open favorites.
- Check station status by name or number.
- Get directions to a station.

## Saving nearby stations

Swipe left on a station card in **Nearby** to save it. A heart beside the station name marks saved stations. The first time you see a card, it slides left to demonstrate the gesture. Swipe left again to remove a favorite. Tap the card for details.

## Changing a saved station’s category

In **Favorites**, tap the heart next to the station name or the current Home or Work label and choose **Home**, **Work** or **Favorite**. Choosing **Favorite** unpins the station and keeps it in the list. If you replace Home or Work, the previous station stays in your favorites. To delete a saved station, choose **Remove from favorites** in the same menu.

## Trip mode: on foot or cycling

Use the **On foot / Cycling** selector at the top of Nearby to tell BiciRadar
what you are about to do:

- **On foot**: only stations with bikes available are listed, ordered by
  distance, and the map recommends the "With bikes" filter.
- **Cycling**: only stations with free slots are listed, ordered by distance,
  and the map recommends the "With slots" filter.

Nearby cards highlight bike counts on foot and free docks when cycling. A red label indicates three or fewer bikes or free docks.

The mode is saved as a preference. Changing it on Nearby also reorders the map
filters so the recommended one comes first. Any availability filter you pick
manually on the map takes priority over the one suggested by the mode.

On Nearby, the **Route** action follows the mode too: it opens walking
directions when you are on foot and cycling directions when you are riding.

## Filtering and sorting Nearby

The Nearby list has a **Search station** field to find any station by name,
address, or station number, and shows the full scrollable list of matching
stations. It also has a **Filters** button that opens a panel where you can:

- **Bike type**: both, e-bikes, or mechanical bikes. This option only appears in
  cities whose data distinguishes both types.
- **Show up to** (maximum distance in the list): 500 m, 1 km, or 2 km. The
  default is 2 km, so the list is capped at 2 km unless you pick a smaller
  value. This only affects the list; the radius used by quick actions, widgets,
  the watch and voice shortcuts is a separate **Quick search radius** setting
  in Settings.
- **Favorites only**: show only your saved stations.
- **Sort by**: nearest, most bikes, most free slots, name, or best predicted
  availability.

**Best predicted availability** uses each station's hourly usage pattern for the
current hour; otherwise it falls back to the availability reported right now.
Patterns are built from a rolling week of observations, so a city that was just
added falls back to live availability until it has collected samples for that
hour. Filters, search, and sorting apply for the current session and reset when
you switch city.

## Usage patterns

The station detail includes a **Usage pattern** card that summarises how busy a
station usually is at each hour: average bikes, average free docks and
occupancy, split into weekdays (Mon–Fri) and weekends (Sat–Sun). Like the
prediction above, it covers a rolling week; until there is enough history the
card shows "No usage pattern data available." instead of an invented value.
A few operators don't publish how many free docks each station has, so those
cities always show the empty card; BiciRadar never estimates the missing counts.

When there is data for the exact current hour and day type, the station detail
also shows a one-line expectation ("At this time there are usually ~3 bikes and
~5 free docks"). It is hidden when there is no history for that hour, and shows
only bikes when the operator doesn't publish free docks.

The same line also appears on the Home and Work cards in Favorites, only while
the station data is fresh and the city has history.

## Where alerts and routines live

Alerts and routines are one thing: an **Alert**, either always on or on a
schedule. There is one **Alerts** list, and every entry point opens it:

- The **bell at the top of Nearby**, next to the refresh button. It is always
  visible; it shows how many alerts are active (enabled and not paused) and,
  with none, leads to the empty state with **New alert**.
- The **bell at the top of Favorites**, with the same counter, and the bell on
  each favorite station (opens that station's alerts first).
- **Profile / Settings → Manage alerts**, which also shows whether you are
  signed in or using BiciRadar in local-only mode.

## Alerts on a station

Every station detail has an **Alerts for this station** card, whether or not the
station is saved. You can add **several alerts to the same station** (for
example "no bikes" and "at least 3 free docks"); each has its own on/off switch
and can be edited or removed. Saving or removing a favorite never creates,
changes or deletes an alert.

Adding or editing an alert opens one full-screen **New alert** screen, the same
one used for routines. Choose **When**: **Always** (an alert on one station:
"runs out of bikes/docks" or "at least N") or **On a schedule** (days, time,
duration and one or more stations, which creates a routine). Open an existing
alert to change its condition or remove it.

When a station selected on the map has alerts, a small bell with the number of
alerts appears next to its name; tap it to open the station and manage them.
Alerts still need an account, as described below.

## Scheduled alerts (routines)

An alert can run on a schedule to monitor your stations, so you find out before
leaving that your regular station has bikes (or free docks). Create one from the
**Alerts** list (see above) with **New alert → On a schedule**.

- A **routine** has one shared schedule: the days of the week and the time.
- Each routine can include **several stations**; every station keeps its own
  monitoring duration (5/10/15/20 min) and what to watch (bikes or free docks).
- Monitoring starts **10 minutes before** the configured time. From this
  release, the watch runs **on the BiciRadar backend**, not on the device: the
  app syncs your routines when you sign in and the server opens a monitoring
  window around the scheduled time, then sends a **push notification** (with a
  suggested nearby alternative) if the station runs out of bikes or docks.
- Stations are added from **Favorites**, a **manual search**, or by picking a
  station **on the map**.
- Scheduled alerts can be enabled/disabled, edited and deleted from the Alerts list.
- The day chips (Mon-Sun) are announced with the full day name (for example
  "Monday") by screen readers such as TalkBack and VoiceOver.

Because monitoring is server-side:

- It works even with the app closed, and consistently on **Android and iPhone /
  Apple Watch** (the same push reaches your phone and is reflected on the watch).
- The app keeps a **local copy** of routines and works offline; changes sync
  when you are signed in. Without a backend/Auth0 configuration the app stays in
  **local-only mode** ("On this device only").
- Alerts for **Home**, **Work** and your **favorites** are delivered by the
  backend as push notifications, so they **require signing in**. Without an
  account, favorites, Home/Work, widgets, the watch and the nearby list/map keep
  working normally; only the alerts are unavailable.
- Your **saved places and alerts** are also watched by the server, which is the
  single source of availability notifications. Widgets and watch complications
  are refreshed when you open the app and when a push arrives.

## Choosing a trip destination

Open **Trip** to see your favorites and nearby stations. Select a station, or search for a station, address or place. Switch between **Map** and **List** on the same screen. Selecting a station uses that station directly. Choosing an address or a point on the map lets BiciRadar suggest a nearby station with free docks.

## Trip monitoring

Trip monitoring requires a BiciRadar account, because the watch runs on the
server. You can pick a destination and a station without being signed in; the
monitoring card explains that watching needs an account and offers **sign in or
create an account**. After signing in, your destination, station and duration
are kept and you tap **Start monitoring** once.

When you start a trip, the app asks the backend to watch your destination
station for the chosen duration (5/10/15/20 min) and cancels the watch early
when you arrive or when the alert with the alternative is delivered. The backend
stops on its own when the time is up, so nothing is left monitoring forever even
if the app is closed. The Trip tab does not manage alerts: once a station is
chosen, a discreet **Alert me about this station** link opens the New alert
screen with that station pre-filled and **Always** selected.

## Watch (Wear OS and Apple Watch)

The watch apps have a **Monitoring** section (Spanish UI: "Vigilancia"; actions
read "Vigilar..." / "Vigilando..."). Starting it from the watch is handled by the
phone, so you must be signed in on the phone; otherwise the watch shows "Sign in
on your phone to monitor".

On Wear OS, buttons are plain text (no arrow or star symbols), the low
availability status reads "Low availability" (Spanish: "Poca disponibilidad"),
and the ongoing monitoring notification title says whether the station is being
monitored for **bikes** or for **free docks**.

## Suggested Home and Work

If you have not set **Casa** or **Trabajo**, BiciRadar can suggest one at the
top of **Favorites**: for example "You often open Plaza España in the evening
or at night. Save it as Home?". Tap **Save as Home / Save as Work** to assign
it, or **Not now** to dismiss it; a dismissed station is never suggested again
for that role.

The suggestion is conservative. It only appears when you have opened the same
station on at least 3 different days in the last 30 days, in the evening and
night (Home) or during the day on weekdays (Work), and the pattern does not
point to both roles or to several stations equally. It is never shown when that
role is already set or when the station is unavailable.

This is local only. The app counts, on your device, which stations you open
yourself (station detail and route buttons) and in which part of the day. It
does not use your location in the background, does not send anything to a
server, is not synced to your account or watch, and keeps at most 20 stations
for 30 days.

## Account and data

Signing in is optional: BiciRadar works anonymously and keeps routines and
favorites on the device. When you are signed in, routines, alerts and the watch
sync with your account.

To delete your account, open **Profile → Cuenta → Eliminar cuenta**. The app
deletes the account and the data tied to it on the server (routines, alerts and
registered devices), removes the local copy of the routines and signs you out.
The action cannot be undone. Favorites and saved places stay on the device.

To forget what the app has learned to suggest Casa/Trabajo, open **Profile →
Clear usage data** and confirm. Only the usage learned on the device (the
stations you opened) is deleted; your favorites, saved places and alerts are not.

**Profile / Settings** also shows the current location and notification
permission status (granted, denied, or not requested) with a shortcut to the
system app settings, plus the installed app version and whether the app is in
local mode or synced with your account. These values refresh when you return
from the system settings.

## Next

- [iPhone - Siri and Shortcuts](iPhone-Siri-and-Shortcuts)
- [Apple Watch - Siri and Shortcuts](Apple-Watch-Siri-and-Shortcuts)
- [Android - Google Assistant](Android-Google-Assistant)
