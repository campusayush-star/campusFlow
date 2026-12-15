package com.campusflow.common.storage;

import com.campusflow.common.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {
    private final FileService files;

    public FileController(FileService files) { this.files = files; }

    /** Serves an object only when the URL carries a valid, unexpired signature. */
    @GetMapping("/signed/**")
    public ResponseEntity<InputStreamResource> signed(HttpServletRequest request, @RequestParam long exp, @RequestParam String sig) {
        String key = request.getRequestURI().substring(request.getRequestURI().indexOf("/signed/") + 8);
        if (key.contains("..") || !files.verifySignature(key, exp, sig)) throw ApiException.forbidden("Link expired or invalid");
        MediaType type = MediaTypeFactory.getMediaType(key).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", type.getType().equals("image") ? "inline" : "attachment")
                .body(new InputStreamResource(files.storage().get(key)));
    }
}
