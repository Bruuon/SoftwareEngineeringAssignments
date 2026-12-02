package elm.shop.domain;

import static elm.shop.domain.CatalogStatus.*;

import elm.common.exception.ParamException;
import elm.shop.dto.CreateProductDTO;
import elm.shop.dto.ProductFlavorDTO;
import elm.shop.dto.UpdateProductDTO;

import java.math.BigDecimal;
import java.util.List;

public final class ProductValidation {

    private ProductValidation() {}

    public static void validateCreate(Long merchantId, Long shopId, CreateProductDTO dto) {
        if (dto == null) {
            throw new ParamException("商品信息不能为空");
        }

        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (shopId == null) {
            throw new ParamException("店铺ID不能为空");
        }

        if (dto.getCategoryId() == null) {
            throw new ParamException("商品分类不能为空");
        }

        if (dto.getName() == null || dto.getName().trim().isEmpty()) {
            throw new ParamException("商品名称不能为空");
        }
        if (dto.getName().trim().length() > 100) {
            throw new ParamException("商品名称长度不能超过100个字符");
        }
        if (dto.getPrice() == null) {
            throw new ParamException("商品价格不能为空");
        }
        validateFields(
                dto.getName(),
                dto.getPrice(),
                dto.getStock(),
                dto.getStatus(),
                dto.getImage(),
                dto.getDescription(),
                dto.getFlavors());
    }

    public static void validateUpdate(Long merchantId, Long productId, UpdateProductDTO dto) {
        if (dto == null) {
            throw new ParamException("商品信息不能为空");
        }

        if (merchantId == null) {
            throw new ParamException("商家ID不能为空");
        }

        if (productId == null) {
            throw new ParamException("商品ID不能为空");
        }

        boolean noFieldProvided =
                dto.getCategoryId() == null
                        && dto.getName() == null
                        && dto.getPrice() == null
                        && dto.getStock() == null
                        && dto.getImage() == null
                        && dto.getDescription() == null
                        && dto.getStatus() == null
                        && dto.getFlavors() == null;

        if (noFieldProvided) {
            throw new ParamException("至少提供一个需要修改的商品字段");
        }

        validateFields(
                dto.getName(),
                dto.getPrice(),
                dto.getStock(),
                dto.getStatus(),
                dto.getImage(),
                dto.getDescription(),
                dto.getFlavors());
    }

    private static void validateFields(
            String name,
            BigDecimal price,
            Integer stock,
            Integer status,
            String image,
            String description,
            List<ProductFlavorDTO> flavors) {
        if (name != null) {
            if (name.trim().isEmpty()) {
                throw new ParamException("商品名称不能为空");
            }

            if (name.trim().length() > 100) {
                throw new ParamException("商品名称长度不能超过100个字符");
            }
        }

        if (price != null && price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ParamException("商品价格必须大于0");
        }

        if (stock != null && stock < 0) {
            throw new ParamException("商品库存不能小于0");
        }

        if (status != null && status != OFF_SALE && status != ON_SALE) {
            throw new ParamException("商品状态只能为0或1");
        }

        if (image != null && image.length() > 255) {
            throw new ParamException("商品图片地址长度不能超过255个字符");
        }

        if (description != null && description.length() > 500) {
            throw new ParamException("商品描述长度不能超过500个字符");
        }

        if (flavors != null) {
            validateProductFlavors(flavors);
        }
    }

    private static void validateProductFlavors(List<ProductFlavorDTO> flavors) {
        if (flavors == null || flavors.isEmpty()) {
            return;
        }

        for (ProductFlavorDTO flavor : flavors) {
            if (flavor == null) {
                throw new ParamException("商品口味不能为空");
            }

            if (flavor.getName() == null || flavor.getName().trim().isEmpty()) {
                throw new ParamException("口味名称不能为空");
            }

            if (flavor.getName().trim().length() > 50) {
                throw new ParamException("口味名称长度不能超过50个字符");
            }

            if (flavor.getValue() == null || flavor.getValue().trim().isEmpty()) {
                throw new ParamException("口味选项不能为空");
            }

            if (flavor.getValue().length() > 255) {
                throw new ParamException("口味选项长度不能超过255个字符");
            }
        }
    }
}
