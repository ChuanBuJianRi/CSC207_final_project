import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** Downloads pinned local search assets using only the Java 11 standard library. */
public final class SetupLocalSearch {
    private static final String REVISION = "614241f622f53c4eeff9890bdc4f31cfecc418b3";
    private static final String MODEL_ROOT =
            "https://huggingface.co/intfloat/multilingual-e5-small/resolve/" + REVISION + "/onnx";
    private static final String VEC_VERSION = "0.1.9";
    private static final int TAR_BLOCK_SIZE = 512;

    private SetupLocalSearch() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            System.out.println("Usage: java database/SetupLocalSearch.java [--directory PATH]");
            return;
        }
        if (args.length != 0 && (args.length != 2 || !"--directory".equals(args[0])
                || args[1].isBlank())) {
            throw new IllegalArgumentException("Usage: java database/SetupLocalSearch.java [--directory PATH]");
        }
        String[] platform = platform(System.getProperty("os.name"), System.getProperty("os.arch"));
        Path directory = Path.of(args.length == 0 ? "database/local-search" : args[1])
                .toAbsolutePath().normalize();
        Files.createDirectories(directory);
        String archiveName = "sqlite-vec-" + VEC_VERSION + "-loadable-" + platform[0] + ".tar.gz";
        Path archive = Files.createTempFile("sqlite-vec-", ".tar.gz");
        try {
            download("https://github.com/asg017/sqlite-vec/releases/download/v" + VEC_VERSION + "/" + archiveName,
                    archive, platform[2]);
            extractExtension(archive, directory.resolve("vec0." + platform[1]));
        } finally {
            Files.deleteIfExists(archive);
        }
        download(MODEL_ROOT + "/model_qint8_avx512_vnni.onnx", directory.resolve("model.onnx"),
                "dd476dd0c2514e9b9be83aeb3853fac0763e0bdf4a71645407587d77c48a2d88");
        download(MODEL_ROOT + "/tokenizer.json", directory.resolve("tokenizer.json"),
                "0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39");
        System.out.println("Local search assets ready: " + directory);
    }

    static String[] platform(String osName, String architecture) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = architecture.toLowerCase(Locale.ROOT);
        boolean arm = "aarch64".equals(arch) || "arm64".equals(arch);
        boolean x64 = "amd64".equals(arch) || "x86_64".equals(arch);
        if ((os.startsWith("mac") || "darwin".equals(os)) && arm) {
            return new String[] {"macos-aarch64", "dylib",
                    "8282126333399ddfe98bbbcc7a1936e7252625aac49df056a98be602e46bfd29"};
        }
        if (os.startsWith("linux") && x64) {
            return new String[] {"linux-x86_64", "so",
                    "b959baa1d8dc88861b1edb337b8587178cdcb12d60b4998f9d10b6a82052d5d7"};
        }
        if (os.startsWith("linux") && arm) {
            return new String[] {"linux-aarch64", "so",
                    "ea03d39541e478fab5974253c461e1cb5d77742f69e40cf96e3fad5bc309a37c"};
        }
        if (os.startsWith("windows") && x64) {
            return new String[] {"windows-x86_64", "dll",
                    "51581189d52066b4dfc6631f6d7a3eab7dedc2260656ab09ca97ab3fb8165983"};
        }
        throw new IllegalArgumentException("No bundled sqlite-vec download for " + osName + " / " + architecture);
    }

    static String digest(Path path) throws IOException {
        final MessageDigest checksum;
        try {
            checksum = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
        try (InputStream source = Files.newInputStream(path)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = source.read(buffer)) != -1) {
                checksum.update(buffer, 0, count);
            }
        }
        StringBuilder result = new StringBuilder();
        for (byte value : checksum.digest()) {
            result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        }
        return result.toString();
    }

    static void download(String url, Path destination, String expected) throws IOException {
        if (Files.isRegularFile(destination) && digest(destination).equals(expected)) {
            System.out.println("Verified " + destination.getFileName());
            return;
        }
        Files.createDirectories(destination.toAbsolutePath().getParent());
        Path temporary = Files.createTempFile(destination.toAbsolutePath().getParent(),
                destination.getFileName() + "-", ".part");
        System.out.println("Downloading " + destination.getFileName() + "...");
        try {
            URLConnection connection = new URL(url).openConnection();
            connection.setConnectTimeout(120_000);
            connection.setReadTimeout(120_000);
            try (InputStream source = connection.getInputStream()) {
                Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!digest(temporary).equals(expected)) {
                throw new IOException("Checksum mismatch: " + destination.getFileName());
            }
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Reads the regular-file entries used by the pinned tar archives; never uses archive paths as output paths. */
    static void extractExtension(Path archive, Path destination) throws IOException {
        Path temporary = Files.createTempFile(destination.toAbsolutePath().getParent(), "vec0-", ".part");
        try {
            boolean found = false;
            try (InputStream source = new GZIPInputStream(Files.newInputStream(archive))) {
                while (true) {
                    byte[] header = source.readNBytes(TAR_BLOCK_SIZE);
                    if (header.length == 0 || (header.length == TAR_BLOCK_SIZE && header[0] == 0)) {
                        break;
                    }
                    if (header.length != TAR_BLOCK_SIZE) {
                        throw new IOException("Truncated tar header");
                    }
                    String name = tarString(header, 0, 100);
                    String sizeField = tarString(header, 124, 12).trim();
                    long size;
                    try {
                        size = Long.parseLong(sizeField, 8);
                    } catch (NumberFormatException exception) {
                        throw new IOException("Invalid tar entry size", exception);
                    }
                    if (size < 0) {
                        throw new IOException("Negative tar entry size");
                    }
                    String basename = name.substring(name.lastIndexOf('/') + 1);
                    if ((header[156] == 0 || header[156] == '0')
                            && basename.equals(destination.getFileName().toString())) {
                        try (OutputStream output = Files.newOutputStream(temporary)) {
                            transferExactly(source, output, size);
                        }
                        found = true;
                        break;
                    }
                    transferExactly(source, OutputStream.nullOutputStream(), size);
                    transferExactly(source, OutputStream.nullOutputStream(),
                            (TAR_BLOCK_SIZE - size % TAR_BLOCK_SIZE) % TAR_BLOCK_SIZE);
                }
            }
            if (!found) {
                throw new IOException("Extension missing from archive: " + destination.getFileName());
            }
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String tarString(byte[] header, int offset, int length) {
        int end = offset;
        while (end < offset + length && header[end] != 0) {
            end++;
        }
        return new String(header, offset, end - offset, StandardCharsets.US_ASCII);
    }

    private static void transferExactly(InputStream source, OutputStream output, long size) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long remaining = size;
        while (remaining > 0) {
            int count = source.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (count == -1) {
                throw new IOException("Truncated tar entry");
            }
            output.write(buffer, 0, count);
            remaining -= count;
        }
    }
}
