package elm.controller;

import elm.common.BaseContext;
import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.service.ImageStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class FileController {

    @Autowired
    private ImageStorageService imageStorageService;

    @PostMapping("/api/v1/files/images")
    public ResponseEntity<Result<String>> uploadImage(
            @RequestParam("file") MultipartFile file) {
        LoginUser loginUser = BaseContext.getCurrentUser();
        if (loginUser == null || loginUser.getRole() != UserRole.MERCHANT) {
            throw new ForbiddenException("仅商家可操作");
        }

        String url = imageStorageService.store(file);
        return ResponseEntity.ok(Result.success(url));
    }
}
