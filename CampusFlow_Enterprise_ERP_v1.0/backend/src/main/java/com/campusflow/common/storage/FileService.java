package com.campusflow.common.storage;

import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.crypto.Hashing;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Validated uploads: size limit, extension allow-list and magic-byte sniffing
 * (the client-supplied content type is never trusted). Downloads go through
 * short-lived HMAC-signed URLs so browsers can render images without bearer tokens.
 */
@Service
public class FileService {
    public record StoredFile(UUID documentId, String objectKey, String fileName, String contentType, long size) {}

    private static final Map<String, String> ALLOWED = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("webp", "image/webp"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("txt", "text/plain"));
    public static final Set<String> IMAGE_TYPES = Set.of("png", "jpg", "jpeg", "webp");

    private final ObjectStorage storage;
    private final JdbcClient jdbc;
    private final CampusFlowProperties props;

    public FileService(ObjectStorage storage, JdbcClient jdbc, CampusFlowProperties props) {
        this.storage = storage;
        this.jdbc = jdbc;
        this.props = props;
    }

    public StoredFile store(MultipartFile file, String ownerType, UUID ownerId, String docType, Set<String> allowedExt) {
        try {
            return store(file.getBytes(), file.getOriginalFilename(), ownerType, ownerId, docType, allowedExt);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public StoredFile store(byte[] bytes, String originalName, String ownerType, UUID ownerId, String docType, Set<String> allowedExt) {
        if (bytes.length == 0) throw ApiException.badRequest("The file is empty");
        if (bytes.length > props.storage().maxUploadBytes()) throw ApiException.badRequest("The file exceeds the permitted size");
        String name = sanitize(originalName == null ? "upload" : originalName);
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!ALLOWED.containsKey(ext) || (allowedExt != null && !allowedExt.contains(ext))) {
            throw ApiException.badRequest("File type ." + ext + " is not permitted here");
        }
        if (!magicMatches(ext, bytes)) throw ApiException.badRequest("File content does not match its extension");
        UUID inst = TenantContext.requireInstitutionId();
        UUID docId = UUID.randomUUID();
        String key = inst + "/" + ownerType.toLowerCase() + "/" + ownerId + "/" + docId + "." + ext;
        String contentType = ALLOWED.get(ext);
        storage.put(key, bytes, contentType);
        jdbc.sql("""
                INSERT INTO document_object (id, institution_id, owner_type, owner_id, doc_type, object_key, file_name, content_type, size_bytes, sha256, uploaded_by)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)""")
                .params(docId, inst, ownerType, ownerId, docType, key, name, contentType, (long) bytes.length,
                        Hashing.sha256Hex(bytes), Auth.optional().map(u -> u.userId()).orElse(null))
                .update();
        return new StoredFile(docId, key, name, contentType, bytes.length);
    }

    /** Builds a signed, expiring URL path for an object key. Sample assets resolve to the static frontend. */
    public String signedUrl(String objectKey) {
        if (objectKey == null) return null;
        if (objectKey.startsWith("sample:")) return "/samples/" + objectKey.substring(7);
        long exp = Instant.now().plusSeconds(900).getEpochSecond();
        String sig = Hashing.hmacSha256Hex(props.storage().urlSigningSecret(), objectKey + "|" + exp);
        return "/api/v1/files/signed/" + objectKey + "?exp=" + exp + "&sig=" + sig;
    }

    public boolean verifySignature(String objectKey, long exp, String sig) {
        if (Instant.now().getEpochSecond() > exp) return false;
        return Hashing.constantTimeEquals(Hashing.hmacSha256Hex(props.storage().urlSigningSecret(), objectKey + "|" + exp), sig);
    }

    public ObjectStorage storage() { return storage; }

    static String sanitize(String name) {
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._ -]", "_");
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }

    static boolean magicMatches(String ext, byte[] b) {
        return switch (ext) {
            case "pdf" -> startsWith(b, 0x25, 0x50, 0x44, 0x46);
            case "png" -> startsWith(b, 0x89, 0x50, 0x4E, 0x47);
            case "jpg", "jpeg" -> startsWith(b, 0xFF, 0xD8, 0xFF);
            case "webp" -> b.length > 12 && startsWith(b, 0x52, 0x49, 0x46, 0x46) && b[8] == 'W' && b[9] == 'E';
            case "docx", "pptx", "xlsx" -> startsWith(b, 0x50, 0x4B, 0x03, 0x04);
            case "mp4" -> b.length > 8 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p';
            case "txt" -> { for (int i = 0; i < Math.min(b.length, 512); i++) if (b[i] == 0) yield false; yield true; }
            default -> false;
        };
    }

    private static boolean startsWith(byte[] b, int... sig) {
        if (b.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) if ((b[i] & 0xff) != sig[i]) return false;
        return true;
    }
}
