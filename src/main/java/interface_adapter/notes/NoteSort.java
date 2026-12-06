package interface_adapter.notes;

import entity.Note;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public enum NoteSort {
    UPDATED("Recently edited"), CREATED("Newest created"), TITLE("Title A–Z");
    private final String label;
    NoteSort(String label) { this.label = label; }
    public List<Note> apply(List<Note> input) {
        Comparator<Note> order;
        switch (this) {
            case CREATED:
                order = Comparator.comparing(Note::getCreatedAt).reversed();
                break;
            case TITLE:
                order = Comparator.comparing(Note::getTitle, String.CASE_INSENSITIVE_ORDER);
                break;
            default:
                order = Comparator.comparing(Note::getUpdatedAt).reversed();
                break;
        }
        List<Note> notes = new ArrayList<>(input);
        notes.sort(order.thenComparing(Note::getId));
        return notes;
    }
    @Override public String toString() { return label; }
}
