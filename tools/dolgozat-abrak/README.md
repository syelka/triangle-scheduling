# A dolgozat ábráinak előállítása

Python 3 + matplotlib szükséges.

```bash
# ütemezési ábrák (1. és 2. fejezet)
python3 fig_schedules.py <ábramappa>

# az 5. fejezet statisztikái, táblázatai és ábrái az experiment parancs kimenetéből;
# a <results> mappában az extreme/, long/ és small/ almappák legyenek
# (pl. experiment --suite extreme --out results/extreme, ... --suite long --out results/long,
#  ... --suite small,models --out results/small)
python3 analysis.py <results> <projektmappa> stats.json <ábramappa>
```

A `stats.json` tartalmazza a dolgozat szövegében és táblázataiban szereplő összes számot.

```bash
# a 6. fejezet (alsó korlát) számai, táblázatai és ábrái; a stats.json-t bővíti
python3 analysis_lb.py <lowerbound-kimenet> <worst-kimenet> stats.json <ábramappa>
```
