# Road to Chicago point rules

The app reads the newest `road_rules_<n>.json` in the Drive folder VibeTrainingAssistant
(highest n wins; the version is taken from the file name). Without one, it uses the built-in
rules, which are the same as the newest `docs/road_rules_<n>.json` (now `road_rules_2.json`). Any field left out keeps its built-in
value, so a file can hold only what changes.

A plan week gets its points when Sarge grades it: on the Tuesday after the week, or later, once
Strava has synced and the Repas file has been read on that Tuesday or after. A failed sync or read
doesn't count, and the week keeps a provisional score until then. Repas is not waited for
without a Google sign-in or when Drive has no Repas file. A boss doesn't
get away before a Strava sync made two days or more after its last day. Those points are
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
| `food` | From the Repas app (Drive folder `Repas`, `repas-donnees.json`). `homeDinner` per dinner not named in `outNames`, plus the best of `labels` (Repas recipe labels). A week with `minLogged` dinners logged and at most `outFreePerWeek` meals out gets `outUnderBonus`; each meal out past that adds `outOver`. |
| `drinks` | Daily counts from Repas; a day not logged counts as nothing. `dryDay` per day logged at 0. `weekGoodBonus` when the week is at or under `weekGood` with `minLoggedDays` logged. `weekOver` when over `weekMax`. `heavyDayPoints` per day over `heavyDay`. |
| `sargeHabits` | Points off Sarge's 0-100 score: `drinksOverWeekMax`, `perHeavyDay` (up to `heavyDayMax`), `manyMealsOut` (meals out past `outFreePerWeek` + 1); `goodDrinkWeek` added back for a good drinks week. |

## Monthly review

Read `road_to_chicago.json` (each graded week has `points`, `parts` by source and `rules`),
the plan, Strava and his goals (not getting hurt, more running, more weight sessions, weight and alcohol), and the Repas file. Propose
changes to Antoine in the chat. Only after his yes, write `road_rules_<n+1>.json` with the
whole set of rules and a `note` saying what changed and why.
