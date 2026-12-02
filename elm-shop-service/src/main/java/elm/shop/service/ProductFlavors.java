package elm.shop.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.common.exception.BusinessException;
import elm.shop.dto.ProductFlavorDTO;
import elm.shop.entity.DishFlavor;
import elm.shop.mapper.DishFlavorMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductFlavors {
    private final DishFlavorMapper dishFlavorMapper;

    public List<ProductFlavorDTO> save(Long dishId, List<ProductFlavorDTO> flavors) {

        List<ProductFlavorDTO> flavorResponses = new ArrayList<>();

        if (flavors == null || flavors.isEmpty()) {
            return flavorResponses;
        }

        for (ProductFlavorDTO flavor : flavors) {
            DishFlavor dishFlavor = new DishFlavor();
            dishFlavor.setDishId(dishId);
            dishFlavor.setName(flavor.getName().trim());
            dishFlavor.setValue(flavor.getValue().trim());

            int affectedRows = dishFlavorMapper.insert(dishFlavor);

            if (affectedRows != 1) {
                throw new BusinessException("商品口味保存失败");
            }

            flavorResponses.add(ProductFlavorDTO.from(dishFlavor));
        }

        return flavorResponses;
    }

    public void delete(Long dishId) {
        LambdaQueryWrapper<DishFlavor> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DishFlavor::getDishId, dishId);
        dishFlavorMapper.delete(wrapper);
    }

    public List<ProductFlavorDTO> list(Long dishId) {
        LambdaQueryWrapper<DishFlavor> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DishFlavor::getDishId, dishId).orderByAsc(DishFlavor::getId);

        List<DishFlavor> flavors = dishFlavorMapper.selectList(wrapper);

        List<ProductFlavorDTO> flavorResponses = new ArrayList<>();

        for (DishFlavor flavor : flavors) {
            flavorResponses.add(ProductFlavorDTO.from(flavor));
        }

        return flavorResponses;
    }
}
