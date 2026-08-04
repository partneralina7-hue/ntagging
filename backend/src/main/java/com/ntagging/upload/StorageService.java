package com.ntagging.upload;

import org.springframework.core.io.Resource;

/** 文件存储隔离边界，未来 S3 兼容实现可替换本地实现而不改变上传校验。 */
public interface StorageService {

    StoredFile store(byte[] content, UploadPurpose purpose, String extension);

    Resource load(String folder, String filename);
}
