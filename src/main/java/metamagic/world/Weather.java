package metamagic.world;

/** Local weather state of a detailed map. Weather manipulation (§2) acts on this; mechanics undecided. */
public enum Weather {
    CLEAR("clear"), OVERCAST("overcast"), RAIN("raining"), STORM("storming");
    private final String label;
    Weather(String label) { this.label = label; }
    public String label() { return label; }
}
