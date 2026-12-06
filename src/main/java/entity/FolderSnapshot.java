package entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable folder hierarchy and note membership, independent of Swing and storage. */
public final class FolderSnapshot {
    public static final String ALL = "All notes";
    public static final String INBOX = "Unfiled";
    private final Map<String, NoteFolder> folders = new LinkedHashMap<>();
    private final Map<String, String> memberships;
    public FolderSnapshot(List<NoteFolder> folders, Map<String, String> memberships) {
        folders.forEach(folder -> this.folders.put(folder.getId(), folder));
        this.memberships = Map.copyOf(memberships);
    }
    public List<String> folders() {
        List<String> ids = new ArrayList<>(List.of(ALL, INBOX));
        ids.addAll(folders.keySet());
        return List.copyOf(ids);
    }
    public NoteFolder requireFolder(String id) {
        NoteFolder folder = folders.get(id);
        if (folder == null) {
            throw new IllegalArgumentException("Select an existing folder you created.");
        }
        return folder;
    }

    public void requireParent(String id) {
        if (!ALL.equals(id)) {
            requireFolder(id);
        }
    }

    public List<String> children(String id) {
        requireParent(id);
        List<String> children = new ArrayList<>();
        folders.values().stream()
                .filter(folder -> folder.getParent().equals(id))
                .sorted(
                        Comparator.comparing(NoteFolder::getName, String.CASE_INSENSITIVE_ORDER)
                                .thenComparing(NoteFolder::getId))
                .forEach(folder -> children.add(folder.getId()));
        return List.copyOf(children);
    }
    public String folderName(String id) {
        return ALL.equals(id) || INBOX.equals(id) ? id : requireFolder(id).getName();
    }
    public String parentFolder(String id) {
        return ALL.equals(id) || INBOX.equals(id) ? ALL : requireFolder(id).getParent();
    }
    public String folderPath(String id) {
        if (ALL.equals(id) || INBOX.equals(id)) {
            return id;
        }
        List<String> names = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        for (String current = id; !ALL.equals(current); current = parentFolder(current)) {
            if (!visited.add(current)) {
                throw new IllegalStateException("The folder hierarchy contains a cycle.");
            }
            names.add(folderName(current));
        }
        Collections.reverse(names);
        return String.join(" / ", names);
    }
    public boolean includes(String folder, String noteId) {
        return ALL.equals(folder) || folder.equals(memberships.getOrDefault(noteId, INBOX));
    }
    public String noteFolder(String noteId) { return memberships.getOrDefault(noteId, ALL); }
    public void validateMove(String id, String parent) {
        NoteFolder folder = requireFolder(id);
        requireParent(parent);
        Set<String> visited = new HashSet<>();
        for (String ancestor = parent; !ALL.equals(ancestor); ancestor = parentFolder(ancestor)) {
            if (id.equals(ancestor)) {
                throw new IllegalArgumentException(
                        "A folder cannot move into itself or its subfolders.");
            }
            if (!visited.add(ancestor)) {
                throw new IllegalStateException("The folder hierarchy contains a cycle.");
            }
        }
        validateName(parent, folder.getName(), id);
    }
    public String validateName(String parent, String name, String except) {
        requireParent(parent);
        String clean = name == null ? "" : name.strip();
        if (clean.isEmpty() || clean.length() > 120 || clean.contains("/") || clean.contains("\\")
                || ALL.equalsIgnoreCase(clean) || INBOX.equalsIgnoreCase(clean)
                || clean.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(
                    "Use 1–120 characters without slashes, line breaks or reserved names.");
        }
        for (String id : children(parent)) {
            if (!id.equals(except) && folderName(id).equalsIgnoreCase(clean)) {
                throw new IllegalArgumentException("A folder with this name already exists here.");
            }
        }
        return clean;
    }
}
