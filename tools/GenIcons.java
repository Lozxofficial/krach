// Generates every icon the packagers need from one drawing, so they never drift apart.
//   java tools/GenIcons.java
// Writes packaging/icons/{icon.png,icon.ico,icon.icns} and the Android launcher mipmaps.
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

public class GenIcons {

    static BufferedImage render(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        double s = size / 512.0;
        g.setPaint(new GradientPaint(0, 0, new Color(0x33, 0x3A, 0x46), size, size, new Color(0x1B, 0x1D, 0x22)));
        g.fill(new RoundRectangle2D.Double(0, 0, size, size, 112 * s, 112 * s));

        drawBlock(g, 96 * s, 128 * s, 320 * s, 96 * s, s, new Color(0xFF, 0xAB, 0x19));
        drawBlock(g, 96 * s, 232 * s, 280 * s, 96 * s, s, new Color(0x4C, 0xBF, 0xE6));

        // A rounded reporter, the shape that stands for a value in the editor.
        g.setColor(new Color(0x59, 0xC0, 0x59));
        g.fill(new RoundRectangle2D.Double(96 * s, 348 * s, 240 * s, 76 * s, 76 * s, 76 * s));

        g.dispose();
        return image;
    }

    /** A statement block: notch on top, nub underneath. */
    static void drawBlock(Graphics2D g, double x, double y, double w, double h, double s, Color color) {
        double r = 18 * s, notchX = 44 * s, notchW = 64 * s, notchH = 16 * s, slope = 14 * s;
        Path2D.Double path = new Path2D.Double();
        path.moveTo(x + r, y);
        path.lineTo(x + notchX, y);
        path.lineTo(x + notchX + slope, y + notchH);
        path.lineTo(x + notchX + notchW - slope, y + notchH);
        path.lineTo(x + notchX + notchW, y);
        path.lineTo(x + w - r, y);
        path.quadTo(x + w, y, x + w, y + r);
        path.lineTo(x + w, y + h - r);
        path.quadTo(x + w, y + h, x + w - r, y + h);
        path.lineTo(x + notchX + notchW, y + h);
        path.lineTo(x + notchX + notchW - slope, y + h + notchH);
        path.lineTo(x + notchX + slope, y + h + notchH);
        path.lineTo(x + notchX, y + h);
        path.lineTo(x + r, y + h);
        path.quadTo(x, y + h, x, y + h - r);
        path.lineTo(x, y + r);
        path.quadTo(x, y, x + r, y);
        path.closePath();
        g.setColor(color);
        g.fill(path);
    }

    static byte[] png(int size) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(render(size), "png", out);
        return out.toByteArray();
    }

    static void writeIco(Path target, int[] sizes) throws IOException {
        List<byte[]> images = new ArrayList<>();
        for (int size : sizes) images.add(png(size));
        int offset = 6 + 16 * sizes.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] {0, 0, 1, 0, (byte) sizes.length, 0});   // ICONDIR
        for (int i = 0; i < sizes.length; i++) {
            byte[] data = images.get(i);
            int dimension = sizes[i] >= 256 ? 0 : sizes[i];
            out.write(dimension);
            out.write(dimension);
            out.write(0);                                            // palette size
            out.write(0);                                            // reserved
            out.write(le16(1));                                      // colour planes
            out.write(le16(32));                                     // bits per pixel
            out.write(le32(data.length));
            out.write(le32(offset));
            offset += data.length;
        }
        for (byte[] data : images) out.write(data);
        Files.write(target, out.toByteArray());
    }

    static void writeIcns(Path target, String[] types, int[] sizes) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (int i = 0; i < types.length; i++) {
            byte[] data = png(sizes[i]);
            body.write(types[i].getBytes("US-ASCII"));
            body.write(be32(data.length + 8));
            body.write(data);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("icns".getBytes("US-ASCII"));
        out.write(be32(body.size() + 8));
        out.write(body.toByteArray());
        Files.write(target, out.toByteArray());
    }

    static byte[] le16(int value) { return new byte[] {(byte) value, (byte) (value >> 8)}; }

    static byte[] le32(int value) {
        return new byte[] {(byte) value, (byte) (value >> 8), (byte) (value >> 16), (byte) (value >> 24)};
    }

    static byte[] be32(int value) { return ByteBuffer.allocate(4).putInt(value).array(); }

    public static void main(String[] args) throws Exception {
        Path icons = Paths.get("packaging/icons");
        Files.createDirectories(icons);
        Files.write(icons.resolve("icon.png"), png(512));
        writeIco(icons.resolve("icon.ico"), new int[] {16, 32, 48, 64, 128, 256});
        writeIcns(icons.resolve("icon.icns"), new String[] {"ic07", "ic08", "ic09"}, new int[] {128, 256, 512});

        String[] buckets = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] launcher = {48, 72, 96, 144, 192};
        for (int i = 0; i < buckets.length; i++) {
            Path dir = Paths.get("androidApp/src/main/res/mipmap-" + buckets[i]);
            Files.createDirectories(dir);
            Files.write(dir.resolve("ic_launcher.png"), png(launcher[i]));
        }
        System.out.println("icons written");
    }
}
