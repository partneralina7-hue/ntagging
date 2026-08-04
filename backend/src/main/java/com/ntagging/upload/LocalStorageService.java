package com.ntagging.upload;

import com.ntagging.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** 仅在部署配置指定根目录内读写的本地存储实现。 */
@Service
public class LocalStorageService implements StorageService {

    private static final Set<String> FOLDERS = Set.of("images", "documents");
    private static final Pattern GENERATED_NAME = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp|pdf)$");

    private final Path root;

    public LocalStorageService(@Value("${ntagging.storage.root}") String configuredRoot) {
        this.root = Path.of(configuredRoot).toAbsolutePath().normalize();
    }

    @Override
    public StoredFile store(byte[] content, UploadPurpose purpose, String extension) {
        String folder = purpose == UploadPurpose.PRODUCT_IMAGE ? "images" : "documents";
        String generatedName = UUID.randomUUID() + extension;
        Path directory = root.resolve(folder).normalize();
        Path destination = directory.resolve(generatedName).normalize();
        ensureInsideRoot(destination);
        try {
            Files.createDirectories(directory);
            Files.write(destination, content, StandardOpenOption.CREATE_NEW);
            return new StoredFile("/uploads/" + folder + "/" + generatedName, destination);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "File storage failed.");
        }
    }

    @Override
    public Resource load(String folder, String filename) {
        if (!FOLDERS.contains(folder) || filename == null || !GENERATED_NAME.matcher(filename).matches()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "File not found.");
        }
        Path path = root.resolve(folder).resolve(filename).normalize();
        ensureInsideRoot(path);
        if (!Files.isRegularFile(path)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "File not found.");
        }
        return new FileSystemResource(path);
    }

    private void ensureInsideRoot(Path path) {
        // startsWith 在规范化绝对 Path 上比较路径段，避免字符串前缀造成越界误判。
        if (!path.startsWith(root)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "File not found.");
        }
    }
}
