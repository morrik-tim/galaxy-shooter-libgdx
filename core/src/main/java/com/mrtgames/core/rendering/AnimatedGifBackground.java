package com.mrtgames.core.rendering;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** Загружает кадры GIF заранее и показывает их по монотонному таймеру. */
public final class AnimatedGifBackground {
    private static final long DEFAULT_FRAME_DURATION_NANOS = 20_000_000L;

    private final BufferedImage[] frames;
    private final long[] frameEndTimesNanos;
    private final long durationNanos;

    private AnimatedGifBackground(BufferedImage[] frames, long[] frameEndTimesNanos, long durationNanos) {
        this.frames = frames;
        this.frameEndTimesNanos = frameEndTimesNanos;
        this.durationNanos = durationNanos;
    }

    /** Декодирует все полнокадровые изображения GIF и сохраняет их длительность. */
    public static AnimatedGifBackground load(URL url, int expectedWidth, int expectedHeight) throws IOException {
        try (InputStream stream = url.openStream(); ImageInputStream imageStream = ImageIO.createImageInputStream(stream)) {
            if (imageStream == null) {
                throw new IOException("Не удалось открыть поток изображения GIF: " + url);
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageStream);
            if (!readers.hasNext()) {
                throw new IOException("Для GIF не найден декодер: " + url);
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(imageStream, false, false);
                int frameCount = reader.getNumImages(true);
                if (frameCount < 1) {
                    throw new IOException("В GIF нет кадров: " + url);
                }

                BufferedImage[] frames = new BufferedImage[frameCount];
                long[] frameEndTimesNanos = new long[frameCount];
                long totalDurationNanos = 0L;
                for (int index = 0; index < frameCount; index++) {
                    BufferedImage frame = reader.read(index);
                    if (frame.getWidth() != expectedWidth || frame.getHeight() != expectedHeight) {
                        throw new IOException("Кадр " + index + " имеет размер " + frame.getWidth() + "x"
                                + frame.getHeight() + ", ожидался " + expectedWidth + "x" + expectedHeight);
                    }

                    frames[index] = copyFrame(frame);
                    totalDurationNanos += readFrameDurationNanos(reader.getImageMetadata(index));
                    frameEndTimesNanos[index] = totalDurationNanos;
                }
                return new AnimatedGifBackground(frames, frameEndTimesNanos, totalDurationNanos);
            } finally {
                reader.dispose();
            }
        }
    }

    /** Рисует кадр, выбранный по времени с момента запуска анимации. */
    public void draw(Graphics2D graphics, int x, int y, int width, int height, long elapsedNanos) {
        long animationTime = Math.floorMod(elapsedNanos, durationNanos);
        int low = 0;
        int high = frameEndTimesNanos.length - 1;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (animationTime < frameEndTimesNanos[middle]) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        graphics.drawImage(frames[low], x, y, width, height, null);
    }

    /** Копирует пиксели, чтобы каждый декодированный кадр оставался независимым. */
    private static BufferedImage copyFrame(BufferedImage source) {
        ColorModel colorModel = source.getColorModel();
        return new BufferedImage(colorModel, source.copyData(null), colorModel.isAlphaPremultiplied(), null);
    }

    /** Читает задержку кадра из метаданных GIF; нулевую задержку заменяет разумным значением. */
    private static long readFrameDurationNanos(IIOMetadata metadata) {
        Node root = metadata.getAsTree("javax_imageio_gif_image_1.0");
        Node control = findChild(root, "GraphicControlExtension");
        if (control == null) return DEFAULT_FRAME_DURATION_NANOS;

        NamedNodeMap attributes = control.getAttributes();
        Node delay = attributes == null ? null : attributes.getNamedItem("delayTime");
        if (delay == null) return DEFAULT_FRAME_DURATION_NANOS;

        try {
            long centiseconds = Long.parseLong(delay.getNodeValue());
            return centiseconds <= 0L ? DEFAULT_FRAME_DURATION_NANOS : centiseconds * 10_000_000L;
        } catch (NumberFormatException exception) {
            return DEFAULT_FRAME_DURATION_NANOS;
        }
    }

    /** Находит дочерний узел метаданных с указанным именем. */
    private static Node findChild(Node parent, String name) {
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (name.equals(child.getNodeName())) return child;
        }
        return null;
    }
}
