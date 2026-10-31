package org.mag.product.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.QueryArgs;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.mybatis.helper.InternalReads;
import org.mag.framework.mybatis.mapper.MagPageMapper;
import org.mag.product.api.MagProductQueryService;
import org.mag.product.mapper.MagCatalogMapper;
import org.mag.product.mapper.MagMapProductMapper;
import org.mag.product.mapper.MagProdJobMapper;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/product")
public class ProductInternalQueryController {

    private final MagProductQueryService queries;
    private final MagProdJobMapper prodJobMapper;
    private final MagMapProductMapper mapProductMapper;
    private final MagCatalogMapper catalogMapper;
    private final MagPageMapper pageMapper;

    @PostMapping("/query")
    public R<Object> query(@RequestBody Map<String, Object> body) {
        String op = QueryArgs.str(body, "op");
        return R.ok(InternalReads.call(() -> dispatch(op, body)));
    }

    private Object dispatch(String op, Map<String, Object> body) {
        int limit = QueryArgs.limit(body, 100);
        return switch (op == null ? "" : op) {
            case "listMapProductsRecent" -> queries.listMapProductsRecent(limit);
            case "listProdJobsByPriority" -> queries.listProdJobsByPriority(limit);
            case "listFailedRecent" -> queries.listFailedRecent(limit);
            case "listCalibCoeffsRecent" -> queries.listCalibCoeffsRecent(limit);
            case "listProdNodes" -> queries.listProdNodes(limit);
            case "countJobByStatus" -> prodJobMapper.countByStatus();
            case "countMapByStatus" -> mapProductMapper.countByStatus();
            case "countJobsDoneSince" -> prodJobMapper.countSucceededSince(QueryArgs.time(body, "from"));
            case "countDataCatalog" -> catalogMapper.countAll();
            case "listMagMapHistory" -> pageMapper.selectMagMapHistory();
            case "listAlgoTasks" -> pageMapper.selectAlgoTasks();
            default -> throw new ServiceException("未知产品查询: " + op);
        };
    }
}
