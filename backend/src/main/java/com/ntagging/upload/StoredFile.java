package com.ntagging.upload;

import java.nio.file.Path;

/** 存储层返回的公共 URL 与规范化磁盘位置。 */
public record StoredFile(String url, Path path) {
}
