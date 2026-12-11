import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * Renders the logo layers written by generate_logo.py (ops/branding/layers.txt) to PNG:
 *   java ops/branding/RenderIcon.java [out-dir-for-previews]
 * Writes the iOS app icon (1024 px, opaque, no transparency as App Store requires) and, when a
 * directory is given, previews (icon at 512 px, bare helmet at 512 px).
 */
public class RenderIcon {
    record Layer(String kind, Color color, boolean clipLeft, float width, Path2D path) {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of(System.getProperty("user.dir"));
        List<Layer> layers = Files.readAllLines(root.resolve("ops/branding/layers.txt")).stream()
                .filter(l -> !l.isBlank())
                .map(l -> {
                    String[] p = l.split("\t", 5);
                    return new Layer(p[0], Color.decode("#" + p[1]), p[2].equals("left"), Float.parseFloat(p[3]), parse(p[4]));
                })
                .toList();

        BufferedImage ios = icon(layers, 1024, 0.62);
        File iosOut = root.resolve("mobile/iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png").toFile();
        iosOut.getParentFile().mkdirs();
        ImageIO.write(ios, "png", iosOut);

        if (args.length > 0) {
            File dir = new File(args[0]);
            dir.mkdirs();
            ImageIO.write(icon(layers, 512, 0.62), "png", new File(dir, "icon.png"));
            BufferedImage bare = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = graphics(bare);
            g.setColor(new Color(0x0A0E14));
            g.fillRect(0, 0, 512, 512);
            draw(g, layers, 512, 0.9);
            ImageIO.write(bare, "png", new File(dir, "helmet.png"));
        }
        System.out.println("rendered");
    }

    static BufferedImage icon(List<Layer> layers, int size, double scale) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(img);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(size / 2.0, size * 0.41), size * 0.70f,
                new float[] {0f, 1f}, new Color[] {new Color(0x1A2532), new Color(0x0A0E14)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fillRect(0, 0, size, size);
        draw(g, layers, size, scale);
        g.dispose();
        return img;
    }

    static void draw(Graphics2D g, List<Layer> layers, int size, double scale) {
        double unit = size * scale / 100.0;
        double offset = (size - 100 * unit) / 2;
        AffineTransform base = g.getTransform();
        g.translate(offset, offset + 1.5 * unit);
        g.scale(unit, unit);
        for (Layer layer : layers) {
            g.setClip(layer.clipLeft() ? new Rectangle(0, 0, 50, 100) : null);
            g.setColor(layer.color());
            if (layer.kind().equals("fill")) {
                g.fill(layer.path());
            } else {
                g.setStroke(new BasicStroke(layer.width(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(layer.path());
            }
        }
        g.setClip(null);
        g.setTransform(base);
    }

    static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g;
    }

    /** Absolute M, L, C, Q, Z only — all generate_logo.py writes. */
    static Path2D parse(String d) {
        Path2D.Double path = new Path2D.Double();
        String[] t = d.replace(",", " ").replaceAll("([MLCQZ])", " $1 ").trim().split("\\s+");
        int i = 0;
        while (i < t.length) {
            switch (t[i++]) {
                case "M" -> path.moveTo(n(t[i++]), n(t[i++]));
                case "L" -> path.lineTo(n(t[i++]), n(t[i++]));
                case "Q" -> path.quadTo(n(t[i++]), n(t[i++]), n(t[i++]), n(t[i++]));
                case "C" -> path.curveTo(n(t[i++]), n(t[i++]), n(t[i++]), n(t[i++]), n(t[i++]), n(t[i++]));
                case "Z" -> path.closePath();
                default -> throw new IllegalArgumentException("Unsupported path token at " + (i - 1) + ": " + d);
            }
        }
        return path;
    }

    static double n(String s) {
        return Double.parseDouble(s.toLowerCase(Locale.ROOT));
    }
}
