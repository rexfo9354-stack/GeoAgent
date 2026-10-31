package org.mag.spatial.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.spatial.service.MagNavService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.spatial.entity.MagNavResult;
import org.mag.domain.page.PageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/nav")
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagNavController {

    private final MagNavService navService;

    @GetMapping("/list")
    public R<PageResult<MagNavResult>> list(MagNavResult query, @Validated PageQuery pageQuery) {
        return R.ok(navService.list(query, pageQuery));
    }

    @GetMapping("/{id}")
    public R<MagNavResult> info(@PathVariable Long id) {
        return R.ok(navService.info(id));
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody MagNavResult bo) {
        navService.add(bo);
        return R.ok();
    }
}
