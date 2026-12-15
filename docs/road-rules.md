# Road to Chicago point rules

The app reads the newest `road_rules_<n>.json` in the Drive folder VibeTrainingAssistant
(highest n wins; the version is taken from the file name). Without one, it uses the built-in
rules, which are the same as `docs/road_rules_1.json`. Any field left out keeps its built-in
value, so a file can hold only what changes.

A plan week gets its points when Sarge grades it (the Tuesday after the week). Those points are
kept in `road_to_chicago.json` with the rules version used, so a new rules file only changes
weeks not graded yet. Levels and the boss reward always use the newest rules, so a change to
`levels` moves the level right away: never make a level harder to reach than the one he is on.

## Fields

| Field | Meaning |
| --- | --- |
| `run`, `ride`, `weights`, `other` | `perKm`, `perMin`, `perSession`, `dayCap` (0 = no cap). Runs are Strava runs of 1 km or more, rides are any ride (indoor ones included), weights are gym days (Vibe gym sessions and Strava strength), other is any other Strava activity of 10 min or more. |
| `plan.perSession` | Each planned run, bike or lift session done that week, matched by kind within the week. |
| `plan.allDone` | Every planned session done. |
| `plan.kmOnPlan`, `plan.kmBitMore` | Run km within 90-110% of the plan; and more when 100-110%. |
| `plan.liftsPerWeek` | Lifts asked for when the plan has fewer gym days. |
| `plan.extraLift`, `plan.extraLiftMax` | Points per lift past what the week asked, and how many count. |
| `plan.runKmCapOfPlan` | Run km past this share of the plan earn no running points (1.2 = 120%). 0 = no cap. |
| `grade` | Points Sarge's grade adds: A, B, C, D. |
| `streaks` | `perWeek` x weeks in a row, from the second week, up to `cap`. `kinds`: `plan` (graded B or better), `lifts` (lifts asked for done), `runs` (every planned run). |
| `bossWin` | Points for each boss beaten. |
| `levels` | Level L needs `base` x (L-1)^`exponent` points. |

## Monthly review

Read `road_to_chicago.json` (each graded week has `points`, `parts` by source and `rules`),
the plan, Strava and his goals (not getting hurt, more running, more weight sessions). Propose
changes to Antoine in the chat. Only after his yes, write `road_rules_<n+1>.json` with the
whole set of rules and a `note` saying what changed and why.
