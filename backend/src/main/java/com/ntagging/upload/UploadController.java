package com.ntagging.upload;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.Map;

/** 管理端上传和受控公共文件读取入口。 */
@RestController
public class UploadController {

    private final UploadService uploadService;
    private final StorageService storageService;

    public UploadController(UploadService uploadService, StorageService storageService) {
        this.uploadService = uploadService;
        this.storageService = storageService;
    }

    @PostMapping("/api/admin/uploads")
    public ResponseEntity<Map<String, String>> upload(
            @RequestParam String purpose, @RequestParam("file") MultipartFile file) {
        String url = uploadService.upload(purpose, file);
        return ResponseEntity.created(URI.create(url)).body(Map.of("url", url));
    }

    @GetMapping("/uploads/{folder}/{filename}")
    public ResponseEntity<Resource> read(@PathVariable String folder, @PathVariable String filename) {
        Resource resource = storageService.load(folder, filename);
        return ResponseEntity.ok().contentType(contentType(filename)).body(resource);
    }

    private MediaType contentType(String filename) {
        if (filename.endsWith(".jpg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (filename.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (filename.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }
        return MediaType.APPLICATION_PDF;
    }
}
