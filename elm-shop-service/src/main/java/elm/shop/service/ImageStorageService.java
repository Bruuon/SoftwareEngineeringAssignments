package elm.shop.service;

import java.io.InputStream;

public interface ImageStorageService {
    String store(String filename, String contentType, long size, InputStream content);
}
