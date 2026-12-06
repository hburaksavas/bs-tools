package com.brsvs.jarstarter;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Shared, resolution-independent application mark. */
public final class AppIcon {
    private AppIcon() { }

    static BufferedImage image(int size) {
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(size / 256.0, size / 256.0);
        g.setPaint(new GradientPaint(24, 12, new Color(137, 111, 255), 220, 248, new Color(83, 57, 203)));
        g.fill(new RoundRectangle2D.Double(8, 8, 240, 240, 62, 62));
        g.setColor(new Color(255, 255, 255, 35));
        g.fill(new RoundRectangle2D.Double(28, 28, 200, 94, 42, 42));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(13, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // A J-shaped cup and a play symbol: Java + launch.
        var cup = new Path2D.Double();
        cup.moveTo(73, 119); cup.lineTo(73, 161); cup.curveTo(73, 199, 147, 199, 147, 161); cup.lineTo(147, 119);
        g.draw(cup); g.drawLine(73, 119, 147, 119);
        var handle = new Path2D.Double(); handle.moveTo(148, 130); handle.curveTo(181, 126, 181, 163, 149, 161); g.draw(handle);
        g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(67, 205, 159, 205);
        var steam = new Path2D.Double(); steam.moveTo(102, 94); steam.curveTo(87, 76, 122, 74, 107, 55); g.draw(steam);
        g.setColor(new Color(216, 255, 232));
        var play = new Path2D.Double(); play.moveTo(179, 65); play.lineTo(179, 105); play.lineTo(211, 85); play.closePath(); g.fill(play);
        g.dispose(); return image;
    }

    static List<Image> windowImages() { return List.of(image(16), image(24), image(32), image(48), image(64), image(128), image(256)); }

    /** Export PNG and a Windows ICO containing a 256px PNG image. */
    public static void main(String[] args) throws IOException {
        Path directory = Path.of(args.length == 0 ? "build" : args[0]); Files.createDirectories(directory);
        var png = new ByteArrayOutputStream(); ImageIO.write(image(256), "png", png);
        byte[] data = png.toByteArray(); Files.write(directory.resolve("jar-starter.png"), data);
        var ico = ByteBuffer.allocate(22 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        ico.putShort((short) 0).putShort((short) 1).putShort((short) 1);
        ico.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
        ico.putShort((short) 1).putShort((short) 32).putInt(data.length).putInt(22).put(data);
        Files.write(directory.resolve("jar-starter.ico"), ico.array());
    }
}
