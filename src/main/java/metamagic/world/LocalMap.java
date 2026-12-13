package metamagic.world;

import java.io.Serializable;

/**
 * A detailed 2D tile map (§8). Overworld cells, settlement streets, and each
 * building floor are all LocalMaps, interconnected by TransitionComponents.
 * World size is independent of the 80×40 screen; the UI shows a viewport.
 */
public final class LocalMap implements Serializable {
    private static final long serialVersionUID = 1L;
    private final String id;
    private final String name;
    private final int width;
    private final int height;
    private final Terrain[][] tiles; // [y][x]
    /** Overworld cell this map details, or -1,-1 for interiors. */
    private final int regionCellX;
    private final int regionCellY;
    private Weather weather = Weather.CLEAR;
    private long weatherSinceTick = 0;

    public LocalMap(String id, String name, int width, int height, int regionCellX, int regionCellY) {
        this.id = id;
        this.name = name;
        this.width = width;
        this.height = height;
        this.regionCellX = regionCellX;
        this.regionCellY = regionCellY;
        this.tiles = new Terrain[height][width];
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                tiles[y][x] = Terrain.GRASS;
    }

    public String id() { return id; }
    public String name() { return name; }
    public int width() { return width; }
    public int height() { return height; }
    public int regionCellX() { return regionCellX; }
    public int regionCellY() { return regionCellY; }
    public Weather weather() { return weather; }
    public long weatherSinceTick() { return weatherSinceTick; }
    public void setWeather(Weather weather, long tick) { this.weather = weather; this.weatherSinceTick = tick; }

    public boolean inBounds(Pos p) { return p.x() >= 0 && p.y() >= 0 && p.x() < width && p.y() < height; }
    public Terrain terrainAt(Pos p) { return inBounds(p) ? tiles[p.y()][p.x()] : Terrain.DEEP_WATER; }
    public void setTerrain(Pos p, Terrain t) { if (inBounds(p)) tiles[p.y()][p.x()] = t; }
}
