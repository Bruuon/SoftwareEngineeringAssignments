package elm.shop.service.impl;

import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.shop.service.ImageStorageService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

@Service
@lombok.extern.slf4j.Slf4j
public class LocalImageStorageService implements ImageStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS =
            new HashSet<>(Arrays.asList("jpg", "jpeg", "png", "webp"));

    private static final Set<String> ALLOWED_CONTENT_TYPES =
            new HashSet<>(Arrays.asList("image/jpeg", "image/png", "image/webp"));

    private final Path root;
    private final long maxSize;
    private final Supplier<UUID> imageIds;

    public LocalImageStorageService(
            @Value("${elm.upload.directory:uploads/images}") String uploadDirectory,
            @Value("${elm.upload.max-size:5242880}") long maxSize,
            Supplier<UUID> imageIds) {
        this.root = Paths.get(uploadDirectory).toAbsolutePath().normalize();
        this.maxSize = maxSize;
        this.imageIds = imageIds;
    }

    @Override
    public String store(String originalName, String contentType, long size, InputStream content) {
        if (size <= 0) {
            throw new ParamException("图片文件不能为空");
        }
        if (size > maxSize) {
            throw new ParamException("图片大小不能超过5MB");
        }
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)
                || contentType == null
                || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new ParamException("仅支持 jpg、jpeg、png、webp 图片");
        }

        BufferedInputStream image = new BufferedInputStream(content);
        validateImageHeader(image, extension);
        String filename = imageIds.get() + "." + extension;
        Path temp = null;
        try {
            Files.createDirectories(root);
            temp = Files.createTempFile(root, ".upload-", ".tmp");
            Files.copy(image, temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, root.resolve(filename));
            return "/uploads/images/" + filename;
        } catch (IOException error) {
            log.error("写入上传目录 {} 失败", root, error);
            throw new BusinessException("图片保存失败");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException error) {
                    log.warn("无法清理未完成的图片文件 {}", temp, error);
                }
            }
        }
    }

    private String extensionOf(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == originalFilename.length() - 1) {
            return "";
        }
        return originalFilename.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private void validateImageHeader(BufferedInputStream image, String extension) {
        byte[] header = new byte[12];
        int read;
        try {
            image.mark(header.length);
            read = image.readNBytes(header, 0, header.length);
            image.reset();
        } catch (IOException exception) {
            throw new ParamException("图片文件无法读取");
        }

        boolean valid;
        if ("png".equals(extension)) {
            valid =
                    read >= 4
                            && (header[0] & 0xFF) == 0x89
                            && header[1] == 0x50
                            && header[2] == 0x4E
                            && header[3] == 0x47;
        } else if ("jpg".equals(extension) || "jpeg".equals(extension)) {
            valid = read >= 2 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8;
        } else if ("webp".equals(extension)) {
            valid =
                    read >= 12
                            && header[0] == 0x52
                            && header[1] == 0x49
                            && header[2] == 0x46
                            && header[3] == 0x46
                            && header[8] == 0x57
                            && header[9] == 0x45
                            && header[10] == 0x42
                            && header[11] == 0x50;
        } else {
            valid = false;
        }

        if (!valid) {
            throw new ParamException("仅支持 jpg、jpeg、png、webp 图片");
        }
    }
}
