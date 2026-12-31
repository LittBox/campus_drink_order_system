package ynu.edu.backend.dto;

import java.util.List;

public class AddCupRequest {
    private Long drinkId;
    private List<Long> toppingIds;

    // 购物车操作的对象是cup，而drink是这个饮品
    // 所以，是选择drink，来新增cup
    public AddCupRequest(Long drinkId, List<Long> toppingIds) {
        this.drinkId = drinkId;
        this.toppingIds = toppingIds;
    }

    public Long drinkId() {
        return drinkId;
    }

    public List<Long> toppingIds() {
        return toppingIds;
    }
}
