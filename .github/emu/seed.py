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
def other(day,sport,mins,km=0):
    i[0]+=1
    acts.append(dict(id=i[0],name=sport,sport=sport,date=str(day),start=f"{day}T18:00:00Z",km=km,moving_s=mins*60,elev_m=0))
for n in range(7):
    m=start+dt.timedelta(weeks=n)
    other(m+dt.timedelta(days=1),"VirtualRide",50,22)
    other(m+dt.timedelta(days=5),"Walk",70,5)
run(D(2027,2,8),6)
other(D(2027,2,9),"VirtualRide",45,20)
json.dump(dict(version=1,activities=acts),open("strava_activities.json","w"))
# Week 1 graded by Build 69, before points existed.
old=dict(n=1,monday="2026-12-21",grade="A",score=93,line="Textbook week, recruit.",km=17.0,plannedKm=18.0,runs=3,plannedRuns=3,gym=2,longest=7.0,savedAt=1)
road=dict(version=1,verdicts=[old],bosses=[dict(level=3,key="storm",start="2027-01-12",**{"from":"2027-01-12"},to="2027-01-18",status="won",doneOn="2027-01-15",target=0.0,savedAt=1)],unlocks=[])
json.dump(road,open("road_to_chicago.json","w"))
print(len(acts))

# Repas: dinners and drinks for every week; week 4 heavy (New Year), week 6 many meals out.
import random
random.seed(4)
recipes=[dict(name="Saumon au four",labels=["Poisson"]),dict(name="Chili",labels=["Viande"]),dict(name="Dal",labels=["Végétarien"]),dict(name="Pâtes pesto",labels=["Pâtes","Végétarien"])]
dinners=[];drinks=[]
for n in range(8):
    m=start+dt.timedelta(weeks=n)
    for d in range(7):
        day=m+dt.timedelta(days=d)
        if day>D(2027,2,10): break
        out = (n==5 and d in (1,2,3,5)) or (n!=5 and d in (5,))
        dinners.append(dict(date=str(day),recipe="Restaurant" if out else random.choice(recipes)["name"]))
        if n==3: c=[2,3,1,6,5,2,0][d]
        else: c=[0,1,0,0,2,2,0][d]
        if d!=6 or n%2==0: drinks.append(dict(date=str(day),count=c))
json.dump(dict(format="repas",version=2,exportedOn="2027-02-10",recipes=recipes,dinners=dinners,drinks=drinks),open("repas_cache.json","w"),ensure_ascii=False)
