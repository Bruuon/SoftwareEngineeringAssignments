package elm.shop.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
public class ImageResourceConfig implements WebMvcConfigurer {
    private final String uploadDirectory;

    public ImageResourceConfig(
            @Value("${elm.upload.directory:uploads/images}") String uploadDirectory) {
        this.uploadDirectory = uploadDirectory;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location =
                Paths.get(uploadDirectory).toAbsolutePath().normalize().toUri().toString();
        // 目录在第一次上传时才创建。补上末尾的斜线，让 Spring 始终按目录解析图片。
        if (!location.endsWith("/")) {
            location += "/";
        }
        registry.addResourceHandler("/uploads/images/**").addResourceLocations(location);
    }
}
