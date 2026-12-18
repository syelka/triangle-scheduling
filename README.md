# Háromszög-ütemezés: Greedy algoritmus és CPLEX-alapú optimum-vizsgálat

Java (17+) projekt a háromszög-ütemezési problémához (*triangle scheduling*, TS):

- **Greedy algoritmus** Dürr et al. (2018) 3. definíciója szerint – egy olvasható, a definíciót szó szerint
  követő változat és egy gyors, O(n log n) idejű változat (a cikk 1 048 576 elemű inputja ~5 s).
- **CPLEX-integráció** (IBM ILOG CPLEX Java API):
  - az optimális makespan pontos kiszámítása két MILP-modellel (diszjunktív és időindexelt),
  - Balogh et al. (2024) legrosszabb-eset kereső modellje (3. fejezet), CPLEX-re linearizálva.
- **Kísérletfuttató parancssori eszköz**: Greedy vs. optimum összevetés konkrét, fájlból olvasott vagy véletlen
  inputokon, CSV-kimenettel; a cikkek összes közölt inputjának reprodukálása.
- CPLEX nélkül is működő ellenőrző eszközök: korlátozás és szétválasztás alapú pontos megoldó kis n-re, alsó
  korlátok, az egymást követő egészekre vonatkozó zárt képlet (3. tétel), a rekurzív konstrukció explicit optimális
  ütemezése.

## Projektszerkezet

| Csomag / osztály | Tartalom |
|---|---|
| `model.Instance` | Input (méretek csökkenő sorrendben), beolvasás (`"96,36,24*2,5*12,3*16"`), bináris fa arány, epsilon-perturbáció |
| `model.Schedule` | Ütemezés, makespan, megengedettség-ellenőrzés (O(n log n)), legkorábbi kezdés adott sorrendhez |
| `greedy.ReferenceGreedy` | A Greedy a definíció szó szerinti megvalósításával (O(n²)) – a dolgozatba ez jól bemutatható |
| `greedy.GreedyScheduler` | Ugyanaz O(n log n) időben (implicit kulcsú treap); bitre azonos eredményt ad |
| `greedy.TieBreak`, `greedy.LastGapMode` | Döntetlen-kezelés (első/utolsó maximális rés) és a makespan két értelmezése (lásd lent) |
| `bounds.LowerBounds` | Dürr-féle 2S+m korlát, Balogh-féle L_max, triviális korlát |
| `exact.BruteForceSolver` | Pontos megoldó CPLEX nélkül (n ≲ 12–16) |
| `exact.ConsecutiveIntegers` | OPT(p, q) zárt képlete (Balogh et al. 3. tétel) |
| `cplex.CplexOptimalSolver` | Optimális makespan CPLEX-szel (`DISJUNCTIVE`, `TIME_INDEXED`, `AUTO`) |
| `cplex.WorstCaseModel` | Balogh et al. (1)–(28) modellje: legrosszabb input keresése adott n-re |
| `cplex.CplexSettings`, `CplexSupport` | Időkorlát, szálak, MIP gap, modell-export; CPLEX elérhetőségének ellenőrzése |
| `experiments.ExperimentSuite` | A dolgozat kísérletsorozata (`experiment` parancs) |
| `experiments.InstanceFamily`, `NestedConstruction`, `BadInstanceSearch` | Véletlen inputcsaládok; beágyazott és kereséssel talált rossz inputok |
| `experiments.*` (többi) | Cikkbeli inputok, rekurzív konstrukció, véletlen inputok, összevetés, CSV |
| `lowerbound.*` | Alsó korlát a közelítési arányra: tömör bázisok (`CompactBase`, `KnownBases`), tömörített résösszeg-szimuláció (`SizeMultiset`, `CompressedGreedy`), báziskeresés (`CompactBaseSearch`), vizsgálat (`LowerBoundStudy`) |
| `cli.Main` | Parancssori belépési pont |

## Telepítés

### 1. A `cplex.jar` telepítése a helyi Maven repóba

A CPLEX nincs a Maven Centralon, ezért egyszer telepíteni kell a helyi repóba (a verziót igazítsd a sajátodhoz,
és ha eltér, a `pom.xml`-ben a `cplex.version` tulajdonságot is):

```bash
# Windows (PowerShell / cmd)
mvn install:install-file -Dfile="C:\Program Files\IBM\ILOG\CPLEX_Studio2212\cplex\lib\cplex.jar" -DgroupId=com.ibm.ilog -DartifactId=cplex -Dversion=22.1.2 -Dpackaging=jar

# Linux
mvn install:install-file -Dfile=/opt/ibm/ILOG/CPLEX_Studio2212/cplex/lib/cplex.jar -DgroupId=com.ibm.ilog -DartifactId=cplex -Dversion=22.1.2 -Dpackaging=jar
```

### 2. A natív könyvtár

A `cplex.jar` mellé a natív könyvtár is kell (`cplex2212.dll` / `libcplex2212.so` / `libcplex2212.dylib`):

| Platform | Mappa | Hogyan |
|---|---|---|
| Windows | `...\CPLEX_Studio2212\cplex\bin\x64_win64` | A telepítő általában hozzáadja a `PATH`-hoz, ekkor nincs teendő |
| Linux | `.../CPLEX_Studio2212/cplex/bin/x86-64_linux` | `export LD_LIBRARY_PATH=...` vagy `-Djava.library.path=...` |
| macOS | `.../CPLEX_Studio2212/cplex/bin/arm64_osx` (vagy `x86-64_osx`) | `-Djava.library.path=...` |

IntelliJ IDEA-ban: *Run → Edit Configurations → VM options*: `-Djava.library.path=<a fenti mappa>`.

> A **Community Edition** legfeljebb 1000 változós és 1000 feltételes modelleket old meg; a nagyobb modellekhez
> (pl. a 32 elemű sorozat optimuma, vagy a legrosszabb-eset modell n ≳ 10-re) a teljes, egyetemi
> (IBM Academic Initiative) változat kell.

### 3. Fordítás, tesztek

```bash
mvn package            # fordítás + tesztek + target/triangle-scheduling-1.0.0.jar (futtatható)
mvn test               # csak a tesztek; a CPLEX-es tesztek "skipped"-ek, ha a CPLEX nem érhető el
mvn test -Dcplex.jvm.args=-Djava.library.path=/opt/ibm/ILOG/CPLEX_Studio2212/cplex/bin/x86-64_linux
```

## Futtatás

```bash
java -jar target/triangle-scheduling-1.0.0.jar help
# ha a natív könyvtár nincs a PATH-on / LD_LIBRARY_PATH-on:
java -Djava.library.path=<CPLEX>/cplex/bin/<platform> -jar target/triangle-scheduling-1.0.0.jar opt --jobs "8,3,2,2"
# vagy Mavenből:
mvn compile exec:java -Dexec.args="paper"
```

### CPLEX nélkül futó parancsok

```bash
greedy --jobs "8,3,2,2" --tie last --trace          # Greedy lépésenként (rés helye, hossza, makespan-növekmény)
greedy --jobs "8,3,2,2" --perturb "1000:4,1,1,0"     # a cikk epsilon-technikája: 8004, 3001, 2001, 2000
exact  --jobs "48,18,12,12,5*4,3*8"                  # pontos optimum (korlátozás és szétválasztás)
paper                                                # a két cikk összes közölt inputjának reprodukálása
recursive --steps 2                                  # rekurzív konstrukció: 32, 1024, 1 048 576 elem
consecutive --max 200                                # {p..q} inputok: Greedy vs. 3. tétel
```

### CPLEX-es parancsok

```bash
# Egy input optimuma (a modell kiírható .lp fájlba, ami a dolgozatban is jól mutat)
opt --jobs "96,36,24*2,5*12,3*16" --formulation time --export t0.lp

# Greedy vs. OPT több inputon, CSV-be
compare --file examples/inputs.txt --csv results/paper.csv

# Véletlen kísérlet: n = 8..12, mindegyikből 200 input, log-egyenletes méretek, 30 s/input időkorlát
random --n 8 --n-to 12 --count 200 --max 50 --dist loguniform --seed 1 --time 30 --csv results/random.csv

# Legrosszabb input keresése (Balogh et al. 1. és 2. táblázat)
worst --n 4 --to 8 --time 600 --csv results/worst.csv
worst --n 10 --bound lb --time 3600
```

Közös opciók: `--time <mp>` (alapérték 60), `--threads <k>`, `--verbose` (CPLEX-napló), `--no-warmstart`,
`--no-skip` (a CPLEX akkor is fusson, ha a Greedy eléri az alsó korlátot – futási idők méréséhez).

A `compare`/`random` CSV oszlopai: `instance, n, greedy, greedy_last, greedy_gapsum, lower_bound, opt, opt_bound,
opt_status, ratio, ratio_vs_lb, binary_tree_ratio, solver, seconds` (vessző elválasztó, pont tizedesjel).

### A dolgozat kísérletsorozata

```bash
# a teljes sorozat (kis inputok CPLEX-szel, szélsőséges esetek, hosszú inputok, modell-összehasonlítás)
experiment --out results
# csak egyes részek; az extreme és a long rész CPLEX nélkül is fut
experiment --suite extreme,long --out results
# gyors próbafutás csökkentett méretekkel
experiment --quick --out results-proba
```

A kimeneti mappába CSV-fájlok kerülnek (`small.csv`, `small_summary.csv`, `nested.csv`, `noisy.csv`,
`noisy_summary.csv`, `search.csv`, `long.csv`, `long_summary.csv`, `models.csv`, `models_summary.csv`), a konzolra
pedig összesítő táblázatok. Minden véletlen input a `--seed` értékből (alapértelmezés: 2026) származik, így a
futás megismételhető: az arányok és optimumok gépfüggetlenek, csak az idők térnek el.
A `results` mappában a dolgozat 5. fejezetének eredményei vannak (CPLEX 22.1.2, alapértelmezett 60 s-os időkorlát),
részenként alkönyvtárakba rendezve (`small`, `extreme`, `long`); a `results-lb` mappa a 6. fejezet számításait tartalmazza.

### Alsó korlát a közelítési arányra (dolgozat, 6. fejezet)

```bash
# kis n: a legrosszabb input keresése (CPLEX)
worst --n 4 --to 9 --time 1800 --csv results-lb/worst_opt.csv
worst --n 4 --to 12 --bound lb --time 900 --csv results-lb/worst_lb.csv
# nagy n: beágyazott konstrukciók (CPLEX nem kell; a 16,7 millió elemű ellenőrzéshez kb. 5 GB memória)
java -Xmx6g -jar target/triangle-scheduling-1.0.0.jar lowerbound --out results-lb
# csak egy szó ellenőrzése a valódi algoritmussal
java -Xmx6g -jar target/triangle-scheduling-1.0.0.jar lowerbound --parts verify --verify BEDDF
```

A `lowerbound` parancs a `powers.csv` (bázisok k-szoros beágyazása a résösszeg-modellben), a `words.csv`
(az A–H bázisokból képzett összes szó 17 millió elemig) és a `verify.csv` (ellenőrzés explicit inputon, a
definíció szerinti Greedyvel) fájlt írja. Fő eredmény: a B∘E∘D∘D∘F szó 16 777 216 elemű inputján a Greedy
(ezerszeres méretek, a legnagyobbhoz +1) és a konstrukció ütemezése alapján **GR/OPT ≥ 1,297195**; a
résösszeg-modellben az F és a H bázis beágyazásai 4/3-hoz tartanak.

## A modellek és a cikkek megfeleltetése

### Greedy (Dürr et al. 2018, 3. definíció)

A munkák méret szerint csökkenő sorrendben érkeznek; mindegyik a legnagyobb résbe kerül (s_j = s_i + p_j), és ha
2p_j > x, a rés utáni munkák 2p_j − x-szel eltolódnak. Két ponton kell dönteni, ezért mindkettő paraméter:

- **Döntetlen-kezelés** (`TieBreak`): Dürr et al. az *első* maximális rést választja; Balogh et al. modellje
  *bármelyiket* választhatja, és a valódi algoritmusban epsilon-perturbációval kényszeríti ki a kívánt választást.
- **Az utolsó rés értelmezése** (`LastGapMode`):
  - `ACTUAL` (alapértelmezés): a makespan max(s_j + p_j), az utolsó rés ennek és az utolsó kezdésnek a különbsége
    (Dürr et al. 1. definíciója). Egy középső résbe szúrt munka miatti eltolás nem feltétlenül növeli a makespant,
    mert egy korábbi, hosszú munka vége is lehet a maximum.
  - `SUM_OF_GAPS`: a makespan a rések összege, az utolsó rés az utolsó munkával együtt tolódik – ez Balogh et al.
    (2) egyenlete. Ebben a modellben az eredmény nem függ a döntetlen-kezeléstől, és mindig ≥ az ütemezés valódi
    makespanje.

Példa: a 8, 3, 2, 2 inputon a Dürr-féle Greedy (első rés) makespanje **8** (optimális), az utolsó rés választásával
**9** – ez az utóbbi a Balogh et al. 2. ábráján látható ütemezés.

### Optimum (`CplexOptimalSolver`)

- `DISJUNCTIVE`: Balogh et al. (4)–(10) rögzített méretekre, párokra szabott big-M értékekkel. A rendezés miatt
  min(p_i, p_j) = p_j, így a (4)–(7) linearizálásra nincs szükség; az azonos méretű munkák sorrendje rögzített
  (szimmetriatörés). Valós méretekre is működik.
- `TIME_INDEXED`: egész méretekre. X_{k,t} = 1, ha egy q_k méretű munka t-ben indul; a feltétel ekvivalens azzal,
  hogy minden q méretre bármely q hosszú időablakban legfeljebb egy, legalább q méretű munka indulhat.
  Az LP-relaxációja erősebb: a 32 elemű sorozatot ~1 s alatt oldja meg, a diszjunktív modell ennek sokszorosa alatt.
- Mindkettő a Greedy ütemezést kapja MIP startként és felső korlátként, alsó korlátként L_max-ot. A kapott
  kezdési időkből a sorrendet olvassuk ki, és abból pontosan újraszámoljuk az ütemezést, így a közölt makespan nem
  tartalmaz numerikus hibát.

### Legrosszabb input keresése (`WorstCaseModel`, Balogh et al. 3. fejezet)

A változók és a (2)–(27) feltételek a cikk jelölését követik (a `.lp` exportban is: `P_i`, `G_i_j`, `I_i_j`,
`MG_i`, `MV_i`, `MI_i`, `S_i`, `A_i_j`, `GR`). Eltérések:

1. **Az (1) kvadratikus feltétel linearizálása.** R · OPT ≤ GR bilineáris, nemkonvex feltétel; a cikk SCIP-et
   használt, a CPLEX viszont nemkonvex kvadratikus feltételeket nem kezel. Mivel a többi feltétel pozitívan
   homogén, a P_n = 1 normálás (14) helyett OPT = C rögzíthető (alapértelmezés C = 1), és max R ⇔ max GR,
   R* = GR*/C. Ez egyetlen MILP, ugyanazzal az optimummal, élesebb big-M értékekkel (L = C ill. 2C).
2. A PI_ij változók és a (4)–(7) linearizálás elhagyható, mert (3) miatt min(P_i, P_j) = P_i.
3. **Érvényes egyenlőtlenségek** (kikapcsolható: `--no-cuts`): a (28) alsó korlát a pontos OPT-modellben is, és
   MG_i ≤ MG_{i−1}. Az optimumot nem változtatják, de az LP-relaxációt sokkal erősebbé teszik. CPLEX 22.1.2-vel
   mérve: n = 8 268 s → 0,5 s, n = 9 900 s alatt nem bizonyított (felső korlát 1,65) → 6,5 s.
4. A `--bound lb` a (28)-as változat (2. táblázat): GR / L_max maximalizálása.

A modell által talált inputot a `worst` parancs egész alakra hozza, majd a modelltől függetlenül újraszámolja a
Greedy értékeit és az optimumot (n ≤ 12-re korlátozás és szétválasztással, fölötte CPLEX-szel).

## Reprodukált eredmények

A `paper` parancs mind a 18 közölt inputon visszaadja a cikkekben szereplő Greedy- és optimum-értékeket
(1–3. táblázat, Dürr et al. 5. ábra, a 32 és 1024 elemű sorozat: 114/96 és 3814/3072). A `recursive --steps 2`
az 1 048 576 elemű sorozatra a közölt 3 994 960-at adja (első rés, perturbálatlan input), az optimum
(3 145 728) pedig explicit ütemezéssel igazolt. A `worst` parancs n = 4…8-ra az 1. táblázat arányait
(9/8, 11/10, 9/8, 9/8, 9/8), `--bound lb` mellett n = 10-re pontosan a 2. táblázat inputját (40, 15, 10, 10, 5, 4×5,
GR/LB = 47/40) találja meg.

## Megfigyelések a cikkekkel kapcsolatban

A futások a következő pontokon adtak a cikkekben közöltektől eltérő eredményt (részletesen: a dolgozat 6. fejezete).

1. **Az 1,27-es alsó korlát javítható.** A cikk 1,27-es értéke (3 994 960 / 3 145 728 ≈ 1,26996) a perturbálatlan
   C∘C∘C∘C inputon, első-rés szabállyal jön ki; perturbálva ugyanez az input 1,278267-et ad. Új bázisokkal és kevert
   beágyazással (`lowerbound` parancs) a bizonyított korlát 1,297195 (B∘E∘D∘D∘F, 16 777 216 munka).
2. **1. táblázat, n = 9: a közölt 11/10 nem a modell optimuma.** A cikk ezt bizonyított optimumként közli
   (SCIP, 8986 s, 0% rés), de a `worst --n 9 --time 1800` CPLEX 22.1.2-vel 6,6 s alatt bizonyította, hogy n = 9-re
   **10/9 ≈ 1,111** az optimum, például a **36, 8, 8, 6, 6, 6, 3, 3, 3** inputon (GR = 40, OPT = 36). Ezt a modelltől
   függetlenül is ellenőriztem: az OPT = 36 korlátozás és szétválasztással bizonyított, a Greedy utolsó-rés
   szabállyal és a résösszeg-modellben is 40-et ad, a méretek ezerszeresével és a legnagyobb +1 perturbációval
   az első-rés Greedy 40 000-et (az optimum legfeljebb 36 001). Ugyanezt az arányt adja a 36, 10, 10, 6, 6, 6, 3, 3, 3
   input is.
3. **2. táblázat, n = 9:** a GR/LB = 32/29 elírás; az input (13, 13, 8, 5, 5, 3, 3, 3, 3) mellett GR = 33, LB = 29,
   tehát 33/29 ≈ 1,138 – a táblázatban szereplő tizedes tört ehhez tartozik.
4. **2. táblázat, n = 12: a közölt 23/20 nem a modell optimuma.** A `worst --n 4 --to 12 --bound lb --time 900`
   CPLEX 22.1.2-vel 114 s alatt bizonyította, hogy n = 12-re a GR/L_max legnagyobb értéke **7/6 ≈ 1,167 > 1,15**,
   például a **36, 15, 8, 8, 5, 5, 3, 3, 3, 3, 3, 3** inputon (résösszeg-Greedy 42, L_max = 36; OPT = 40).
   Ugyanez a futás n = 11-re is bizonyította a közölt 103/88-at.
5. A Greedy két értelmezése (lásd fent) a 8, 3, 2, 2 típusú inputokon eltérő eredményt ad; a cikkek táblázatai a
   `SUM_OF_GAPS` / tetszőleges döntetlen-kezelésű értéket közlik, amely epsilon-perturbációval a Dürr-féle
   algoritmusban is elérhető.

## Tesztek

`mvn test` – 40 teszt: a gyors és a referencia-Greedy egyezése (több ezer véletlen inputon, minden változatban),
a cikkek értékei (és a fenti n = 9-es ellenpélda), a bináris fa arány ≤ 2 esetén az optimalitás (Dürr et al. 1. tétel), a Greedy optimalitása
egymást követő egészeken (4. és 6. állítás), a korlátozás és szétválasztás egyezése a 3. tétellel, az alsó korlátok
érvényessége, valamint a CPLEX-modellek egyezése a pontos megoldóval (ezek CPLEX nélkül kimaradnak).

## Hivatkozások

- C. Dürr, Z. Hanzálek, C. Konrad, Y. Seddik, R. Sitters, Ó. C. Vásquez, G. Woeginger: *The triangle scheduling
  problem.* J. Sched. 21 (2018) 305–312.
- J. Balogh, J. Békési, N. Büki, Gy. Dósa, Zs. Tuza: *Extremal behavior of the Greedy algorithm for a triangle
  scheduling problem.* Computers & Operations Research 169 (2024) 106718.
