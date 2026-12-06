package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import use_case.agent.AgentImage;
import use_case.agent.AgentInputData;

import java.awt.Image;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

class ChatComposerTest {
    @TempDir Path directory;

    @Test void droppingImageFilesPreparesThemBeforeEnablingSend() throws Exception {
        Path first = directory.resolve("first.png");
        Path second = directory.resolve("second.jpg");
        BufferedImage pixels = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(pixels, "png", first.toFile());
        ImageIO.write(pixels, "jpg", second.toFile());
        ChatComposer composer = edt(ChatComposer::new);
        edt(() -> {
            javax.swing.TransferHandler.TransferSupport drop = new javax.swing.TransferHandler.TransferSupport(
                    composer.input, files(first, second));
            assertTrue(composer.input.getTransferHandler().canImport(drop));
            assertTrue(composer.input.getTransferHandler().importData(drop));
            assertFalse(composer.sendButton.isEnabled());
            return null;
        });
        awaitReady(composer);
        edt(() -> {
            assertEquals(2, composer.images().size());
            assertEquals("first.png", composer.images().get(0).getName());
            assertEquals("second.jpg", composer.images().get(1).getName());
            assertTrue(composer.sendButton.isEnabled());
            return null;
        });
    }

    @Test void mixedValidAndInvalidFileDropPreservesExistingAttachmentsAtomically() throws Exception {
        Path valid = directory.resolve("valid.png");
        Path invalid = directory.resolve("broken.png");
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB), "png", valid.toFile());
        java.nio.file.Files.writeString(invalid, "Not an image");
        AgentImage existing = ChatImages.read(valid.toFile());
        ChatComposer composer = edt(ChatComposer::new);
        edt(() -> {
            composer.addImages(List.of(existing));
            composer.input.getTransferHandler().importData(composer.input, files(valid, invalid));
            return null;
        });
        awaitReady(composer);
        edt(() -> {
            assertEquals(List.of(existing), composer.images());
            assertFalse(composer.status.getText().contains("Preparing"));
            assertTrue(composer.attachButton.isEnabled());
            return null;
        });
    }

    @Test void clearingWhileAnImageIsPreparingDiscardsTheOldAttachment() throws Exception {
        Path file = directory.resolve("old-note.png");
        ImageIO.write(new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        ChatComposer composer = edt(ChatComposer::new);
        edt(() -> {
            composer.input.getTransferHandler().importData(composer.input, files(file));
            composer.clear();
            return null;
        });
        awaitReady(composer);
        edt(() -> {
            assertTrue(composer.images().isEmpty());
            assertTrue(composer.input.getText().isEmpty());
            assertEquals("PNG / JPG · paste or drop images", composer.status.getText());
            return null;
        });
    }

    private static Transferable files(Path... paths) {
        return new Transferable() {
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[] {DataFlavor.javaFileListFlavor};
            }

            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor);
            }

            public Object getTransferData(DataFlavor flavor)
                    throws java.awt.datatransfer.UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) {
                    throw new java.awt.datatransfer.UnsupportedFlavorException(flavor);
                }
                return java.util.Arrays.stream(paths)
                        .map(Path::toFile)
                        .collect(java.util.stream.Collectors.toList());
            }
        };
    }

    private static void awaitReady(ChatComposer composer) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!edt(composer::isReady) && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertTrue(edt(composer::isReady), "Image preparation did not finish");
    }

    @Test void imagesAreResizedAndInvalidFilesAreRejected() throws Exception {
        Path file = directory.resolve("large.png");
        ImageIO.write(
                new BufferedImage(2400, 1200, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        AgentImage image = ChatImages.read(file.toFile());
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(image.getBytes()));
        assertEquals(2048, decoded.getWidth());
        assertEquals(1024, decoded.getHeight());
        Path invalid = directory.resolve("fake.png");
        java.nio.file.Files.writeString(invalid, "not an image");
        assertThrows(IllegalArgumentException.class, () -> ChatImages.read(invalid.toFile()));
    }

    @Test void pastePreservesMultilineTextAndAcceptsClipboardImages() throws Exception {
        ChatComposer composer = edt(ChatComposer::new);
        Image image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        edt(
                () -> {
                    assertTrue(
                            composer.input
                                    .getTransferHandler()
                                    .importData(
                                            composer.input, new StringSelection("First\nSecond")));
                    assertEquals("First\nSecond", composer.input.getText());
                    Transferable pasted =
                            new Transferable() {
                                public DataFlavor[] getTransferDataFlavors() {
                                    return new DataFlavor[] {DataFlavor.imageFlavor};
                                }

                                public boolean isDataFlavorSupported(DataFlavor flavor) {
                                    return DataFlavor.imageFlavor.equals(flavor);
                                }

                                public Object getTransferData(DataFlavor flavor) {
                                    return image;
                                }
                            };
                    assertTrue(
                            composer.input.getTransferHandler().importData(composer.input, pasted));
                    return null;
                });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (edt(() -> composer.images().isEmpty()) && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        edt(() -> {
            assertEquals(1, composer.images().size());
            assertEquals("Pasted image", composer.images().get(0).getName());
            assertEquals("First\nSecond", composer.input.getText());
            composer.clear();
            assertTrue(composer.images().isEmpty());
            return null;
        });
    }

    @Test void imageOnlySendReachesControllerWithMediumAndNoEffortSlider() throws Exception {
        CompletableFuture<AgentInputData> sent = new CompletableFuture<>();
        AgentViewModel model = new AgentViewModel();
        AgentPanel panel = edt(() -> new AgentPanel(new AgentController(data -> {
            sent.complete(data);
            model.setResponse("I can see the image.");
        }), model));
        AgentImage image =
                ChatImages.encode(
                        new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB), "image.png");
        edt(() -> {
            panel.composer.addImages(List.of(image));
            panel.sendButton.doClick(0);
            assertFalse(panel.sendButton.isEnabled());
            return null;
        });
        AgentInputData request = sent.get(5, TimeUnit.SECONDS);
        assertEquals("medium", request.getEffort());
        assertEquals(List.of(image), request.getImages());
        assertTrue(request.getUserMessage().contains("attached images"));
        assertTrue(edt(() -> panel.transcript.getText()).contains("[Image: image.png]"));
    }

    @Test void attachmentLimitIsAtomicAndKnownModelIconsExist() throws Exception {
        AgentImage image =
                ChatImages.encode(
                        new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB), "image.png");
        edt(
                () -> {
                    ChatComposer composer = new ChatComposer();
                    composer.addImages(List.of(image));
                    assertThrows(
                            IllegalArgumentException.class,
                            () -> composer.addImages(List.of(image, image, image, image)));
                    assertEquals(1, composer.images().size());
                    for (String model : AgentModels.MODELS) {
                        assertEquals(24, ModelPicker.icon(model).getIconWidth());
                    }
                    return null;
                });
    }

    @Test void failedRequestRestoresTextAndImagesForRetry() throws Exception {
        AgentViewModel model = new AgentViewModel();
        AgentPanel panel = edt(() -> new AgentPanel(new AgentController(data -> {
            model.setErrorMessage("Service unavailable");
        }), model));
        AgentImage image =
                ChatImages.encode(
                        new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB), "image.png");
        edt(() -> {
            panel.input.setText("Explain this\nstep by step");
            panel.composer.addImages(List.of(image));
            panel.sendButton.doClick(0);
            return null;
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!edt(() -> panel.sendButton.isEnabled()) && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        edt(() -> {
            assertTrue(panel.sendButton.isEnabled());
            assertEquals("Explain this\nstep by step", panel.input.getText());
            assertEquals(List.of(image), panel.composer.images());
            assertTrue(panel.transcript.getText().contains("Service unavailable"));
            return null;
        });
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
