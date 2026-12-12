package elm.point.vo;

public record PointGoodsVO(
        long id, String name, String description, int pointsPrice, int stock, String pickupLocation) {}
