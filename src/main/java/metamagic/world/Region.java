package metamagic.world;

import java.io.Serializable;

/** The abstract overworld: major geography and settlements (§8). Detailed maps are generated from cells on demand. */
public final class Region implements Serializable {
    private static final long serialVersionUID = 1L;
    private final String name;
    private final int width;
    private final int height;
    private final RegionCell[][] cells; // [y][x]
    private final long seed;

    public Region(String name, int width, int height, long seed) {
        this.name = name;
        this.width = width;
        this.height = height;
        this.seed = seed;
        this.cells = new RegionCell[height][width];
    }
    public String name() { return name; }
    public int width() { return width; }
    public int height() { return height; }
    public long seed() { return seed; }
    public RegionCell cellAt(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return null;
        return cells[y][x];
    }
    public void setCell(int x, int y, RegionCell cell) {
        if (x >= 0 && y >= 0 && x < width && y < height) cells[y][x] = cell;
    }
    public Pos settlementCell() {
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                if (cells[y][x] != null && cells[y][x].hasSettlement()) return new Pos(x, y);
        return new Pos(width / 2, height / 2);
    }
}
