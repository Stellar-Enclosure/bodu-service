package top.egon.cola.tianshi.bodu.facade.admin;

import java.util.List;

public record PageResultVO<T>(
        List<T> items,
        long total,
        int pageNo,
        int pageSize
) {
}
