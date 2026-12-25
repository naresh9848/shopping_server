package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.common.UploadResponse;
import com.ecommerce.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Image upload service. Uses S3-compatible object storage (Neon Object Storage; configured via
 * AWS_ENDPOINT_URL_S3, AWS_REGION, AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY and APP_S3_BUCKET)
 * when those are set, then Cloudinary signed uploads when {@code app.cloudinary.*} is configured,
 * otherwise stores files on the local filesystem under {@code app.upload-dir} and serves them
 * from {@code /uploads/{filename}}.
 */
@ApplicationScoped
public class UploadService {

    private static final Logger LOG = Logger.getLogger(UploadService.class);
    public static final long MAX_FILE_BYTES = 5L * 1024 * 1024;

    private static final Set<String> IMAGE_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif", "image/svg+xml");

    @Inject
    AppProperties properties;

    @Inject
    ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public UploadResponse uploadImage(byte[] data, String originalFilename, String contentType) {
        if (data == null || data.length == 0) {
            throw ApiException.badRequest("FILE_REQUIRED", "Please select an image to upload");
        }
        if (data.length > MAX_FILE_BYTES) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "Image must be 5 MB or smaller");
        }
        String safeContentType = contentType == null ? "" : contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        String ext = extensionFor(originalFilename, safeContentType);
        if (ext == null && originalFilename != null) {
            String name = originalFilename.trim();
            int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
            if (slash >= 0) {
                name = name.substring(slash + 1);
            }
            int dot = name.lastIndexOf('.');
            if (dot > 0) {
                // An explicit extension that is not an allowed image type is always rejected, even if the
                // client claims an image content type for the multipart part.
                throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "Only JPG, PNG, WEBP, GIF and SVG images are allowed");
            }
        }
        if (!IMAGE_CONTENT_TYPES.contains(safeContentType) && ext == null) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "Only JPG, PNG, WEBP, GIF and SVG images are allowed");
        }
        if (ext == null) {
            ext = switch (safeContentType) {
                case "image/jpeg" -> "jpg";
                case "image/png" -> "png";
                case "image/webp" -> "webp";
                case "image/gif" -> "gif";
                case "image/svg+xml" -> "svg";
                default -> throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "Only JPG, PNG, WEBP, GIF and SVG images are allowed");
            };
        }
        if (isS3Configured()) {
            try {
                return uploadToS3(data, safeContentType, ext);
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                LOG.warnf("S3 upload failed (%s); falling back to local storage", e.getMessage());
            }
        }
        if (isCloudinaryConfigured()) {
            try {
                return uploadToCloudinary(data, originalFilename, safeContentType, ext);
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                LOG.warnf("Cloudinary upload failed (%s); falling back to local storage", e.getMessage());
            }
        }
        return storeLocally(data, ext);
    }

    public boolean isCloudinaryConfigured() {
        var c = properties.cloudinary();
        return c != null && notBlank(c.cloudName().orElse(null)) && notBlank(c.apiKey().orElse(null)) && notBlank(c.apiSecret().orElse(null));
    }

    public boolean isS3Configured() {
        return notBlank(env("AWS_ENDPOINT_URL_S3")) && notBlank(env("AWS_REGION"))
                && notBlank(env("AWS_ACCESS_KEY_ID")) && notBlank(env("AWS_SECRET_ACCESS_KEY"))
                && notBlank(env("APP_S3_BUCKET"));
    }

    private UploadResponse uploadToS3(byte[] data, String contentType, String ext) throws Exception {
        String endpoint = env("AWS_ENDPOINT_URL_S3");
        String region = env("AWS_REGION");
        String accessKey = env("AWS_ACCESS_KEY_ID");
        String secretKey = env("AWS_SECRET_ACCESS_KEY");
        String bucket = env("APP_S3_BUCKET");
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        String key = "uploads/" + filename;
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .build();
        s3Client(endpoint, region, accessKey, secretKey).putObject(request, RequestBody.fromBytes(data));
        String url = publicUploadUrl(endpoint, bucket, key);
        return new UploadResponse(url, "s3");
    }

    private S3Client s3Client(String endpoint, String region, String accessKey, String secretKey) {
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .forcePathStyle(true)
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .build();
    }

    private String publicUploadUrl(String endpoint, String bucket, String key) {
        return endpoint.replaceAll("/+$", "") + "/" + bucket + "/" + key;
    }

    private UploadResponse storeLocally(byte[] data, String ext) {
        try {
            Path base = Paths.get(properties.uploadDir()).toAbsolutePath().normalize();
            Files.createDirectories(base);
            String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;
            Path target = base.resolve(filename).normalize();
            if (!target.startsWith(base)) {
                throw ApiException.badRequest("INVALID_FILENAME", "Invalid file name");
            }
            Files.write(target, data);
            return new UploadResponse("/uploads/" + filename, "local");
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            LOG.error("Failed to store uploaded image", e);
            throw ApiException.serviceUnavailable("UPLOAD_FAILED", "Could not store the uploaded image. Please try again.");
        }
    }

    private UploadResponse uploadToCloudinary(byte[] data, String originalFilename, String contentType, String ext) throws Exception {
        var cfg = properties.cloudinary();
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String folder = notBlank(cfg.folder()) ? cfg.folder() : "vv-boutique";
        String toSign = "folder=" + folder + "&timestamp=" + timestamp + cfg.apiSecret().orElse("");
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        String signature = HexFormat.of().formatHex(sha1.digest(toSign.getBytes(StandardCharsets.UTF_8)));

        String boundary = "----VVBoutiqueBoundary" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeField(body, boundary, "api_key", cfg.apiKey().orElse(""));
        writeField(body, boundary, "timestamp", timestamp);
        writeField(body, boundary, "folder", folder);
        writeField(body, boundary, "signature", signature);
        String filename = (originalFilename == null || originalFilename.isBlank() ? "upload" : originalFilename.replaceAll("[^A-Za-z0-9._-]", "_"));
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "." + ext + "\"\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Type: " + (contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        URI uri = URI.create("https://api.cloudinary.com/v1_1/" + cfg.cloudName().orElse("") + "/image/upload");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            LOG.warnf("Cloudinary returned HTTP %d", response.statusCode());
            throw ApiException.serviceUnavailable("UPLOAD_FAILED", "Image upload failed. Please try again.");
        }
        JsonNode json = objectMapper.readTree(response.body());
        String url = json.path("secure_url").asText(null);
        if (url == null || url.isBlank()) {
            throw ApiException.serviceUnavailable("UPLOAD_FAILED", "Image upload failed. Please try again.");
        }
        return new UploadResponse(url, "cloudinary");
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    public Path resolveLocalFile(String filename) {
        if (filename == null || !filename.matches("^[A-Za-z0-9_-]+\\.(jpg|jpeg|png|webp|gif|svg)$")) {
            throw ApiException.notFound("FILE_NOT_FOUND", "File not found");
        }
        Path base = Paths.get(properties.uploadDir()).toAbsolutePath().normalize();
        Path target = base.resolve(filename).normalize();
        if (!target.startsWith(base) || !Files.isRegularFile(target)) {
            throw ApiException.notFound("FILE_NOT_FOUND", "File not found");
        }
        return target;
    }

    public static String detectContentType(String filename) {
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        return "image/jpeg";
    }

    private static String extensionFor(String filename, String contentType) {
        if (filename == null) {
            return null;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "jpg";
        if (lower.endsWith(".png")) return "png";
        if (lower.endsWith(".webp")) return "webp";
        if (lower.endsWith(".gif")) return "gif";
        if (lower.endsWith(".svg")) return "svg";
        return null;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String env(String name) {
        String v = System.getenv(name);
        return v == null ? null : v;
    }
}
