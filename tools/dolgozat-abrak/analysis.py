"""A kísérletek CSV-fájljaiból a dolgozat statisztikái (stats.json), táblázatai és ábrái.

Használat: python3 analysis.py <results-mappa> <projekt-mappa> <kimeneti stats.json> <ábramappa>
A results-mappa alatt: extreme/, long/, small/ (az experiment parancs kimenetei).
"""
import csv
import json
import math
import os
import re
import sys
from collections import defaultdict

from fig_common import *

RES, PROJECT, OUT_JSON, FIGS = sys.argv[1:5]


def read(path):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f))


def f(x):
    return float(x) if x not in ("", None) else float("nan")


def num(x, d=2):
    return hu(x, d)


def pct(x, d=1):
    return hu(100 * x, d)


def math_label(lab):
    """A beágyazott sorozat címkéje az ábrákon, pl. C∘C (a ∘ jel a mathtextből)."""
    return "$" + r"\circ".join(r"\mathrm{" + c + "}" for c in lab) + "$"


def thousands(v):
    return f"{int(round(v)):,}".replace(",", "\u00a0")


values = {}
tables = {}

FAMILY_HU = {"UNIFORM": "egyenletes", "LOG_UNIFORM": "log-egyenletes", "GIANT": "óriás",
             "NARROW": "szűk tartomány", "CONSECUTIVE": "egymást követő"}
GENERAL = ["UNIFORM", "LOG_UNIFORM", "GIANT"]
GOOD = ["NARROW", "CONSECUTIVE"]

# ----------------------------------------------------------------------------- kód
java = [os.path.join(dp, fn) for dp, _, fns in os.walk(os.path.join(PROJECT, "src/main/java")) for fn in fns
        if fn.endswith(".java")]
tests = [os.path.join(dp, fn) for dp, _, fns in os.walk(os.path.join(PROJECT, "src/test/java")) for fn in fns
         if fn.endswith(".java")]
values["code.classes"] = len(java)
values["code.lines"] = thousands(round(sum(sum(1 for _ in open(p, encoding="utf-8")) for p in java), -2))
values["code.tests"] = sum(open(p, encoding="utf-8").read().count("@Test") for p in tests)

# ----------------------------------------------------------------------------- kis inputok
small_dir = os.path.join(RES, "small")
have_small = os.path.exists(os.path.join(small_dir, "small_summary.csv")) and len(read(os.path.join(small_dir, "small_summary.csv"))) >= 30
if have_small:
    summ = read(os.path.join(small_dir, "small_summary.csv"))
    rows_all = read(os.path.join(small_dir, "small.csv"))
    ns = sorted({int(r["n"]) for r in summ})
    gen_total = gen_opt = 0
    gen_max = 1.0
    unproven_total = 0
    solver_calls = 0
    per_family = defaultdict(dict)
    for r in summ:
        fam, n = r["family"], int(r["n"])
        per_family[fam][n] = r
        unproven_total += int(r["unproven"])
        solver_calls += int(r["solved"]) + int(r["unproven"])
        if fam in GENERAL:
            proven = int(r["certified_by_bound"]) + int(r["solved"])
            gen_total += proven
            gen_opt += int(r["greedy_optimal"])
            gen_max = max(gen_max, f(r["max_ratio"]))
    values["small.count"] = int(summ[0]["count"])
    values["small.ns"] = ", ".join(map(str, ns))
    values["small.total"] = thousands(sum(int(r["count"]) for r in summ))
    values["small.general_total"] = thousands(gen_total)
    values["small.general_optimal"] = thousands(gen_opt)
    values["small.general_nonopt"] = thousands(gen_total - gen_opt)
    values["small.general_optimal_pct"] = pct(gen_opt / gen_total, 2)
    values["small.general_max_ratio_pct"] = hu(100 * (gen_max - 1), 1)
    values["small.general_max_ratio"] = num(gen_max, 4)
    values["small.unproven"] = unproven_total
    values["small.solver_calls"] = thousands(solver_calls)
    by_bound = sum(int(r["certified_by_bound"]) for r in summ)
    values["small.by_bound_pct"] = pct(by_bound / sum(int(r["count"]) for r in summ), 1)
    # családonkénti összesítés
    for fam in GENERAL + GOOD:
        tot = sum(int(per_family[fam][n]["certified_by_bound"]) + int(per_family[fam][n]["solved"]) for n in ns)
        opt = sum(int(per_family[fam][n]["greedy_optimal"]) for n in ns)
        values[f"small.{fam}.nonopt"] = tot - opt
        values[f"small.{fam}.nonopt_pct"] = pct((tot - opt) / tot, 2)
        values[f"small.{fam}.max_ratio"] = num(max(f(per_family[fam][n]["max_ratio"]) for n in ns), 4)
        values[f"small.{fam}.solver_calls"] = sum(int(per_family[fam][n]["solved"]) + int(per_family[fam][n]["unproven"]) for n in ns)
    values["small.last_differs"] = sum(int(r["last_differs"]) for r in summ)
    # a legrosszabb általános input
    worst = max((r for r in rows_all if r["family"] in GENERAL and r["status"] != "UNPROVEN"), key=lambda r: f(r["ratio"]))
    values["small.worst_instance"] = worst["instance"].replace("*", "×")
    values["small.worst_greedy"] = int(f(worst["greedy"]))
    values["small.worst_opt"] = int(f(worst["opt"]))
    values["small.worst_family"] = FAMILY_HU[worst["family"]]
    values["small.worst_n"] = worst["n"]
    # a nem optimális esetekben a Greedy - OPT különbség
    diffs = [f(r["greedy"]) - f(r["opt"]) for r in rows_all if r["status"] != "UNPROVEN" and f(r["greedy"]) > f(r["opt"])]
    values["small.nonopt_mean_diff"] = num(sum(diffs) / len(diffs), 2) if diffs else "–"
    values["small.nonopt_diff1_pct"] = pct(sum(1 for d in diffs if d <= 1) / len(diffs), 0) if diffs else "–"
    # bináris fa arány
    bt = [r for r in rows_all if r["status"] != "UNPROVEN"]
    le2 = [r for r in bt if f(r["binary_tree_ratio"]) <= 2]
    values["small.bt_le2_pct"] = pct(len(le2) / len(bt), 1)
    nonopt = [r for r in bt if f(r["greedy"]) > f(r["opt"])]
    values["small.nonopt_bt_min"] = num(min(f(r["binary_tree_ratio"]) for r in nonopt), 2) if nonopt else "–"
    # Greedy-idő kis inputokon
    values["small.greedy_micros"] = num(sum(f(r["mean_greedy_micros"]) for r in summ) / len(summ), 1)
    # megoldó ideje
    secs = [f(r["solver_seconds"]) for r in rows_all if r["solver_seconds"] not in ("", None)]
    values["small.solver_mean_s"] = num(sum(secs) / len(secs), 1) if secs else "–"
    values["small.solver_max_s"] = num(max(secs), 1) if secs else "–"

    rows = []
    for fam in GENERAL:
        for n in ns:
            r = per_family[fam][n]
            proven = int(r["certified_by_bound"]) + int(r["solved"])
            nonopt_n = proven - int(r["greedy_optimal"])
            rows.append([FAMILY_HU[fam] if n == ns[0] else "", str(n), r["certified_by_bound"], r["solved"],
                         r["unproven"], str(nonopt_n), num(f(r["mean_ratio"]), 5), num(f(r["max_ratio"]), 4)])
    for fam in GOOD:
        tot = sum(int(per_family[fam][n]["count"]) for n in ns)
        bb = sum(int(per_family[fam][n]["certified_by_bound"]) for n in ns)
        sv = sum(int(per_family[fam][n]["solved"]) for n in ns)
        un = sum(int(per_family[fam][n]["unproven"]) for n in ns)
        no = sum(int(per_family[fam][n]["certified_by_bound"]) + int(per_family[fam][n]["solved"])
                 - int(per_family[fam][n]["greedy_optimal"]) for n in ns)
        mx = max(f(per_family[fam][n]["max_ratio"]) for n in ns)
        rows.append([FAMILY_HU[fam], f"{ns[0]}–{ns[-1]}", str(bb), str(sv), str(un), str(no), num(1.0, 5), num(mx, 4)])
    tables["small"] = dict(
        number="5.2.", caption=f"A Greedy kis véletlen inputokon (családonként és $n$-enként {values['small.count']} input; "
        "a két utolsó sor az összes $n$ összesítése)",
        header=["Család", "$n$", "Optimális\n($GR = L_{max}$)", "Megoldó\nbizonyította", "Nem\nbizonyított",
                "Greedy nem\noptimális", "Átlagos\n$GR/OPT$", "Legnagyobb\n$GR/OPT$"],
        rows=rows, widths=[17, 8, 13, 13, 11, 12, 13, 13], align=["l", "c", "r", "r", "r", "r", "r", "r"], fontSize=19)

    # 5.1. ábra: a nem optimális esetek aránya
    fig, ax = plt.subplots(figsize=(6.0, 3.1))
    styles = {"UNIFORM": (BLUE, "o", "-"), "LOG_UNIFORM": (ORANGE, "s", "--"), "GIANT": (AQUA, "^", "-.")}
    for fam in GENERAL:
        ys = []
        for n in ns:
            r = per_family[fam][n]
            proven = int(r["certified_by_bound"]) + int(r["solved"])
            ys.append(100 * (proven - int(r["greedy_optimal"])) / proven)
        c, m, ls = styles[fam]
        ax.plot(ns, ys, color=c, marker=m, linestyle=ls, linewidth=2, markersize=6, label=FAMILY_HU[fam])
    ax.set_xticks(ns)
    ax.set_xlabel("a munkák száma ($n$)")
    ax.set_ylabel("a Greedy nem optimális (%)")
    ax.yaxis.set_major_formatter(comma_formatter(0 if max(ax.get_ylim()) > 5 else 1))
    ax.grid(axis="y")
    ax.set_ylim(bottom=0)
    ax.legend(loc="upper left")
    fig.savefig(os.path.join(FIGS, "fig_5_1_kis.png"))
    plt.close(fig)

# ----------------------------------------------------------------------------- beágyazott esetek
nested = read(os.path.join(RES, "extreme", "nested.csv"))
assert all(r["opt_verified"] == "true" for r in nested)
values["nested.count"] = len(nested)
values["nested.max_n"] = thousands(max(int(r["n"]) for r in nested))
rf = [f(r["ratio_first"]) for r in nested]
re_ = [f(r["eps_ratio"]) for r in nested]
big = [r for r in nested if int(r["n"]) >= 64]
values["nested.min_pct"] = hu(100 * (min(f(r["ratio_first"]) for r in big) - 1), 0)
values["nested.max_pct"] = hu(100 * (max(f(r["eps_ratio"]) for r in nested) - 1), 0)
best = max(nested, key=lambda r: f(r["eps_ratio"]))
values["nested.best_label"] = best["label"]
values["nested.best_n"] = thousands(int(best["n"]))
values["nested.best_eps_ratio"] = num(f(best["eps_ratio"]), 4)
values["nested.best_first_ratio"] = num(f(best["ratio_first"]), 4)
bestfirst = max(nested, key=lambda r: f(r["ratio_first"]))
values["nested.bestfirst_label"] = bestfirst["label"]
values["nested.bestfirst_ratio"] = num(f(bestfirst["ratio_first"]), 4)
by = {r["label"]: r for r in nested}
for lab in ["A", "B", "C", "CC", "ACC", "AC", "BC", "ABC"]:
    if lab in by:
        values[f"nested.{lab}.first"] = num(f(by[lab]["ratio_first"]), 4)
        values[f"nested.{lab}.eps"] = num(f(by[lab]["eps_ratio"]), 4)
        values[f"nested.{lab}.ms"] = num(f(by[lab]["greedy_millis"]), 2)
sel = ["A", "B", "C", "AA", "AC", "BC", "CC", "ABC", "ACC", "AAAAAA"]
rows = []
for lab in sel:
    if lab not in by:
        continue
    r = by[lab]
    rows.append([lab if len(lab) == 1 else "∘".join(lab), thousands(int(r["n"])), thousands(f(r["opt"])),
                 thousands(f(r["greedy_first"])), num(f(r["ratio_first"]), 4), num(f(r["ratio_last"]), 4),
                 num(f(r["ratio_gapsum"]), 4), num(f(r["eps_ratio"]), 4)])
tables["nested"] = dict(
    number="5.3.", caption="Beágyazott rossz inputok: a Greedy és az optimum aránya a három változatban",
    header=["Sorozat", "$n$", "OPT", "GR", "$GR/OPT$\nelső rés", "$GR/OPT$\nutolsó rés", "$GR/OPT$\nrésösszeg",
            "$GR/OPT$\nmegváltoztatott\nméretekkel"],
    rows=rows, widths=[20, 8, 10, 10, 12, 12, 12, 16], align=["l", "r", "r", "r", "r", "r", "r", "r"], fontSize=19)

fig, ax = plt.subplots(figsize=(6.0, 3.4))
xs = [int(r["n"]) for r in nested]
ax.scatter(xs, rf, s=26, color=BLUE, marker="o", label="definíció szerinti Greedy (első rés)", zorder=3,
           edgecolors="white", linewidths=0.8)
ax.scatter(xs, re_, s=30, color=ORANGE, marker="D", label="megváltoztatott méretekkel", zorder=3,
           edgecolors="white", linewidths=0.8)
ax.set_xscale("log", base=2)
ax.set_xticks([4, 16, 64, 256, 1024, 4096])
ax.set_xticklabels(["4", "16", "64", "256", "1024", "4096"])
ax.set_xlabel("a munkák száma ($n$, logaritmikus skála)")
ax.set_ylabel("$GR/OPT$")
ax.yaxis.set_major_formatter(comma_formatter(2))
ax.grid(axis="y")
for lab in ["C", "CC", "ACC"]:
    r = by[lab]
    ax.annotate(math_label(lab), (int(r["n"]), f(r["eps_ratio"])), textcoords="offset points",
                xytext=(0, 9), ha="center", fontsize=9, color=INK)
ax.set_ylim(0.98, 1.28)
ax.legend(loc="lower right")
fig.savefig(os.path.join(FIGS, "fig_5_2_beagyazott.png"))
plt.close(fig)

# ----------------------------------------------------------------------------- zajos esetek
noisy = read(os.path.join(RES, "extreme", "noisy_summary.csv"))
labels = []
for r in noisy:
    if r["label"] not in labels:
        labels.append(r["label"])
fig, ax = plt.subplots(figsize=(6.0, 3.4))
pal = [BLUE, ORANGE, AQUA, VIOLET, MAGENTA]
marks = ["o", "s", "^", "D", "v"]
lss = ["-", "--", "-.", ":", "-"]
for i, lab in enumerate(labels):
    pts = [(f(r["noise"]), f(r["mean_ratio_lower"])) for r in noisy if r["label"] == lab]
    n_lab = [r["n"] for r in noisy if r["label"] == lab][0]
    ax.plot([100 * p[0] for p in pts], [p[1] for p in pts], color=pal[i], marker=marks[i], linestyle=lss[i],
            linewidth=2, markersize=6, label=f"{math_label(lab)} ($n$ = {n_lab})")
ax.set_xscale("log")
ax.set_xticks([0.01, 0.1, 1, 3, 10, 30])
ax.set_xticklabels(["0,01", "0,1", "1", "3", "10", "30"])
ax.set_xlabel("a zaj legnagyobb mértéke (%, logaritmikus skála)")
ax.set_ylabel("$GR/OPT$ (átlagos alsó becslés)")
ax.yaxis.set_major_formatter(comma_formatter(2))
ax.grid(axis="y")
ax.legend(loc="lower left", fontsize=9)
fig.savefig(os.path.join(FIGS, "fig_5_3_zajos.png"))
plt.close(fig)
nz = {(r["label"], f(r["noise"])): r for r in noisy}
for lab in labels:
    for d in [0.01, 0.03, 0.1, 0.3]:
        if (lab, d) in nz:
            key = str(d).replace(".", "_")
            values[f"noisy.{lab}.{key}.lower"] = num(f(nz[(lab, d)]["mean_ratio_lower"]), 3)
            values[f"noisy.{lab}.{key}.upper"] = num(f(nz[(lab, d)]["mean_ratio_upper"]), 3)
            values[f"noisy.{lab}.{key}.max"] = num(f(nz[(lab, d)]["max_ratio_upper"]), 3)
values["noisy.count"] = noisy[0]["count"]
gapmax = max(f(r["mean_ratio_upper"]) - f(r["mean_ratio_lower"]) for r in noisy if f(r["noise"]) <= 0.01)
values["noisy.gap_small_noise"] = hu(gapmax, 4)

# ----------------------------------------------------------------------------- keresett esetek
search = read(os.path.join(RES, "extreme", "search.csv"))
assert all(r["verified"] == "true" for r in search)
rows = []
for n in sorted({int(r["n"]) for r in search}):
    rs = [r for r in search if int(r["n"]) == n]
    bestr = max(rs, key=lambda r: f(r["ratio"]))
    mean = sum(f(r["ratio"]) for r in rs) / len(rs)
    secs = sum(f(r["seconds"]) for r in rs)
    rows.append([str(n), str(len(rs)), bestr["instance"].replace("*", "×"), str(int(f(bestr["greedy"]))),
                 str(int(f(bestr["opt"]))), num(f(bestr["ratio"]), 4), num(mean, 4), num(secs, 1)])
    values[f"search.{n}.best"] = num(f(bestr["ratio"]), 4)
    values[f"search.{n}.instance"] = bestr["instance"].replace("*", "×")
values["search.restarts"] = len([r for r in search if int(r["n"]) == int(search[0]["n"])])
values["search.evals"] = thousands(int(search[0]["evaluations"]))
tables["search"] = dict(
    number="5.4.", caption="Hegymászó kereséssel talált rossz inputok (a definíció szerinti Greedy)",
    header=["$n$", "Indítás", "A legrosszabb talált input", "GR", "OPT", "$GR/OPT$", "Az indítások\nátlaga",
            "Idő\n(s)"],
    rows=rows, widths=[6, 9, 33, 8, 8, 12, 13, 9], align=["c", "c", "l", "r", "r", "r", "r", "r"], fontSize=19)

# ----------------------------------------------------------------------------- hosszú inputok
longs = read(os.path.join(RES, "long", "long_summary.csv"))
LONG_HU = {"UNIFORM_100": "egyenletes, [1, 100]", "UNIFORM_1E6": "egyenletes, [1, 10^6]",
           "LOG_UNIFORM_1E6": "log-egyenletes, [1, 10^6]", "NARROW_1E6": "szűk, [5·10^5, 10^6]",
           "CONSECUTIVE": "egymást követő"}
long_ns = sorted({int(r["n"]) for r in longs})
fams = []
for r in longs:
    if r["family"] not in fams:
        fams.append(r["family"])
tot = sum(int(r["count"]) for r in longs)
cert = sum(int(r["certified_optimal"]) for r in longs)
values["long.count"] = tot
values["long.certified_pct"] = pct(cert / tot, 0)
values["long.max_gap_pct"] = hu(100 * (max(f(r["max_ratio_upper"]) for r in longs) - 1), 1)
values["long.counts"] = ", ".join(str(int(r["count"])) for r in longs if r["family"] == fams[0])
mill = [f(r["mean_greedy_millis"]) for r in longs if int(r["n"]) == 1_000_000]
values["long.million_seconds"] = hu(min(mill) / 1000, 1) + "–" + hu(max(mill) / 1000, 1)
values["long.last_differs"] = sum(int(r["last_differs"]) for r in longs)
lg = {(r["family"], int(r["n"])): r for r in longs}


def fmt_n(n):
    return {100: "100", 1000: "10^3", 10000: "10^4", 100000: "10^5", 1000000: "10^6"}[n]


rows = []
for fam in fams:
    row = [LONG_HU[fam].replace("10^6", "$10^6$").replace("5·10^5", "$5 · 10^5$")]
    for n in long_ns:
        r = lg[(fam, n)]
        cp = f(r["certified_percent"])
        mx = f(r["max_ratio_upper"])
        row.append(f"{hu(cp, 0)}%\n{hu(mx, 5)}" if mx > 1 else f"{hu(cp, 0)}%\n1")
    rows.append(row)
tables["long"] = dict(
    number="5.5.", caption="Hosszú véletlen inputok: a bizonyítottan optimális esetek aránya ($GR = L_{max}$) és a "
    "$GR/L_{max}$ hányados legnagyobb értéke",
    header=["Család"] + [f"$n$ = ${fmt_n(n)}$" if n > 100 else "$n$ = 100" for n in long_ns],
    rows=rows, widths=[30, 14, 14, 14, 14, 14], align=["l", "c", "c", "c", "c", "c"], fontSize=19)
for fam in fams:
    for n in long_ns:
        values[f"long.{fam}.{n}.cert"] = hu(f(lg[(fam, n)]["certified_percent"]), 0)
        values[f"long.{fam}.{n}.max"] = hu(f(lg[(fam, n)]["max_ratio_upper"]), 5)

# futási idő
meanms = {n: sum(f(lg[(fam, n)]["mean_greedy_millis"]) for fam in fams) / len(fams) for n in long_ns}
refms = {n: sum(f(lg[(fam, n)]["mean_reference_millis"]) for fam in fams) / len(fams) for n in long_ns
         if not math.isnan(f(lg[(fams[0], n)]["mean_reference_millis"]))}
for n in long_ns:
    values[f"time.fast.{n}"] = hu(meanms[n], 2 if meanms[n] < 10 else (1 if meanms[n] < 100 else 0))
for n in refms:
    values[f"time.ref.{n}"] = hu(refms[n], 2 if refms[n] < 10 else (1 if refms[n] < 100 else 0))
nmax_ref = max(refms)
values["time.speedup"] = hu(refms[nmax_ref] / meanms[nmax_ref], 0)
values["time.ref_million_est_h"] = hu(refms[nmax_ref] * (1_000_000 / nmax_ref) ** 2 / 1000 / 3600, 0)
fig, ax = plt.subplots(figsize=(6.0, 3.4))
ax.plot(long_ns, [meanms[n] for n in long_ns], color=BLUE, marker="o", linewidth=2, markersize=6,
        label="gyors megvalósítás, $O(n \\log n)$")
rn = sorted(refms)
ax.plot(rn, [refms[n] for n in rn], color=ORANGE, marker="s", linestyle="--", linewidth=2, markersize=6,
        label="definíciót követő megvalósítás, $O(n^2)$")
ax.set_xscale("log")
ax.set_yscale("log")
ax.set_xlabel("a munkák száma ($n$)")
ax.set_ylabel("futási idő (ms)")
ax.grid(which="major")
ax.set_xticks(long_ns)
ax.set_xticklabels(["$10^2$", "$10^3$", "$10^4$", "$10^5$", "$10^6$"])
ax.yaxis.set_major_formatter(FuncFormatter(lambda v, _p: hu(v, 2) if v < 1 else f"{v:,.0f}".replace(",", "\u00a0")))
ax.legend(loc="lower right")
fig.savefig(os.path.join(FIGS, "fig_5_4_ido.png"))
plt.close(fig)

# ----------------------------------------------------------------------------- modellek
models_path = os.path.join(RES, "small", "models_summary.csv")
if os.path.exists(models_path):
    ms = read(models_path)
    rows = []
    mns = sorted({int(r["n"]) for r in ms})
    for n in mns:
        ti = [r for r in ms if int(r["n"]) == n and "időindexelt" in r["solver"]][0]
        dj = [r for r in ms if int(r["n"]) == n and "diszjunktív" in r["solver"]][0]
        rows.append([str(n), ti["count"],
                     thousands(f(ti["mean_variables"])), thousands(f(ti["mean_constraints"])),
                     f"{ti['proven']}/{ti['count']}", "[[" + hu(f(ti["mean_seconds"]), 2) + "]]",
                     thousands(f(dj["mean_variables"])), thousands(f(dj["mean_constraints"])),
                     f"{dj['proven']}/{dj['count']}", "[[" + hu(f(dj["mean_seconds"]), 2) + "]]"])
        values[f"models.{n}.ti_vars"] = thousands(f(ti["mean_variables"]))
        values[f"models.{n}.dj_vars"] = thousands(f(dj["mean_variables"]))
        values[f"models.{n}.ti_s"] = hu(f(ti["mean_seconds"]), 2)
        values[f"models.{n}.dj_s"] = hu(f(dj["mean_seconds"]), 2)
    values["models.count"] = ms[0]["count"]
    values["models.ns"] = ", ".join(map(str, mns))
    tables["models"] = dict(
        number="5.6.", caption="A két MILP-modell mérete és megoldási ideje (átlagok, nem triviális egyenletes inputokon)",
        header=["$n$", "db", "Időind.:\nváltozó", "Időind.:\nfeltétel", "Időind.:\nbizonyított", "Időind.:\nidő (s)",
                "Diszj.:\nváltozó", "Diszj.:\nfeltétel", "Diszj.:\nbizonyított", "Diszj.:\nidő (s)"],
        rows=rows, widths=[5, 5, 10, 10, 12, 10, 10, 10, 12, 10], align=["c"] * 10, fontSize=18)

json.dump({"values": values, "tables": tables}, open(OUT_JSON, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(len(values), "érték,", len(tables), "táblázat; kis inputok:", have_small)
