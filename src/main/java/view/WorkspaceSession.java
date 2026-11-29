package view;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/** UI prototype state only. Replace with use-case DTOs when teammates add persistence. */
public final class WorkspaceSession {
    public static final String ALL = "All notes";
    public static final String INBOX = "Unfiled";
    private final Map<String, Folder> folders = new LinkedHashMap<>();
    private final Map<String, String> noteFolders = new HashMap<>();
    private final Map<String, LocalDateTime> due = new HashMap<>();
    private final Map<String, LocalDateTime> completed = new HashMap<>();

    private static final class Folder {
        private String name;
        private final String parent;
        private Folder(String name, String parent) { this.name = name; this.parent = parent; }
    }

    /** Stable IDs; display names and paths are resolved separately. */
    public List<String> folders() {
        List<String> result = new ArrayList<>(List.of(ALL, INBOX));
        result.addAll(folders.keySet());
        return List.copyOf(result);
    }
    public List<String> children(String parent) {
        requireParent(parent);
        List<String> result = new ArrayList<>();
        folders.forEach((id, folder) -> { if (folder.parent.equals(parent)) result.add(id); });
        return List.copyOf(result);
    }
    public String folderName(String id) {
        return folders.containsKey(id) ? folders.get(id).name : id;
    }
    public String folderPath(String id) {
        if (ALL.equals(id) || INBOX.equals(id)) return id;
        requireCustom(id);
        List<String> names = new ArrayList<>();
        for (String current = id; !ALL.equals(current); current = parentFolder(current)) {
            names.add(folderName(current));
        }
        Collections.reverse(names);
        return String.join(" / ", names);
    }
    public String parentFolder(String id) {
        if (ALL.equals(id) || INBOX.equals(id)) return ALL;
        requireCustom(id);
        return folders.get(id).parent;
    }
    public String createFolder(String name) { return createFolder(ALL, name); }
    public String createFolder(String parent, String name) {
        requireParent(parent);
        String clean = validateName(parent, name, null);
        String id = UUID.randomUUID().toString();
        folders.put(id, new Folder(clean, parent));
        return id;
    }
    public void renameFolder(String id, String name) {
        requireCustom(id);
        Folder folder = folders.get(id);
        folder.name = validateName(folder.parent, name, id);
    }
    /** Remove the subtree's organization only; its notes become Unfiled. */
    public void deleteFolder(String id) {
        requireCustom(id);
        Set<String> removed = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.add(id);
        while (!pending.isEmpty()) {
            String current = pending.removeFirst();
            removed.add(current);
            pending.addAll(children(current));
        }
        removed.forEach(folders::remove);
        noteFolders.values().removeIf(removed::contains);
    }
    private String validateName(String parent, String name, String except) {
        String clean = name == null ? "" : name.strip();
        if (clean.isEmpty() || clean.contains("/") || clean.contains("\\")
                || ALL.equalsIgnoreCase(clean) || INBOX.equalsIgnoreCase(clean)
                || clean.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Enter a folder name without slashes or reserved names.");
        }
        for (String id : children(parent)) {
            if (!id.equals(except) && folderName(id).equalsIgnoreCase(clean)) {
                throw new IllegalArgumentException("A folder with this name already exists here.");
            }
        }
        return clean;
    }
    private void requireParent(String id) {
        if (!ALL.equals(id)) requireCustom(id);
    }
    private void requireCustom(String id) {
        if (!folders.containsKey(id)) throw new IllegalArgumentException("Select a folder you created.");
    }
    public void moveNote(String id, String folder) {
        if (INBOX.equals(folder)) noteFolders.remove(id);
        else { requireCustom(folder); noteFolders.put(id, folder); }
    }
    public boolean includes(String folder, String id) {
        return ALL.equals(folder) || folder.equals(noteFolders.getOrDefault(id, INBOX));
    }
    public void setDue(String id, LocalDateTime time) {
        if (time == null) due.remove(id); else due.put(id, time);
    }
    public LocalDateTime due(String id) { return due.get(id); }
    public void completed(String id, LocalDateTime time) { completed.putIfAbsent(id, time); }
    public String mood(String id) {
        LocalDateTime finish = completed.get(id), deadline = due.get(id);
        if (finish == null || deadline == null) return "";
        if (!finish.isAfter(deadline)) return "happy";
        return Duration.between(deadline, finish).compareTo(Duration.ofHours(24)) <= 0 ? "neutral" : "sad";
    }
}
