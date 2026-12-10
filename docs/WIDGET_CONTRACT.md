# Weather card widgets

The Ultimate launcher picker exposes four providers. Their component names in
`WeatherCardWidgetProvider.Style` are stable so an app update preserves existing bindings.

| Card | Content | Suggested size |
| --- | --- | --- |
| City | Clock, current weather and date | 4×1 |
| Flip | Flip clock, current weather and lunar date | 4×2 |
| Forecast | Today and the next four days | 4×1 |
| Outlook | Clock, current conditions and three forecast days | 4×2 |

Each provider supplies a preview layout and renders directly when bound.
WeatherCardRemoteViews uses the app language and temperature unit. The date and
clock follow the app’s time zone preference, which defaults to the system zone.
The clock opens the system clock app when available. Date and forecast targets
open the calendar. ClockMods provides the fallback for both destinations.

WidgetUpdateCoordinator discovers active cards through AppWidgetManager.
Their presence controls the shared network-constrained 30-minute weather job
and the midnight date update. Forecast and Outlook also use the extended
forecast cache. Outlook schedules its next sky color change.

## Host verification

On an API 31+ test device, install the Ultimate debug and androidTest APKs,
then run the launcher binding, preview, rendering and removal checks.

```sh
adb shell am instrument -w com.clockmods.ultimate.test/com.clockmods.widget.WidgetAcceptanceInstrumentation
```
