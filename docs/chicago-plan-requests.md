# Chicago 2027: Plan requests from the Calendar

The Calendar's **Plan** button lets Antoine ask Claude to plan this week or next.

## What the app writes (Drive folder VibeTrainingAssistant)

`chicago_plan_request_<monday>.json`, one per week (a new request for the same week replaces it):

```json
{"weekStart": "2026-12-28", "weekEnd": "2027-01-03", "planWeek": 2,
 "directives": "away Thu to Sat, long run Sunday", "requestedAt": "…", "status": "pending"}
```

If `chicago_routine_trigger.json` (`{"url": "…/fire", "token": "…"}`) exists in the folder,
the app also fires that Claude Code Routine with a short task naming the week.

## What Claude writes back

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

- A date listed under `days` replaces the bundled plan for that day; an empty list is a rest day.
- `kind` is `run`, `bike`, `gym` (weights) or `race`.
- `steps` (seconds, fraction of FTP) are optional. With them a bike item plays as-is in the indoor
  bike section; without them the app reads text like `5 x 3 min hard, 2 min easy` or `easy spin`.
- Adding the request's Monday to `handled` clears the "waiting for Claude" line in the Calendar.
- Tuesday and Thursday are office days: no runs.
- Week 1 of the winter base plan starts Mon Dec 21, 2026 (moved from Dec 14 at Antoine's ask);
  `planWeek` counts from there and is 0 or less before it.
