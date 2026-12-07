import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/** Preserve Minecraft's campfire animation frames/alpha while replacing the warm palette with white. */
public final class GenerateWhiteFlameTextures {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: GenerateWhiteFlameTextures <client-extra.jar> <texture output directory>");
        String path = "assets/minecraft/textures/block/campfire_fire.png";
        Path output = Path.of(args[1]);
        Files.createDirectories(output);
        try (var archive = new ZipFile(args[0])) {
            BufferedImage source;
            try (var input = archive.getInputStream(archive.getEntry(path))) { source = ImageIO.read(input); }
            var white = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
                int pixel = source.getRGB(x, y), alpha = pixel >>> 24;
                int luminance = (54 * ((pixel >>> 16) & 255) + 183 * ((pixel >>> 8) & 255) + 19 * (pixel & 255)) / 256;
                int shade = 170 + luminance * 85 / 255;
                white.setRGB(x, y, alpha == 0 ? 0 : (alpha << 24) | (shade << 16) | (shade << 8) | shade);
            }
            ImageIO.write(white, "png", output.resolve("alchemical_campfire_fire.png").toFile());
            try (var metadata = archive.getInputStream(archive.getEntry(path + ".mcmeta"))) {
                Files.copy(metadata, output.resolve("alchemical_campfire_fire.png.mcmeta"), StandardCopyOption.REPLACE_EXISTING);
            }
            System.out.println("Generated white campfire: " + white.getWidth() + "x" + white.getHeight() + ", original animation timing and alpha preserved");
        }
    }
}
