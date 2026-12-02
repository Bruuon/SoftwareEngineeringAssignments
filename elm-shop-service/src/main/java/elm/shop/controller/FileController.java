package elm.shop.controller;

import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.ParamException;
import elm.shop.service.ImageStorageService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

@RestController
@RequiredArgsConstructor
public class FileController {

    private final ImageStorageService imageStorageService;

    @PostMapping("/api/v1/files/images")
    public ResponseEntity<Result<String>> uploadImage(@RequestParam("file") MultipartFile file) {
        UserContext.requireRole(UserRole.MERCHANT, "仅商家可操作");

        try (InputStream content = file.getInputStream()) {
            String url =
                    imageStorageService.store(
                            file.getOriginalFilename(),
                            file.getContentType(),
                            file.getSize(),
                            content);
            return ResponseEntity.ok(Result.success(url));
        } catch (IOException error) {
            throw new ParamException("图片文件无法读取");
        }
    }
}
