package com.peoplepilot.integrations;

import com.peoplepilot.common.exception.ApiException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

/**
 * [DEMO LOCAL STORAGE ADAPTER]
 * Stores uploaded employee documents on local filesystem for local/demo runs.
 * Replace with MinIO S3 adapter when MINIO_ENDPOINT credentials are configured.
 */
@Component
public class LocalDemoStorageProvider implements DocumentStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalDemoStorageProvider.class);
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg", "docx");
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );

    private final Path baseDir;

    public LocalDemoStorageProvider(
            @Value("${peoplepilot.storage.local-dir:./storage}") String localDir
    ) {
        this.baseDir = Paths.get(localDir).toAbsolutePath().normalize();
    }

    @Override
    public StoredDocument store(String organizationId, String employeeId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE", "Uploaded file must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "File size exceeds 10 MB limit");
        }
        try {
            return storeBytes(
                    organizationId,
                    employeeId,
                    file.getOriginalFilename(),
                    file.getContentType(),
                    file.getBytes()
            );
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "Failed to store uploaded document");
        }
    }

    @Override
    public StoredDocument storeBytes(String organizationId, String employeeId, String fileName, String mimeType, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE", "Uploaded file must not be empty");
        }
        if (bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "File size exceeds 10 MB limit");
        }

        String rawName = fileName == null ? "document.pdf" : fileName;
        String safeFileName = Paths.get(rawName).getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
        String ext = extractExtension(safeFileName);
        String contentType = mimeType == null ? "" : mimeType.toLowerCase();

        if (!ALLOWED_EXTENSIONS.contains(ext) || !ALLOWED_MIME_TYPES.contains(contentType)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "UNSUPPORTED_FILE_TYPE",
                    "Allowed types: PDF, PNG, JPEG, DOCX with matching MIME type"
            );
        }

        try {
            String checksum = sha256Hex(bytes);
            String storageKey = organizationId + "/" + employeeId + "/" + UUID.randomUUID() + "-" + safeFileName;
            Path target = baseDir.resolve(storageKey).normalize();
            if (!target.startsWith(baseDir)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "Invalid storage path");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
            log.info("[MOCK DEMO STORAGE] Stored document {} ({} bytes)", storageKey, bytes.length);
            return new StoredDocument(storageKey, safeFileName, contentType, bytes.length, checksum);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "Failed to store uploaded document");
        }
    }

    @Override
    public byte[] load(String storageKey) {
        try {
            Path target = baseDir.resolve(storageKey).normalize();
            if (!target.startsWith(baseDir) || !Files.exists(target)) {
                throw new ResourceNotFoundException("Stored document binary not found");
            }
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "Failed to read stored document");
        }
    }

    @Override
    public String providerMode() {
        return "MOCK_DEMO_LOCAL_STORAGE";
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase();
    }

    private String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
