package dev.bugassist.service;

import dev.bugassist.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

/**
 * Local disk storage for screenshot / file evidence (essential req #5).
 * Files are written under {@code bugassist.storage.dir} with an opaque UUID
 * name so a user cannot overwrite another's file or guess a path. Only a
 * safe set of content types is accepted.
 */
@Service
public class StorageService {

    private static final Set<String> ALLOWED = Set.of(
        "image/png", "image/jpeg", "image/jpg", "image/gif", "image/webp",
        "application/pdf", "text/plain", "application/json", "application/zip");

    private static final long MAX_BYTES = 5L * 1024 * 1024;   // mirrors multipart config

    private final Path root;

    public StorageService(@Value("${bugassist.storage.dir:./uploads}") String dir) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create storage directory: " + root, e);
        }
    }

    public record Stored(String storagePath, String filename, String contentType, long size) { }

    public Stored store(MultipartFile file) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("No file provided.");
        if (file.getSize() > MAX_BYTES) throw ApiException.badRequest("File exceeds the 5 MB limit.");
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();
        if (!ALLOWED.contains(contentType.toLowerCase())) {
            throw ApiException.badRequest("Unsupported file type: " + contentType
                    + ". Allowed: images, PDF, text, JSON, zip.");
        }
        String original = sanitize(file.getOriginalFilename());
        String key = UUID.randomUUID() + "_" + original;
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) throw ApiException.badRequest("Invalid file name.");
        try {
            file.transferTo(target);
        } catch (IOException e) {
            throw ApiException.badRequest("Could not save the file: " + e.getMessage());
        }
        return new Stored(key, original, contentType, file.getSize());
    }

    public byte[] read(String storagePath) {
        Path target = root.resolve(storagePath).normalize();
        if (!target.startsWith(root)) throw ApiException.badRequest("Invalid file path.");
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw ApiException.notFound("File no longer available.");
        }
    }

    private static String sanitize(String name) {
        if (name == null || name.isBlank()) return "file";
        String base = Paths.get(name).getFileName().toString();      // strip any directory
        return base.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
