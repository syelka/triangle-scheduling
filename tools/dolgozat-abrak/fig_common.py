"""Közös beállítások a dolgozat ábráihoz (matplotlib)."""
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.ticker import FuncFormatter

# A kategorikus paletta első helyei (színtévesztők számára is megkülönböztethetők); nyomtatásban
# a jelölők alakja és a vonalstílus is megkülönbözteti a sorozatokat.
BLUE, ORANGE, AQUA, VIOLET, MAGENTA = "#2a78d6", "#eb6834", "#1baf7a", "#6250d6", "#e87ba4"
INK, MUTED, GRID = "#0b0b0b", "#52514e", "#dcdbd6"

plt.rcParams.update({
    "font.family": "serif",
    "font.serif": ["Times New Roman", "Liberation Serif", "DejaVu Serif"],
    "mathtext.fontset": "stix",
    "font.size": 10.5,
    "axes.edgecolor": MUTED,
    "axes.labelcolor": INK,
    "axes.linewidth": 0.8,
    "axes.spines.top": False,
    "axes.spines.right": False,
    "xtick.color": MUTED,
    "ytick.color": MUTED,
    "xtick.labelcolor": INK,
    "ytick.labelcolor": INK,
    "grid.color": GRID,
    "grid.linewidth": 0.8,
    "legend.frameon": False,
    "savefig.dpi": 300,
    "savefig.bbox": "tight",
    "savefig.pad_inches": 0.04,
    "axes.formatter.use_locale": False,
})


def hu(x, digits=2):
    """Szám formázása tizedesvesszővel."""
    return f"{x:.{digits}f}".replace(".", ",")


def comma_formatter(digits):
    return FuncFormatter(lambda v, _pos: hu(v, digits))
