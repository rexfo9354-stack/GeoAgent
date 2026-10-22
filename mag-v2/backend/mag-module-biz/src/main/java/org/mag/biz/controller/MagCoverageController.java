package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagCoverageService;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.domain.entity.MagCoverageCell;
import org.mag.domain.page.PageQuery;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/coverage")
public class MagCoverageController {

    private final MagCoverageService coverageService;

    @GetMapping("/list")
    public R<PageResult<MagCoverageCell>> list(MagCoverageCell query, @Validated PageQuery pageQuery) {
        return R.ok(coverageService.list(query, pageQuery));
    }

    @GetMapping("/{magMapId}")
    public R<List<MagCoverageCell>> byMap(@PathVariable Long magMapId) {
        return R.ok(coverageService.byMapId(magMapId));
    }
}
