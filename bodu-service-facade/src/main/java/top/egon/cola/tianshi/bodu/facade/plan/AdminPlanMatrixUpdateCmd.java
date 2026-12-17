package top.egon.cola.tianshi.bodu.facade.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

public record AdminPlanMatrixUpdateCmd(
        @NotEmpty List<@Valid MatrixPlanItem> items
) {

    public record MatrixPlanItem(
            @NotNull Long planId,
            @Min(0) Long monthlyAiCredits,
            @Min(1) Integer maxOnlineDevices,
            Map<String, Object> features,
            String status
    ) {
    }
}
