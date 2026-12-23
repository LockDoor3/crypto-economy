package com.sss.cryptoeconomy.realty;

/** Shared column rectangles for visible cards, scrolling, clipping and widgets. */
record RealtyCatalogGrid(int left, int end, int columns, int gap, int rail) {
    private int usable() { return end - left - rail - (columns - 1) * gap; }
    private int base() { return usable() / columns; }
    private int remainder() { return usable() % columns; }
    int columnX(int column) { return left + column * (base() + gap) + Math.min(column, remainder()); }
    int columnWidth(int column) { return base() + (column < remainder() ? 1 : 0); }
}
