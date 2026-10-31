package org.mag.product.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.product.service.MagDataSourceService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.product.entity.MagDataSource;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/datasource")
@ConditionalOnProperty(prefix = "mag.product", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagDataSourceController {

    private final MagDataSourceService dataSourceService;

    @GetMapping("/list")
    public R<PageResult<MagDataSource>> list(MagDataSource query, @Validated PageQuery pageQuery) {
        return R.ok(dataSourceService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagDataSource> info(@PathVariable Long id) {
        return R.ok(dataSourceService.info(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagDataSource bo) {
        dataSourceService.add(bo);
        return R.ok();
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagDataSource bo) {
        dataSourceService.edit(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        dataSourceService.remove(ids);
        return R.ok();
    }
}
