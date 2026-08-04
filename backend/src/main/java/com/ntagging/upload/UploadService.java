package com.ntagging.upload;

import com.ntagging.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Arrays;

/** 在写磁盘前同时校验用途、大小、声明 MIME 和魔数签名。 */
@Service
public class UploadService {

    private static final long IMAGE_LIMIT = 8L * 1024 * 1024;
    private static final long DOCUMENT_LIMIT = 20L * 1024 * 1024;

    private final StorageService storageService;

    public UploadService(StorageService storageService) {
        this.storageService = storageService;
    }

    public String upload(String purposeValue, MultipartFile file) {
        UploadPurpose purpose;
        try {
            purpose = UploadPurpose.valueOf(purposeValue == null ? "" : purposeValue);
        } catch (IllegalArgumentException exception) {
            throw badRequest();
        }
        if (file == null || file.isEmpty()) {
            throw badRequest();
        }
        long limit = purpose == UploadPurpose.PRODUCT_IMAGE ? IMAGE_LIMIT : DOCUMENT_LIMIT;
        if (file.getSize() > limit) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File is too large.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw badRequest();
        }
        FileType type = detect(bytes);
        if (type == null
                || !type.mime().equals(file.getContentType())
                || !type.allowedFor(purpose)
                || !type.matchesOriginalFilename(file.getOriginalFilename())) {
            throw badRequest();
        }
        return storageService.store(bytes, purpose, type.extension()).url();
    }

    private FileType detect(byte[] bytes) {
        if (startsWith(bytes, new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff})) {
            return FileType.JPEG;
        }
        if (startsWith(bytes, new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a})) {
            return FileType.PNG;
        }
        if (bytes.length >= 12
                && startsWith(bytes, new byte[]{0x52, 0x49, 0x46, 0x46})
                && Arrays.equals(Arrays.copyOfRange(bytes, 8, 12), new byte[]{0x57, 0x45, 0x42, 0x50})) {
            return FileType.WEBP;
        }
        if (startsWith(bytes, new byte[]{0x25, 0x50, 0x44, 0x46, 0x2d})) {
            return FileType.PDF;
        }
        return null;
    }

    private boolean startsWith(byte[] bytes, byte[] signature) {
        if (bytes.length < signature.length) {
            return false;
        }
        for (int index = 0; index < signature.length; index++) {
            if (bytes[index] != signature[index]) {
                return false;
            }
        }
        return true;
    }

    private ApiException badRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Invalid upload.");
    }

    private enum FileType {
        JPEG("image/jpeg", ".jpg", true, new String[]{".jpg", ".jpeg"}),
        PNG("image/png", ".png", true, new String[]{".png"}),
        WEBP("image/webp", ".webp", true, new String[]{".webp"}),
        PDF("application/pdf", ".pdf", false, new String[]{".pdf"});

        private final String mime;
        private final String extension;
        private final boolean image;
        private final String[] acceptedOriginalExtensions;

        FileType(String mime, String extension, boolean image, String[] acceptedOriginalExtensions) {
            this.mime = mime;
            this.extension = extension;
            this.image = image;
            this.acceptedOriginalExtensions = acceptedOriginalExtensions;
        }

        String mime() {
            return mime;
        }

        String extension() {
            return extension;
        }

        boolean allowedFor(UploadPurpose purpose) {
            return image == (purpose == UploadPurpose.PRODUCT_IMAGE);
        }

        boolean matchesOriginalFilename(String originalFilename) {
            if (originalFilename == null) {
                return false;
            }
            String lower = originalFilename.toLowerCase(java.util.Locale.ROOT);
            for (String accepted : acceptedOriginalExtensions) {
                if (lower.endsWith(accepted)) {
                    return true;
                }
            }
            return false;
        }
    }
}
