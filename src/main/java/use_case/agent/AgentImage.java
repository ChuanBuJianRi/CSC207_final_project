package use_case.agent;

import java.util.Base64;
import java.util.List;

/** Immutable image payload; never stores a local path or a remote URL. */
public final class AgentImage {
    public static final int MAX_COUNT = 4;
    public static final int MAX_TOTAL_BYTES = 4 * 1024 * 1024;
    private final String name;
    private final String mediaType;
    private final String base64;
    private final int byteSize;

    public AgentImage(String name, String mediaType, byte[] data) {
        if (!List.of("image/png", "image/jpeg").contains(mediaType)) {
            throw new IllegalArgumentException("Choose a PNG or JPEG image.");
        }
        if (data == null || data.length == 0 || data.length > MAX_TOTAL_BYTES) {
            throw new IllegalArgumentException("Images must total less than 4 MB after resizing.");
        }
        this.name = name == null || name.isBlank() ? "Image" : name;
        this.mediaType = mediaType;
        this.base64 = Base64.getEncoder().encodeToString(data);
        this.byteSize = data.length;
    }

    public String getName() { return name; }
    public String getMediaType() { return mediaType; }
    public String getBase64() { return base64; }
    public int getByteSize() { return byteSize; }
    public byte[] getBytes() { return Base64.getDecoder().decode(base64); }

    public static List<AgentImage> checkedCopy(List<AgentImage> images) {
        List<AgentImage> copy = images == null ? List.of() : List.copyOf(images);
        if (copy.size() > MAX_COUNT || copy.stream().mapToLong(AgentImage::getByteSize).sum() > MAX_TOTAL_BYTES) {
            throw new IllegalArgumentException("Attach up to 4 images, totaling at most 4 MB after resizing.");
        }
        return copy;
    }
}
