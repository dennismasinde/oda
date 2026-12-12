package io.madden.catalog;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.Set;
import java.util.UUID;

@Service
public class ImageStorage {
    private static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private final Path root;
    public ImageStorage(@Value("${shop.images.directory:./data/product-images}") String directory) {
        root = Paths.get(directory).toAbsolutePath().normalize();
    }
    public String store(String originalName, String contentType, InputStream input) throws IOException {
        if (!TYPES.contains(contentType)) throw new IllegalArgumentException("Only JPEG, PNG, WEBP and GIF images are allowed.");
        String ext = switch (contentType) { case "image/jpeg" -> ".jpg"; case "image/png" -> ".png"; case "image/webp" -> ".webp"; default -> ".gif"; };
        Files.createDirectories(root);
        String name = UUID.randomUUID() + ext;
        Path target = root.resolve(name).normalize();
        if (!target.startsWith(root)) throw new IOException("Invalid image path");
        Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        return "/product-images/" + name;
    }
}
