import json, datetime as dt
D=dt.date
start=D(2026,12,21)
acts=[]; i=[9000]
def run(day,km,hour=7,elev=40):
    i[0]+=1
    acts.append(dict(id=i[0],name="Run",sport="Run",date=str(day),start=f"{day}T{hour:02d}:10:00Z",km=km,moving_s=int(km*330),elev_m=elev,avg_hr=140))
def lift(day):
    i[0]+=1
    acts.append(dict(id=i[0],name="Weights",sport="WeightTraining",date=str(day),start=f"{day}T18:00:00Z",km=0,moving_s=2700,elev_m=0))
W=[ # runs (weekday, km, hour, elev), lifts
 ([(0,5,7,30),(2,5,7,30),(4,7,7,40)],[1,3]),
 ([(0,6,7,30),(2,6,7,30),(4,8,7,40)],[3]),
 ([(0,5,7,30),(2,5,21,30),(4,7,7,40)],[1,3]),
 ([(0,6,7,30),(2,7,7,30),(4,10,7,40)],[1,4]),
 ([(0,8,7,30),(2,10,7,30),(4,16,7,60),(6,8,7,30)],[2]),
 ([(0,6,7,30),(2,8,7,180),(4,12,7,40),(6,4,7,30)],[1,3]),
 ([(0,7,7,30),(2,8,7,30),(4,13,7,40),(6,5,7,30)],[1,3]),
]
for n,(rs,ls) in enumerate(W):
    m=start+dt.timedelta(weeks=n)
    for d,k,h,e in rs: run(m+dt.timedelta(days=d),k,h,e)
    for d in ls: lift(m+dt.timedelta(days=d))
run(D(2027,2,8),6)
json.dump(dict(version=1,activities=acts),open("strava_activities.json","w"))
road=dict(version=1,verdicts=[],bosses=[dict(level=3,key="storm",start="2027-01-12",**{"from":"2027-01-12"},to="2027-01-18",status="won",doneOn="2027-01-15",target=0.0,savedAt=1)],unlocks=[])
json.dump(road,open("road_to_chicago.json","w"))
print(len(acts))
