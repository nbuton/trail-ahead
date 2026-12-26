"""Makes the maps of the departments that work/maps lacks: python3 tools/france.py seconds jobs [code,...]
Run tools/departments.py first. Safe to stop and start again."""
import json,os,subprocess,sys,time,shutil,glob
from concurrent.futures import ThreadPoolExecutor
os.chdir(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); T0=time.time(); LIMIT=float(sys.argv[1]); JOBS=int(sys.argv[2])
C="01 Ain;02 Aisne;03 Allier;04 Alpes-de-Haute-Provence;05 Hautes-Alpes;06 Alpes-Maritimes;07 Ardèche;08 Ardennes;09 Ariège;10 Aube;11 Aude;12 Aveyron;13 Bouches-du-Rhône;14 Calvados;15 Cantal;16 Charente;17 Charente-Maritime;18 Cher;19 Corrèze;2A Corse-du-Sud;2B Haute-Corse;21 Côte-d'Or;22 Côtes-d'Armor;23 Creuse;24 Dordogne;25 Doubs;26 Drôme;27 Eure;28 Eure-et-Loir;29 Finistère;30 Gard;31 Haute-Garonne;32 Gers;33 Gironde;34 Hérault;35 Ille-et-Vilaine;36 Indre;37 Indre-et-Loire;38 Isère;39 Jura;40 Landes;41 Loir-et-Cher;42 Loire;43 Haute-Loire;44 Loire-Atlantique;45 Loiret;46 Lot;47 Lot-et-Garonne;48 Lozère;49 Maine-et-Loire;50 Manche;51 Marne;52 Haute-Marne;53 Mayenne;54 Meurthe-et-Moselle;55 Meuse;56 Morbihan;57 Moselle;58 Nièvre;59 Nord;60 Oise;61 Orne;62 Pas-de-Calais;63 Puy-de-Dôme;64 Pyrénées-Atlantiques;65 Hautes-Pyrénées;66 Pyrénées-Orientales;67 Bas-Rhin;68 Haut-Rhin;69 Rhône;69M Métropole de Lyon;70 Haute-Saône;71 Saône-et-Loire;72 Sarthe;73 Savoie;74 Haute-Savoie;75 Paris;76 Seine-Maritime;77 Seine-et-Marne;78 Yvelines;79 Deux-Sèvres;80 Somme;81 Tarn;82 Tarn-et-Garonne;83 Var;84 Vaucluse;85 Vendée;86 Vienne;87 Haute-Vienne;88 Vosges;89 Yonne;90 Territoire-de-Belfort;91 Essonne;92 Hauts-de-Seine;93 Seine-Saint-Denis;94 Val-de-Marne;95 Val-d'Oise"
C=dict(q.split(" ",1) for q in C.split(";")); D=json.load(open("work/departments.json")); assert set(C.values())==set(D),set(C.values())^set(D)
only=sys.argv[3].split(",") if len(sys.argv)>3 else list(C)
todo=[c for c in only if not (os.path.exists(f"work/maps/{c}.map") and os.path.exists(f"work/maps/{c}.geo"))]
os.makedirs("work/logs",exist_ok=True); os.makedirs("work/unfinished",exist_ok=True); os.makedirs("work/maps",exist_ok=True)
def one(c):
    if time.time()-T0>LIMIT: return
    n=C[c]; la,lo=D[n][1:3]; t=time.time(); L=open(f"work/logs/{c}.log","w")
    if not os.path.exists(f"work/{n}/.ok"):
        if subprocess.run([sys.executable,"tools/fetch.py","--name",n,"--near",f"{la},{lo}"],stdout=L,stderr=L).returncode: print("FETCH FAILED",c,n,flush=True); return
        open(f"work/{n}/.ok","w").close()
    f=time.time()-t
    r=subprocess.run([sys.executable,"tools/pack.py","--name",n,"--center",f"{la},{lo}","--out",f"work/unfinished/{c}.map"],stdout=L,stderr=L).returncode
    if r: print("PACK FAILED",c,n,flush=True); return
    for e in("geo","map"): shutil.move(f"work/unfinished/{c}.{e}",f"work/maps/{c}.{e}")
    for q in glob.glob(f"work/{n}/*"): os.remove(q)
    os.remove(f"work/{n}/.ok"); os.rmdir(f"work/{n}")
    print(c,n,"fetch %d s, pack %d s, %.1f MB"%(f,time.time()-t-f,os.path.getsize(f"work/maps/{c}.map")/1e6),flush=True)
with ThreadPoolExecutor(JOBS) as ex: list(ex.map(one,todo))
print("left",len([c for c in C if not os.path.exists(f"work/maps/{c}.map")]),"after %d s"%(time.time()-T0))
