package com.rainan.ledger.service;

import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.vo.ReceiptUploadVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class ReceiptStorageService {

    public static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Pattern SAFE_FILENAME_PATTERN =
            Pattern.compile("^u([1-9][0-9]*)_[0-9a-f]{32}\\.(jpg|jpeg|png|webp)$");

    private final Path uploadRoot;

    public ReceiptStorageService(@Value("${ledger.upload.dir:./uploads/receipts}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public record ReceiptResource(Resource resource, MediaType mediaType, String filename) {
    }

    public ReceiptUploadVO store(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择要上传的消费凭证图片");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(400, "消费凭证图片大小不能超过 5MB");
        }

        String extension = resolveExtension(file.getOriginalFilename(), file.getContentType());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(400, "仅支持 jpg、jpeg、png、webp 格式的图片");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            log.error("Failed to read uploaded receipt file", e);
            throw new BusinessException(500, "读取上传文件失败，请重试");
        }
        if (bytes.length == 0) {
            throw new BusinessException(400, "请选择要上传的消费凭证图片");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            throw new BusinessException(400, "消费凭证图片大小不能超过 5MB");
        }

        String detectedFormat = detectImageFormat(bytes);
        if (detectedFormat == null || !matchesExtension(detectedFormat, extension)) {
            throw new BusinessException(400, "文件内容与图片格式不匹配，仅支持 jpg/jpeg/png/webp");
        }

        String filename = "u" + userId + "_" + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path target = resolveSafeTarget(userId, filename);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException e) {
            log.error("Failed to persist receipt file {}", target, e);
            throw new BusinessException(500, "保存消费凭证失败，请稍后重试");
        }
        return new ReceiptUploadVO(filename, "/api/v1/records/receipts/" + filename);
    }

    /**
     * 校验账单关联的 receiptPath 格式合法、归属当前用户且本地文件存在；为空返回 null。
     */
    public String validateOwnedReceipt(Long userId, String receiptPath) {
        if (receiptPath == null || receiptPath.isBlank()) {
            return null;
        }
        String trimmed = receiptPath.trim();
        parseAndVerifyOwner(userId, trimmed, "无权关联他人的消费凭证");
        Path target = resolveSafeTarget(userId, trimmed);
        if (!Files.isRegularFile(target)) {
            throw new BusinessException(400, "消费凭证文件不存在，请重新上传");
        }
        return trimmed;
    }

    /**
     * 鉴权读取当前用户本人的消费凭证图片。
     */
    public ReceiptResource loadOwnedReceipt(Long userId, String filename) {
        String ext = parseAndVerifyOwner(userId, filename, "无权访问该消费凭证");
        Path target = resolveSafeTarget(userId, filename);
        if (!Files.isRegularFile(target)) {
            throw new BusinessException(404, "消费凭证不存在");
        }
        try {
            byte[] bytes = Files.readAllBytes(target);
            return new ReceiptResource(new ByteArrayResource(bytes), mediaTypeForExtension(ext), filename);
        } catch (IOException e) {
            log.error("Failed to read receipt file {}", target, e);
            throw new BusinessException(500, "读取消费凭证失败");
        }
    }

    /**
     * 清理本地消费凭证文件（静默忽略不存在或非法路径，防止主流程回滚）。
     */
    public void deleteIfExists(String receiptPath) {
        if (receiptPath == null || receiptPath.isBlank()) {
            return;
        }
        Matcher matcher = SAFE_FILENAME_PATTERN.matcher(receiptPath.trim());
        if (!matcher.matches()) {
            return;
        }
        long ownerId = Long.parseLong(matcher.group(1));
        Path target = resolveSafeTarget(ownerId, receiptPath.trim());
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("Failed to delete receipt file {}", target, e);
        }
    }

    private String parseAndVerifyOwner(Long currentUserId, String filename, String forbiddenMessage) {
        if (filename == null || filename.isBlank()
                || filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            throw new BusinessException(400, "消费凭证文件名不合法");
        }
        Matcher matcher = SAFE_FILENAME_PATTERN.matcher(filename);
        if (!matcher.matches()) {
            throw new BusinessException(400, "消费凭证文件名不合法");
        }
        long ownerId = Long.parseLong(matcher.group(1));
        if (!currentUserId.equals(ownerId)) {
            throw new BusinessException(403, forbiddenMessage);
        }
        return matcher.group(2);
    }

    private Path resolveSafeTarget(Long userId, String filename) {
        Path userDir = uploadRoot.resolve("u" + userId).normalize();
        if (!userDir.startsWith(uploadRoot)) {
            throw new BusinessException(400, "非法的存储路径");
        }
        Path target = userDir.resolve(filename).normalize();
        if (!target.startsWith(userDir)) {
            throw new BusinessException(400, "非法的凭证路径");
        }
        return target;
    }

    private String resolveExtension(String originalFilename, String contentType) {
        if (originalFilename != null) {
            String trimmed = originalFilename.trim();
            if (trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\")) {
                throw new BusinessException(400, "上传文件名不合法");
            }
            int dot = trimmed.lastIndexOf('.');
            if (dot >= 0 && dot < trimmed.length() - 1) {
                return trimmed.substring(dot + 1).toLowerCase(Locale.ROOT);
            }
        }
        if (contentType != null) {
            String ct = contentType.toLowerCase(Locale.ROOT);
            if (ct.contains("jpeg") || ct.contains("jpg")) {
                return "jpg";
            }
            if (ct.contains("png")) {
                return "png";
            }
            if (ct.contains("webp")) {
                return "webp";
            }
        }
        return "";
    }

    private String detectImageFormat(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "png";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private boolean matchesExtension(String detectedFormat, String extension) {
        return switch (detectedFormat) {
            case "jpeg" -> "jpg".equals(extension) || "jpeg".equals(extension);
            case "png" -> "png".equals(extension);
            case "webp" -> "webp".equals(extension);
            default -> false;
        };
    }

    private MediaType mediaTypeForExtension(String ext) {
        return switch (ext) {
            case "png" -> MediaType.IMAGE_PNG;
            case "webp" -> MediaType.parseMediaType("image/webp");
            default -> MediaType.IMAGE_JPEG;
        };
    }
}
