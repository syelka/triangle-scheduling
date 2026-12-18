"""Az alsókorlát-fejezet (6.) statisztikái, táblázatai és ábrái.

Használat: python3 analysis_lb.py <lowerbound-mappa> <worst-mappa> <stats.json (bővítendő)> <ábramappa>
A lowerbound-mappa a ``lowerbound`` parancs kimenete (powers.csv, words.csv, verify.csv), a
worst-mappa a ``worst`` parancs CSV-fájljait tartalmazza (worst_opt.csv, worst_lb.csv, worst_opt9.csv).
"""
import csv
import json
import os
import sys
from fractions import Fraction

from fig_common import *

LB, WORST, STATS, FIGS = sys.argv[1:5]


def read(path):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f))


def f(x):
    return float(x) if x not in ("", None) else float("nan")


def thousands(v):
    return f"{int(round(v)):,}".replace(",", " ")


def math_word(w):
    """Szó a dolgozat jelölésével: AEEDD -> A∘E∘E∘D∘D."""
    return "∘".join(w)


def frac(r, maxden=200):
    fr = Fraction(r).limit_denominator(maxden)
    return fr if abs(float(fr) - r) < 1e-9 else None


def fmt_ratio(r, digits=5):
    fr = frac(r)
    s = hu(r, digits)
    return f"{fr.numerator}/{fr.denominator} ≈ {s}" if fr and fr.denominator > 1 and fr.denominator <= 100 else s


data = json.load(open(STATS, encoding="utf-8"))
values, tables = data["values"], data["tables"]

# ----------------------------------------------------------------------------- kis n: worst
PUBLISHED_T1 = {4: (9, 8), 5: (11, 10), 6: (9, 8), 7: (9, 8), 8: (9, 8), 9: (11, 10), 10: (9, 8)}
PUBLISHED_T2 = {4: (9, 8), 5: (11, 10), 6: (9, 8), 7: (9, 8), 8: (9, 8), 9: (33, 29), 10: (47, 40), 11: (103, 88),
                12: (23, 20)}
opt_rows = {}
for name in ["worst_opt.csv", "worst_opt9.csv"]:
    p = os.path.join(WORST, name)
    if os.path.exists(p):
        for r in read(p):
            opt_rows[int(r["n"])] = r
lb_rows = {int(r["n"]): r for r in read(os.path.join(WORST, "worst_lb.csv"))} if os.path.exists(
    os.path.join(WORST, "worst_lb.csv")) else {}
rows = []
for n in sorted(set(opt_rows) | set(lb_rows)):
    o = opt_rows.get(n)
    l = lb_rows.get(n)
    pub1 = PUBLISHED_T1.get(n)
    pub2 = PUBLISHED_T2.get(n)

    def cell(r):
        if r is None:
            return "–", "–"
        ratio = f(r["ratio"])
        status = r["status"]
        val = fmt_ratio(ratio, 4) if status == "OPTIMAL" else hu(ratio, 4) + "*"
        return val, (r["instance_integer"] or r["instance_raw"]).replace("*", "×")

    ov, oi = cell(o)
    lv, li = cell(l)
    rows.append([str(n), f"{pub1[0]}/{pub1[1]}" if pub1 else "–", ov, oi, f"{pub2[0]}/{pub2[1]}" if pub2 else "–", lv])
tables["worst"] = dict(
    number="6.1.", caption="A legrosszabb input keresése kis $n$-re" + (" (*: az időkorlát miatt nem bizonyított optimum)" if any(r["status"] != "OPTIMAL" for r in lb_rows.values()) else ""),
    header=["$n$", "Közölt\n$GR/OPT$", "$GR/OPT$\n(saját futás)", "A talált input", "Közölt\n$GR/L_{max}$",
            "$GR/L_{max}$\n(saját futás)"],
    rows=rows, widths=[6, 12, 16, 36, 13, 17], align=["c", "c", "c", "l", "c", "c"], fontSize=19)
if 9 in opt_rows:
    r9 = opt_rows[9]
    values["worst.9.ratio"] = hu(f(r9["ratio"]), 5)
    values["worst.9.status"] = r9["status"]
    values["worst.9.ub"] = hu(f(r9["ratio_upper_bound"]), 3)
    values["worst.9.seconds"] = thousands(f(r9["seconds"]))
    values["worst.9.instance"] = (r9["instance_integer"] or r9["instance_raw"]).replace("*", "×")
for n, r in lb_rows.items():
    values[f"worst.lb.{n}"] = hu(f(r["ratio"]), 4)
    values[f"worst.lb.{n}.s"] = thousands(f(r["seconds"]))
    values[f"worst.lb.{n}.status"] = r["status"]
    values[f"worst.lb.{n}.instance"] = (r["instance_integer"] or r["instance_raw"]).replace("*", "×")
for n, r in opt_rows.items():
    values[f"worst.opt.{n}.s"] = hu(f(r["seconds"]), 1)
values["worst.lb.max_n"] = max(lb_rows) if lb_rows else "–"

# ----------------------------------------------------------------------------- hatványok
powers = read(os.path.join(LB, "powers.csv"))
pw = {}
for r in powers:
    pw.setdefault(r["base"], {})[int(r["k"])] = r
for b, d in pw.items():
    kmax = max(d)
    values[f"pow.{b}.limit"] = hu(f(d[kmax]["model_ratio"]), 5)
    for k in (1, 2, 3, 4, 5, 10, 20):
        if k in d:
            values[f"pow.{b}.{k}"] = hu(f(d[k]["model_ratio"]), 6)
values["pow.maxk"] = max(pw["C"])
values["pow.C.limit6"] = hu(f(pw["C"][max(pw["C"])]["model_ratio"]), 6)
for b in ("F", "H"):
    # az első k, amelynél 4/3-tól való eltérés 1e-6 alá esik
    ks = [k for k in sorted(pw[b]) if f(pw[b][k]["gap_to_4_3"]) < 1e-6]
    values[f"pow.{b}.k_1e6"] = ks[0] if ks else "–"
    values[f"pow.{b}.n_1e6"] = "$32^{" + str(ks[0]) + "}$" if b == "F" and ks else ("$64^{" + str(ks[0]) + "}$" if ks else "–")

fig, ax = plt.subplots(figsize=(6.0, 3.5))
series = [("C", BLUE, "o", "-"), ("D", ORANGE, "s", "--"), ("G", AQUA, "^", "-."), ("F", VIOLET, "D", ":"),
          ("H", MAGENTA, "v", "-")]
KMAX = 30
for b, c, m, ls in series:
    ks = [k for k in sorted(pw[b]) if k <= KMAX]
    ax.plot(ks, [f(pw[b][k]["model_ratio"]) for k in ks], color=c, marker=m, linestyle=ls, linewidth=1.8,
            markersize=4.5, markevery=2, label=f"{b} ($m$ = {pw[b][1]['m']})")
ax.axhline(4 / 3, color=MUTED, linewidth=0.9, linestyle=(0, (4, 3)))
ax.text(KMAX, 4 / 3 + 0.003, "4/3", ha="right", va="bottom", fontsize=9.5, color=INK)
ax.axhline(1.27, color=MUTED, linewidth=0.9, linestyle=(0, (1, 2)))
ax.text(KMAX, 1.27 - 0.004, "1,27 (közölt alsó korlát)", ha="right", va="top", fontsize=9, color=INK)
ax.set_xlabel("a beágyazás mélysége ($k$)")
ax.set_ylabel("$GR/OPT$ a résösszeg-modellben")
ax.yaxis.set_major_formatter(comma_formatter(2))
ax.set_xlim(0.5, KMAX + 0.5)
ax.set_ylim(1.08, 1.35)
ax.grid(axis="y")
ax.legend(loc="lower right", fontsize=9, ncol=1)
fig.savefig(os.path.join(FIGS, "fig_6_1_hatvanyok.png"))
plt.close(fig)

# bázistáblázat
BASE_NOTE = {"A": "[@balogh]", "B": "[@balogh]", "C": "[@balogh]", "D": "keresés C-ből", "E": "keresés C-ből",
             "F": "keresés C-ből", "G": "keresés", "H": "keresés"}
rows = []
for b in ["A", "B", "C", "D", "E", "F", "G", "H"]:
    d = pw[b]
    kmax = max(d)
    rows.append([b, d[1]["m"], BASE_NOTE[b], hu(f(d[1]["model_ratio"]), 4), hu(f(d[2]["model_ratio"]), 4),
                 hu(f(d[4]["model_ratio"]), 4), hu(f(d[10]["model_ratio"]), 4), hu(f(d[kmax]["model_ratio"]), 6)])
tables["bases"] = dict(
    number="6.2.", caption=f"A tömör bázisok $k$-szoros beágyazásán a résösszeg-modell aránya ($k$ = {max(pw['C'])}: "
    "gyakorlatilag a határérték)",
    header=["Bázis", "$m$", "Eredet", "$k$ = 1", "$k$ = 2", "$k$ = 4", "$k$ = 10", f"$k$ = {max(pw['C'])}"],
    rows=rows, widths=[8, 6, 20, 12, 12, 12, 12, 16], align=["c", "c", "l", "r", "r", "r", "r", "r"], fontSize=19)

# ----------------------------------------------------------------------------- szavak
words = read(os.path.join(LB, "words.csv"))
values["words.count"] = thousands(len(words))
values["words.best"] = math_word(words[0]["word"])
values["words.best_n"] = thousands(int(words[0]["n"]))
values["words.best_ratio"] = hu(f(words[0]["model_ratio"]), 6)

# ----------------------------------------------------------------------------- ellenőrzés
ver = {r["word"]: r for r in read(os.path.join(LB, "verify.csv"))}
sel = ["CC", "CCC", "CCCC", "DD", "DDD", "CEDD", "CCCD", "AEEDD", "BEDDF"]
rows = []
for w in sel:
    r = ver[w]
    gs = f(r["gapsum_ratio"])
    rows.append([math_word(w), thousands(int(r["n"])), hu(f(r["model_ratio"]), 6), hu(f(r["first_ratio"]), 6),
                 hu(f(r["last_ratio"]), 6) if f(r["last_ratio"]) == f(r["last_ratio"]) else "–",
                 hu(f(r["proven_ratio"]), 6)])
tables["verify"] = dict(
    number="6.3.", caption="A valódi algoritmus explicit inputokon: a modell értéke és a definíció szerinti Greedy aránya "
    "perturbálatlan és perturbált méretekkel",
    header=["Szó", "$n$", "Résösszeg-\nmodell", "Greedy,\nelső rés", "Greedy,\nutolsó rés",
            "Greedy, perturbált\n(bizonyított korlát)"],
    rows=rows, widths=[16, 15, 15, 15, 15, 24], align=["l", "r", "r", "r", "r", "r"], fontSize=19)
for w, r in ver.items():
    values[f"ver.{w}.proven"] = hu(f(r["proven_ratio"]), 6)
    values[f"ver.{w}.first"] = hu(f(r["first_ratio"]), 6)
    values[f"ver.{w}.model"] = hu(f(r["model_ratio"]), 6)
    values[f"ver.{w}.n"] = thousands(int(r["n"]))
    values[f"ver.{w}.seconds"] = hu(f(r["seconds"]), 0)
best = max(ver.values(), key=lambda r: f(r["proven_ratio"]))
values["ver.best_word"] = math_word(best["word"])
values["ver.best_n"] = thousands(int(best["n"]))
values["ver.best"] = hu(f(best["proven_ratio"]), 6)
values["ver.best4"] = hu(int(f(best["proven_ratio"]) * 10000) / 10000, 4)  # lefelé kerekítve
values["ver.best_greedy"] = thousands(f(best["perturbed_greedy"]))
values["ver.best_upper"] = thousands(f(best["perturbed_upper"]))
values["ver.best_seconds"] = hu(f(best["seconds"]), 0)
reached = [w for w, r in ver.items() if abs(f(r["proven_ratio"]) - f(r["model_ratio"])) < 1e-4]
missed = [w for w in ver if w not in reached]
values["ver.missed"] = ", ".join(math_word(w) for w in missed[:-1]) + (" és " if len(missed) > 1 else "") + math_word(missed[-1]) if missed else "–"
values["ver.count"] = len(ver)
values["ver.reached"] = len(reached)

# 6.2. ábra: bizonyított alsó korlát az elemszám függvényében
fig, ax = plt.subplots(figsize=(6.0, 3.3))
pts_c = [(int(ver[w]["n"]), f(ver[w]["proven_ratio"])) for w in ["C", "CC", "CCC", "CCCC"]]
pts_m = [(int(ver[w]["n"]), f(ver[w]["proven_ratio"])) for w in ["CE", "CED", "CEDD", "AEEDD", "BEDDF"]]
ax.plot([p[0] for p in pts_c], [p[1] for p in pts_c], color=BLUE, marker="o", linewidth=1.8, markersize=6,
        label=r"C beágyazásai (C, $\mathrm{C}\circ\mathrm{C}$, …)")
ax.plot([p[0] for p in pts_m], [p[1] for p in pts_m], color=ORANGE, marker="D", linestyle="--", linewidth=1.8,
        markersize=6, label=r"kevert szavak ($\mathrm{C}\circ\mathrm{E}$, …, $\mathrm{B}\circ\mathrm{E}\circ\mathrm{D}\circ\mathrm{D}\circ\mathrm{F}$)")
ax.scatter([9], [42 / 40], color=MUTED, marker="s", s=30, zorder=3)
ax.annotate("1,05 [Dürr et al.]", (9, 42 / 40), textcoords="offset points", xytext=(6, -4), fontsize=9, color=INK)
ax.scatter([1048576], [3994960 / 3145728], color=MUTED, marker="s", s=30, zorder=3)
ax.annotate("1,27 [Balogh et al.]", (1048576, 3994960 / 3145728), textcoords="offset points", xytext=(-8, -13),
            ha="right", fontsize=9, color=INK)
ax.set_xscale("log")
ax.set_xlabel("a munkák száma ($n$, logaritmikus skála)")
ax.set_ylabel("bizonyított $GR/OPT$")
ax.yaxis.set_major_formatter(comma_formatter(2))
ax.grid(axis="y")
ax.legend(loc="upper left", fontsize=9)
fig.savefig(os.path.join(FIGS, "fig_6_2_bizonyitott.png"))
plt.close(fig)

json.dump(data, open(STATS, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("alsó korlát:", len([k for k in values if k.startswith(("worst", "pow", "words", "ver"))]), "érték")
