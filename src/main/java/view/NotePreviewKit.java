package view;

import javax.swing.JViewport;
import javax.swing.text.Element;
import javax.swing.text.StyleConstants;
import javax.swing.text.View;
import javax.swing.text.ViewFactory;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.ImageView;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;

/** Swing's HTML image view otherwise renders large images at their full natural size. */
final class NotePreviewKit extends HTMLEditorKit {
    private final ViewFactory factory = new HTMLFactory() {
        @Override public View create(Element element) {
            if (HTML.Tag.IMG.equals(element.getAttributes().getAttribute(StyleConstants.NameAttribute))) {
                return new FittingImageView(element);
            }
            return super.create(element);
        }
    };
    @Override public ViewFactory getViewFactory() { return factory; }

    private static final class FittingImageView extends ImageView {
        private int previousWidth = -1;
        FittingImageView(Element element) { super(element); }
        private int availableWidth() {
            Container container = getContainer();
            if (container == null) {
                return 0;
            }
            int width = container.getParent() instanceof JViewport
                    ? ((JViewport) container.getParent()).getExtentSize().width : container.getWidth();
            return Math.max(0, width - container.getInsets().left - container.getInsets().right - 16);
        }
        private float scale() {
            float naturalWidth = super.getPreferredSpan(View.X_AXIS);
            int available = availableWidth();
            return available > 0 && naturalWidth > 0 ? Math.min(1f, available / naturalWidth) : 1f;
        }
        @Override public float getPreferredSpan(int axis) {
            return super.getPreferredSpan(axis) * scale();
        }
        @Override public float getMinimumSpan(int axis) {
            return axis == View.X_AXIS ? 0 : getPreferredSpan(axis);
        }
        @Override public float getMaximumSpan(int axis) { return getPreferredSpan(axis); }
        @Override public void setSize(float width, float height) {
            super.setSize(width, height);
            int available = availableWidth();
            if (available != previousWidth) {
                previousWidth = available;
                preferenceChanged(null, true, true);
            }
        }
        @Override public void paint(Graphics graphics, Shape allocation) {
            Image image = getImage();
            if (image == null || image.getWidth(null) <= 0 || image.getHeight(null) <= 0) {
                super.paint(graphics, allocation);
                return;
            }
            Rectangle bounds = allocation.getBounds();
            Graphics2D copy = (Graphics2D) graphics.create();
            copy.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            copy.drawImage(image, bounds.x, bounds.y, Math.round(getPreferredSpan(View.X_AXIS)),
                    Math.round(getPreferredSpan(View.Y_AXIS)), getContainer());
            copy.dispose();
        }
    }
}
