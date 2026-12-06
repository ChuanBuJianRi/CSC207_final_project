package entity;

public final class NoteFolder {
    private final String id;
    private final String name;
    private final String parent;
    public NoteFolder(String id, String name, String parent) {
        this.id = id;
        this.name = name;
        this.parent = parent;
    }
    public String getId() { return id; }
    public String getName() { return name; }
    public String getParent() { return parent; }
}
