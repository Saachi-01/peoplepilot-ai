package com.peoplepilot.integrations;

import org.springframework.web.multipart.MultipartFile;

public interface DocumentStorageProvider {

    StoredDocument store(String organizationId, String employeeId, MultipartFile file);

    StoredDocument storeBytes(String organizationId, String employeeId, String fileName, String mimeType, byte[] bytes);

    byte[] load(String storageKey);

    String providerMode();

    record StoredDocument(
            String storageKey,
            String sanitizedFileName,
            String mimeType,
            long fileSizeBytes,
            String sha256Checksum
    ) {
    }
}
