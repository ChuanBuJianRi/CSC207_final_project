package agent;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import use_case.agent.AgentImage;
import use_case.agent.AgentMessage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgentImageTest {
    @Test
    void requestImagesCannotBeChangedThroughOriginalBytesOrLists() {
        byte[] bytes = {1, 2, 3};
        AgentImage image = new AgentImage("note.png", "image/png", bytes);
        List<AgentImage> images = new ArrayList<>(List.of(image));
        AgentMessage message = AgentMessage.user("Explain", images);
        bytes[0] = 9;
        image.getBytes()[1] = 9;
        images.clear();
        assertArrayEquals(new byte[]{1, 2, 3}, message.getImages().get(0).getBytes());
        assertThrows(UnsupportedOperationException.class, () -> message.getImages().clear());
    }

    @Test
    void aggregateSizeAndCountAreEnforcedAtTheRequestBoundary() {
        AgentImage half = new AgentImage("half.png", "image/png", new byte[AgentImage.MAX_TOTAL_BYTES / 2]);
        AgentImage tiny = new AgentImage("small.jpg", "image/jpeg", new byte[]{1});
        assertEquals(2, AgentImage.checkedCopy(List.of(half, half)).size());
        assertThrows(IllegalArgumentException.class, () -> AgentMessage.user("Too big", List.of(half, half, tiny)));
        assertEquals(4, AgentImage.checkedCopy(List.of(tiny, tiny, tiny, tiny)).size());
        assertThrows(IllegalArgumentException.class,
                () -> AgentMessage.user("Too many", List.of(tiny, tiny, tiny, tiny, tiny)));
    }

    @Test
    void unsupportedTypesAndEmptyOrOversizedPayloadsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AgentImage("x.gif", "image/gif", new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> new AgentImage("x.png", "image/png", new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> new AgentImage("x.png", "image/png", null));
        assertThrows(IllegalArgumentException.class,
                () -> new AgentImage("x.png", "image/png", new byte[AgentImage.MAX_TOTAL_BYTES + 1]));
    }
}
