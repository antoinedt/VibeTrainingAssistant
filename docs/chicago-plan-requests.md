# Chicago 2027: the plan in Drive, and Plan requests from the Calendar

The whole Chicago plan lives in the Drive folder **VibeTrainingAssistant**, so changing it never
needs a new app build. The app reads two kinds of file there, each versioned the same way
(`<base>.json` is version 0, then `<base>_1.json`, `<base>_2.json`, …; the highest number wins,
and a change is always a **new** file, never an edit of an older one):

| File | What it holds |
| --- | --- |
| `chicago_plan_<n>.json` | The block: start date, race, office days, every week and its sessions. |
| `chicago_plan_overrides_<n>.json` | Day-by-day changes Claude makes after a Plan request. |

For each day the app shows the overrides' entry for that date when there is one, else the plan
file's day. The newest copies read are kept on the phone, so the Calendar and the indoor bike
section still work offline. A phone that has never reached Drive uses a copy of the plan built
into the app (the Dec 15, 2026 plan).

The app reads Drive when the Calendar or the indoor bike setup opens.

## The plan file: `chicago_plan_<n>.json`

```json
{
  "version": 2,
  "updatedAt": "2026-12-15T02:00:00Z",
  "name": "Chicago 2027 winter base block",
  "start": "2026-12-21",
  "race": {"date": "2027-10-10", "title": "Chicago Marathon", "detail": "42.2 km"},
  "noRunDays": ["tue", "thu"],
  "weeks": [
    {"n": 1, "phase": "Restart", "runs": 3, "km": 18, "long_km": 8,
     "hard": "Bike: 5 x 1 min hard, 2 min easy", "recovery": false,
     "days": {
       "mon": [],
       "tue": [{"kind": "bike", "title": "Indoor bike", "detail": "5 x 1 min hard, 2 min easy"}],
       "wed": [{"kind": "run", "title": "Easy run", "detail": "about 5 km"}],
       "thu": [],
       "fri": [{"kind": "run", "title": "Long run", "detail": "8 km"}],
       "sat": [{"kind": "bike", "title": "Easy bike", "detail": "optional"}],
       "sun": [{"kind": "run", "title": "Easy run", "detail": "about 5 km"}]
     }}
  ]
}
```

- `start` is the Monday of week 1. Week `n` starts `start + (n-1)` weeks, unless the week gives
  its own `"start"` (a Monday). Moving the whole block is one change to `start`.
- Week numbers in the Calendar ("Chicago 2027 week 3") and in Plan requests (`planWeek`) count
  from `start`. Phases are the weeks' `phase` values.
- `days` maps a weekday (`mon` … `sun`) to that day's items, in the same item shape as the
  overrides below; an empty list is a rest day. A week without `days` gets the typical week from
  its numbers (Mon easy if 4 runs, Tue bike when `hard` starts with `Bike:`, Wed easy or the run
  workout when `hard` starts with `Run`, Thu rest, Fri long run, Sat easy bike, Sun easy).
- `runs`, `km`, `long_km`, `hard`, `recovery` are the week's targets (km are running km).
- `race` is shown on its date. `noRunDays` are the office days (the week alerts use them).
- Keep every week when writing a new version; the app uses only the newest file.
- A file that doesn't parse, or has no weeks, is ignored and the last good plan stays.

## Plan requests from the Calendar

The Calendar's **Plan** button lets Antoine ask Claude to plan this week or next.

## What the app writes (Drive folder VibeTrainingAssistant)

`chicago_plan_request_<monday>.json`, one per week (a new request for the same week replaces it):

```json
{"weekStart": "2026-12-28", "weekEnd": "2027-01-03", "planWeek": 2,
 "directives": "away Thu to Sat, long run Sunday", "requestedAt": "…", "status": "pending"}
```

If `chicago_routine_trigger.json` (`{"url": "…/fire", "token": "…"}`) exists in the folder,
the app also fires that Claude Code Routine with a short task naming the week.

## What Claude writes back for a request

A **new** file `chicago_plan_overrides_<n>.json` (n one higher than the newest; the bare
`chicago_plan_overrides.json` counts as 0). The app always reads the highest n, so earlier
versions are never overwritten. Carry forward every earlier day and note.

```json
{
  "version": 3,
  "updatedAt": "2026-12-20T21:00:00Z",
  "handled": ["2026-12-14", "2026-12-21"],
  "weekNotes": {"2026-12-21": "One or two sentences on why the week looks like this."},
  "days": {
    "2026-12-22": [{"kind": "bike", "title": "Indoor bike", "detail": "6 x 1 min hard, 2 min easy",
                    "steps": [{"s": 600, "f": 0.55}, {"s": 60, "f": 1.1}, {"s": 120, "f": 0.55}]}],
    "2026-12-24": [],
    "2026-12-27": [{"kind": "run", "title": "Long run", "detail": "9 km"}]
  }
}
```

- A date listed under `days` replaces the plan file's day for that date; an empty list is a rest day.
- `kind` is `run`, `bike`, `gym` (weights) or `race`.
- `steps` (seconds, fraction of FTP) are optional. With them a bike item plays as-is in the indoor
  bike section; without them the app reads text like `5 x 3 min hard, 2 min easy` or `easy spin`.
- Adding the request's Monday to `handled` clears the "waiting for Claude" line in the Calendar.
- Tuesday and Thursday are office days: no runs.
- Week 1 of the winter base plan starts Mon Dec 21, 2026 (moved from Dec 14 at Antoine's ask);
  `planWeek` counts from the plan file's `start` and is 0 or less before it.
- A one-off week goes in the overrides. A change to the block itself (start date, weekly targets,
  phases, the typical week) goes in a new `chicago_plan_<n+1>.json`; overrides keep winning on
  their dates, so carry or drop them deliberately.

## The log: `chicago_log.json` (matches and comments)

After a Strava sync in the Calendar, Vibe asks, for each activity and each gym session logged in
Vibe since the plan started, which planned session it was (a session can be done on another day, even in the next week) and for a
comment. The answers go in `chicago_log.json` in the same folder:

- `activities`: every Strava activity since a week before the plan start, plus Vibe indoor rides
  that aren't on Strava and Vibe gym sessions he answered for (both with negative ids; gym ones are
  below -2000000000000000, and their sets are in `gym_trainings.json`)
  (`{id, name, sport, date, start, km, moving_s, elev_m, avg_hr, effort}`).
- `checkins`: one per activity, `id` = the activity's id:
  - `plan`: `{date, slot, kind, title}`, the planned session it counts for. `date` is the day it
    was planned (can differ from the activity's date), `slot` its place in that day's list.
  - `unplanned: true`: he said it was extra, not in the plan.
  - Neither: not answered yet.
  - `comment`: his own words on how it went (legs, breathing, pain). `answered_at`: when.
  - `pain_by_area`: `{calf, hip, knee}`, his 0 to 10 scores after the session. Absent means he
    didn't say, not that nothing hurt. `pain` is the highest of them and `where` the areas above 0;
    a `pain` of 0 without `pain_by_area` comes from older builds that never asked.
  - `note`, `type`, `effort`: what a Vibe indoor ride saved (the app's summary, not his words).

When planning, use `plan` to see which planned sessions were done, moved or missed (a planned
session with no check-in pointing at it was missed), and read every `comment` of the last weeks:
pain, fatigue or a session that felt too hard should shape the next week. Look at the
`pain_by_area` trend too: above 2, or rising from session to session, is a reason to ease off.

The Road to Chicago weekly grade counts a matched activity in the week its session was planned,
counts planned sessions done from the matches (extra ones add km and points, not sessions), and
Sarge's line flags a week with a pain score above 2, or whose comments mention pain. Gym sessions
count as lifts on the day their planned session was planned; one that is also on Strava counts once.
