package com.example.smarthire.service;

import com.example.smarthire.entity.CandidateProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Stores and retrieves resume files on disk.
 *
 * <h2>Three rules this class exists to enforce</h2>
 *
 * <p><b>1. The client's filename never touches the filesystem path.</b> A
 * browser can send any string it likes, including {@code ../../webapps/x}.
 * The stored name is a generated UUID; the original name is kept only to be
 * echoed back as the download filename. {@link #safePath} also re-checks the
 * resolved path stays inside the upload directory, because defence in depth
 * is cheaper than one traversal bug.</p>
 *
 * <p><b>2. Validation happens before anything is written.</b> Size and
 * extension are checked first, so a rejected upload leaves no partial file
 * behind. The declared content type is deliberately <i>not</i> used to decide
 * whether a file is acceptable — it is a string the client chose, and the
 * extension allow-list is what actually constrains what the server will later
 * serve.</p>
 *
 * <p><b>3. Replacing a file leaves no window where the profile points at
 * something that does not exist.</b> The new file is written first, the
 * caller commits the row, and only then is the old file deleted — see
 * {@code ProfileService#saveResume}. Doing it the other way round would mean
 * a rollback leaves a row referencing a file already gone, which is not a
 * failure the user can retry their way out of.</p>
 *
 * <p>Failures to delete are logged rather than thrown: an orphaned file in an
 * uploads directory is untidy, while failing a profile update because cleanup
 * failed would be a real outage caused by housekeeping.</p>
 */
@Service
public class ResumeStorageService {

    private static final Logger log = LoggerFactory.getLogger(ResumeStorageService.class);

    /**
     * Extensions that may be uploaded.
     *
     * <p>An allow-list rather than a block-list. A block-list must be updated
     * the day someone invents a dangerous type nobody thought of; an
     * allow-list fails closed, and anything in it is something a recruiting
     * site would plausibly be asked to store anyway.</p>
     */
    static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "doc", "docx", "txt", "rtf");

    private final Path uploadDir;
    private final long maxBytes;

    public ResumeStorageService(@Value("${app.resume.upload-dir:${app.upload-dir:uploads}}") String uploadDir,
                                @Value("${app.resume.max-bytes:5242880}") long maxBytes) {
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
    }

    /** The validated, generated name under which a file should be recorded. */
    public record StoredResume(String storedName, String originalName,
                               String contentType, long sizeBytes) {}

    /**
     * Writes the file and returns the metadata to persist with it.
     *
     * @throws IllegalArgumentException if the upload is empty, oversized, has
     *         no filename, or is not an allowed type — all of which are
     *         client mistakes, so 400 is the right answer rather than 500.
     */
    public StoredResume store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file was uploaded");
        }
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException(
                    "Resume is larger than the " + (maxBytes / (1024 * 1024)) + " MB limit");
        }

        String originalName = safeDisplayName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        if (extension.isEmpty()) {
            throw new IllegalArgumentException(
                    "Resume must have a file extension (.pdf, .doc, .docx, .txt or .rtf)");
        }
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                    "Unsupported file type '.%s'. Allowed: %s"
                            .formatted(extension, String.join(", ", ALLOWED_EXTENSIONS)));
        }

        Files.createDirectories(uploadDir);
        String storedName = UUID.randomUUID() + "." + extension;
        Path destination = safePath(storedName);

        // REPLACE_EXISTING cannot trigger here — the name is unique — but
        // leaving the default (FAIL) would make a UUID collision a 500 rather
        // than an overwrite of a file nobody can name.
        Files.copy(file.getInputStream(), destination, StandardCopyOption.REPLACE_EXISTING);

        return new StoredResume(storedName, originalName,
                declaredContentType(file, extension), file.getSize());
    }

    /**
     * Resolves a stored name to a file, refusing anything outside the
     * upload directory.
     *
     * @throws IllegalArgumentException when the name escapes the directory.
     *         Thrown as an argument error rather than a 404 because the only
     *         way to reach this is a name that did not come from this class.
     */
    public Path resolve(String storedName) {
        Path resolved = safePath(storedName);
        if (!Files.isRegularFile(resolved)) {
            throw new IllegalArgumentException("Resume file is no longer available");
        }
        return resolved;
    }

    /** Reads the file as a Spring {@link Resource}, for streaming a download. */
    public Resource load(String storedName) throws IOException {
        return new UrlResource(resolve(storedName).toUri());
    }

    /**
     * Best-effort removal. Never throws — see the class javadoc.
     *
     * @return true if the file was absent or is now gone.
     */
    public boolean delete(String storedName) {
        if (storedName == null || storedName.isBlank()) {
            return true;
        }
        try {
            Files.deleteIfExists(safePath(storedName));
            return true;
        } catch (Exception failed) {
            log.warn("Could not delete resume file {} from {}: {}",
                    storedName, uploadDir, failed.getMessage());
            return false;
        }
    }

    /** Attaches a stored file's metadata to the profile it belongs to. */
    public void attach(CandidateProfile profile, StoredResume stored) {
        profile.setResumeStoredName(stored.storedName());
        profile.setResumeOriginalName(stored.originalName());
        profile.setResumeContentType(stored.contentType());
        profile.setResumeSizeBytes(stored.sizeBytes());
        profile.setResumeUploadedAt(LocalDateTime.now());
    }

    /** Clears all five metadata columns together — they are one fact. */
    public void detach(CandidateProfile profile) {
        profile.setResumeStoredName(null);
        profile.setResumeOriginalName(null);
        profile.setResumeContentType(null);
        profile.setResumeSizeBytes(null);
        profile.setResumeUploadedAt(null);
    }

    /** True only when every column needed to serve a download is present. */
    public boolean isAttached(CandidateProfile profile) {
        return profile.getResumeStoredName() != null
                && !profile.getResumeStoredName().isBlank();
    }

    /**
     * The name shown to the user and echoed as the download filename.
     *
     * <p>Path separators are stripped rather than rejected: a candidate who
     * selected {@code C:\Users\me\resume.pdf} on one platform, or a browser
     * that reported a full path (several still do), means no harm, and
     * rejecting their upload over a harmless artefact of their OS would be
     * worse than quietly keeping just the final segment.</p>
     */
    static String safeDisplayName(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("The upload did not include a filename");
        }
        // Take the last segment after either separator, then drop any
        // remaining control characters.
        String name = raw.replace('\\', '/');
        int lastSlash = name.lastIndexOf('/');
        name = lastSlash >= 0 ? name.substring(lastSlash + 1) : name;
        name = name.replaceAll("[\\p{Cntrl}]", "").trim();

        if (name.isEmpty()) {
            throw new IllegalArgumentException("The upload did not include a filename");
        }
        if (name.equals(".") || name.equals("..")) {
            throw new IllegalArgumentException("The filename is not valid");
        }
        // Defensive: the DB column is VARCHAR(255).
        if (name.length() > 255) {
            name = name.substring(name.length() - 255);
        }
        return name;
    }

    /** Lower-cased extension without the dot; empty when there is none. */
    static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * A content type worth sending back on download.
     *
     * <p>Falls back to a guessed type when the browser reported
     * {@code application/octet-stream} — which every browser does for at
     * least one of these formats — because handing that to the client would
     * make it download a PDF as a binary blob with no preview.</p>
     */
    static String declaredContentType(MultipartFile file, String extension) {
        String declared = file.getContentType();
        if (declared == null || declared.isBlank()
                || declared.equals("application/octet-stream")) {
            return switch (extension) {
                case "pdf" -> "application/pdf";
                case "doc" -> "application/msword";
                case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                case "rtf" -> "application/rtf";
                default -> "text/plain";
            };
        }
        return declared;
    }

    /**
     * Resolves a name inside the upload directory, rejecting escapes.
     *
     * <p>{@code normalize()} collapses {@code ..} <i>before</i> the prefix
     * check — checking first and normalising after would be the bug, since
     * {@code uploads/../../etc/passwd} passes a naive
     * {@code startsWith("uploads")} comparison unnormalised.</p>
     */
    private Path safePath(String name) {
        Path resolved = uploadDir.resolve(name).normalize();
        if (!resolved.startsWith(uploadDir)) {
            throw new IllegalArgumentException("Invalid file name");
        }
        return resolved;
    }
}
