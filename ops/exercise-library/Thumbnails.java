import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Makes thumb.jpg (THUMB_WIDTH px wide, same aspect) next to each exercise's first frame 0.jpg,
 * for the exercise lists on the phone: ~10 KB instead of ~60 KB per row.
 *
 * Usage: java ops/exercise-library/Thumbnails.java DIR   (DIR holds one folder per exercise)
 */
public class Thumbnails {

    private static final int THUMB_WIDTH = 240;
    private static final float QUALITY = 0.82f;

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args[0]);
        int made = 0;
        try (Stream<Path> dirs = Files.list(root)) {
            for (Path dir : dirs.filter(Files::isDirectory).sorted().toList()) {
                Path first = dir.resolve("0.jpg");
                if (!Files.isRegularFile(first)) continue;
                BufferedImage source = ImageIO.read(first.toFile());
                if (source == null) throw new IOException("Not an image: " + first);
                write(scale(source, THUMB_WIDTH), dir.resolve("thumb.jpg"));
                made++;
            }
        }
        System.out.println("thumbnails: " + made);
    }

    /** Halves the size step by step before the last bilinear pass: plain one-step scaling aliases. */
    private static BufferedImage scale(BufferedImage image, int width) {
        BufferedImage current = image;
        while (current.getWidth() / 2 >= width) {
            current = draw(current, current.getWidth() / 2, current.getHeight() / 2);
        }
        int height = Math.round((float) current.getHeight() * width / current.getWidth());
        return draw(current, width, height);
    }

    private static BufferedImage draw(BufferedImage image, int width, int height) {
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(image, 0, 0, width, height, null);
        g.dispose();
        return out;
    }

    private static void write(BufferedImage image, Path target) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(QUALITY);
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (ImageOutputStream out = ImageIO.createImageOutputStream(tmp.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }
}
