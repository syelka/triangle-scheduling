"""Ütemezési ábrák: a munkák háromszögként (bal oldal = kezdési idő, jobb felső csúcs = s + p)."""
import sys
from fig_common import *
from matplotlib.patches import Polygon

OUT = sys.argv[1]


def draw_schedule(ax, jobs, makespan, title=None, highlight=(), xmax=None, label_min=1.6, tick_step=None,
                  show_cmax=True):
    top = max(p for p, _ in jobs)
    xmax = xmax or makespan
    for idx, (p, s) in enumerate(jobs):
        color = ORANGE if idx in highlight else BLUE
        tri = [(s, 0), (s, p), (s + p, p)]
        ax.add_patch(Polygon(tri, closed=True, facecolor=color, alpha=0.16, edgecolor="none", zorder=2))
        ax.add_patch(Polygon(tri, closed=True, facecolor="none", edgecolor=color, linewidth=1.3, zorder=3,
                             joinstyle="round"))
        if p >= label_min:
            ax.text(s + p * 0.30, p * 0.70, f"{p:g}", ha="center", va="center", fontsize=9.5, color=INK, zorder=4)
    if show_cmax:
        ax.axvline(makespan, color=MUTED, linewidth=0.9, linestyle=(0, (4, 3)), zorder=1)
        ax.text(makespan - 0.012 * xmax, top * 1.05, f"$C_{{\\max}}$ = {makespan:g}", ha="right", va="bottom",
                fontsize=9.5, color=INK)
    ax.set_xlim(-0.02 * xmax, xmax * 1.04)
    ax.set_ylim(0, top * 1.22)
    ax.set_yticks([])
    ax.spines["left"].set_visible(False)
    step = tick_step or (1 if xmax <= 12 else (2 if xmax <= 24 else 4))
    ax.set_xticks(range(0, int(xmax) + 1, step))
    ax.set_aspect("equal", adjustable="box")
    if title:
        ax.set_title(title, loc="left", fontsize=10.5, color=INK, pad=6)


def save(fig, name):
    fig.savefig(f"{OUT}/{name}.png")
    plt.close(fig)


fig, ax = plt.subplots(figsize=(4.2, 3.9))
draw_schedule(ax, [(8, 0), (2, 2), (3, 4), (2, 6)], 8)
ax.set_xlabel("idő")
save(fig, "fig_1_1_pelda")

fig, axes = plt.subplots(1, 3, figsize=(6.3, 2.6), sharey=True)
cases = [
    ("a) a rés a beszúrás előtt", [(10, 0), (7, 10)], (), [(0, 10, "$x$")], None),
    ("b) $2p_j \\leq x$", [(10, 0), (4, 4), (7, 10)], (1,), [(0, 4, "$p_j$"), (4, 10, "$x - p_j$")], None),
    ("c) $2p_j > x$", [(10, 0), (6, 6), (7, 12)], (1,), [(0, 6, "$p_j$"), (6, 12, "$p_j$")], (10, 12)),
]
for ax, (title, jobs, hl, gaps, shift) in zip(axes, cases):
    draw_schedule(ax, jobs, 19, highlight=hl, xmax=19.5, show_cmax=False)
    ax.set_title(title, loc="left", fontsize=9.5, color=INK, pad=4)
    ax.set_xticks([s for _, s in jobs])
    ax.set_xticklabels([])
    for (a, b, text) in gaps:
        ax.annotate("", xy=(a, -1.5), xytext=(b, -1.5), annotation_clip=False,
                    arrowprops=dict(arrowstyle="<->", color=MUTED, linewidth=0.8, shrinkA=0, shrinkB=0))
        ax.text((a + b) / 2, -3.3, text, ha="center", va="center", fontsize=9.5, color=INK)
    if shift:
        ax.annotate("", xy=(shift[1], 8.6), xytext=(shift[0], 8.6),
                    arrowprops=dict(arrowstyle="->", color=INK, linewidth=0.9, shrinkA=0, shrinkB=0))
        ax.text(shift[1] + 0.4, 8.6, "$2p_j - x$", ha="left", va="center", fontsize=9.5, color=INK)
fig.subplots_adjust(wspace=0.06)
save(fig, "fig_2_1_beszuras")

fig, axes = plt.subplots(2, 1, figsize=(6.3, 6.6), sharex=True)
greedy = [(20, 0), (4, 4), (4, 8), (10, 12), (4, 16), (20, 22), (5, 27), (5, 32), (4, 36)]
optimal = [(20, 0), (5, 5), (10, 10), (5, 15), (20, 20), (4, 24), (4, 28), (4, 32), (4, 36)]
draw_schedule(axes[0], greedy, 42, title="a) a Greedy ütemezése", xmax=42, highlight=(2,))
draw_schedule(axes[1], optimal, 40, title="b) optimális ütemezés", xmax=42)
axes[1].set_xlabel("idő")
fig.subplots_adjust(hspace=0.12)
save(fig, "fig_2_2_durr")

fig, axes = plt.subplots(1, 2, figsize=(6.3, 3.5), sharey=True)
draw_schedule(axes[0], [(8, 0), (2, 2), (3, 4), (2, 6)], 8, title="a) első legnagyobb rés", xmax=9, highlight=(1,))
draw_schedule(axes[1], [(8, 0), (3, 3), (2, 5), (2, 7)], 9, title="b) utolsó legnagyobb rés", xmax=9, highlight=(3,))
for ax in axes:
    ax.set_xlabel("idő")
fig.subplots_adjust(wspace=0.08)
save(fig, "fig_2_3_dontetlen")
print("ok")
