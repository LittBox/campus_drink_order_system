package ynu.edu.backend.dto;
import java.util.List;
public record AddCupRequest(Long drinkId, List<Long> toppingIds) {}
