package elm.service.impl;

import elm.common.exception.BusinessException;
import elm.common.exception.ParamException;
import elm.service.ImageStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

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

@Service
public class LocalImageStorageService implements ImageStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS =
            new HashSet<>(Arrays.asList("jpg", "jpeg", "png", "webp"));

    private static final Set<String> ALLOWED_CONTENT_TYPES =
            new HashSet<>(Arrays.asList("image/jpeg", "image/png", "image/webp"));

    @Value("${elm.upload.directory:uploads/images}")
    private String uploadDirectory;

    @Value("${elm.upload.max-size:5242880}")
    private long maxSize;

    @Override
    public String store(MultipartFile file) {
        validateFile(file);

        String extension = extensionOf(file.getOriginalFilename());
        validateImageHeader(file, extension);

        String filename = UUID.randomUUID().toString() + "." + extension;
        Path root = Paths.get(uploadDirectory).toAbsolutePath().normalize();
        Path target = root.resolve(filename).normalize();

        if (!target.startsWith(root)) {
            throw new ParamException("图片文件名非法");
        }

        try {
            Files.createDirectories(root);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException exception) {
            throw new BusinessException("图片保存失败");
        }

        return "/uploads/images/" + filename;
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ParamException("图片文件不能为空");
        }
        if (file.getSize() > maxSize) {
            throw new ParamException("图片大小不能超过5MB");
        }
        String extension = extensionOf(file.getOriginalFilename());
        String contentType = file.getContentType();
        if (!ALLOWED_EXTENSIONS.contains(extension)
                || contentType == null
                || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new ParamException("仅支持 jpg、jpeg、png、webp 图片");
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

    private void validateImageHeader(MultipartFile file, String extension) {
        byte[] header = new byte[12];
        int read;
        try (InputStream inputStream = file.getInputStream()) {
            read = inputStream.read(header);
        } catch (IOException exception) {
            throw new ParamException("图片文件无法读取");
        }

        boolean valid;
        if ("png".equals(extension)) {
            valid = read >= 4
                    && (header[0] & 0xFF) == 0x89
                    && header[1] == 0x50
                    && header[2] == 0x4E
                    && header[3] == 0x47;
        } else if ("jpg".equals(extension) || "jpeg".equals(extension)) {
            valid = read >= 2
                    && (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8;
        } else if ("webp".equals(extension)) {
            valid = read >= 12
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
