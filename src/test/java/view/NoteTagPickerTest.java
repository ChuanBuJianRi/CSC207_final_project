package view;

import org.junit.jupiter.api.Test;
import javax.swing.SwingUtilities;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NoteTagPickerTest {
    @Test void consecutiveClicksToggleIndependentlyAndSpaceAlsoWorks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NoteTagPicker picker = new NoteTagPicker();
            AtomicInteger changes = new AtomicInteger();
            picker.setChangeListener(changes::incrementAndGet);
            picker.setAvailableTags(List.of("Study", "Project", "CSC207"));
            click(picker, 0);
            click(picker, 1);
            assertEquals(List.of("CSC207", "Project"), picker.getSelectedTags());
            click(picker, 0);
            assertEquals(List.of("Project"), picker.getSelectedTags());
            picker.choices.setSelectedIndex(2);
            picker.choices.getActionMap().get("toggleTag").actionPerformed(null);
            assertEquals(List.of("Project", "Study"), picker.getSelectedTags());
            assertEquals(4, changes.get());
        });
    }

    @Test void reloadingChoicesPreservesSelectionsAndNewTagsReuseExistingSpelling() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NoteTagPicker picker = new NoteTagPicker();
            picker.setAvailableTags(List.of("Study", "Project"));
            picker.newTag.setText(" study ");
            picker.newTag.postActionEvent();
            picker.newTag.setText("Research");
            picker.newTag.postActionEvent();
            picker.newTag.setText("STUDY");
            picker.newTag.postActionEvent();
            assertEquals(List.of("Study", "Research"), picker.getSelectedTags());
            picker.setAvailableTags(List.of("Project"));
            assertEquals(List.of("Study", "Research"), picker.getSelectedTags());
            assertEquals(3, picker.choices.getModel().getSize());
            picker.setSelectedTags(List.of("Project"));
            assertEquals(List.of("Project"), picker.getSelectedTags());
            assertEquals(1, picker.choices.getModel().getSize());
        });
    }

    @Test void largeTagLibrariesKeepSelectionLimitAndRejectInvalidNewTags() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NoteTagPicker picker = new NoteTagPicker();
            List<String> tags = IntStream.range(0, 30)
                    .mapToObj(i -> String.format("Tag %02d", i)).collect(Collectors.toList());
            picker.setAvailableTags(tags);
            for (int row = 0; row < 21; row++) {
                click(picker, row);
            }
            assertEquals(20, picker.getSelectedTags().size());
            assertEquals(30, picker.choices.getModel().getSize());
            click(picker, 0);
            picker.newTag.setText("x".repeat(33));
            picker.newTag.postActionEvent();
            picker.newTag.setText("one,two");
            picker.newTag.postActionEvent();
            assertEquals(19, picker.getSelectedTags().size());
            picker.newTag.setText("Valid");
            picker.newTag.postActionEvent();
            assertTrue(picker.getSelectedTags().contains("Valid"));
        });
    }

    private static void click(NoteTagPicker picker, int row) {
        picker.choices.setSize(300, 1000);
        picker.choices.dispatchEvent(new MouseEvent(picker.choices, MouseEvent.MOUSE_CLICKED, 0, 0,
                12, row * 32 + 12, 1, false, MouseEvent.BUTTON1));
    }
}
