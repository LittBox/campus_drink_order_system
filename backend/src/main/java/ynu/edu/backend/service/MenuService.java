package ynu.edu.backend.service;


import ynu.edu.backend.dto.MenuDTO;
import ynu.edu.backend.entity.Drink;
import ynu.edu.backend.entity.Promotion;
import ynu.edu.backend.entity.Topping;


import java.util.List;


public interface MenuService {

  

    /**
     * 查询所有可选基础饮品
     *
     * @return 可选饮品列表
     */
    public List<Drink> getDrinks() ;


     /**
     * 查询所有可选配料
     *
     * @return 可选配料列表
     */
    public List<Topping> getToppings() ;

    /**
     * 查询所有可用的促销活动
     *
     * @return 可用促销活动列表
     */
    public List<Promotion> getPromotions() ;


    /**
     * 获取菜单
     *
     * @return 菜单数据
     */
    public MenuDTO getMenu();


}
   