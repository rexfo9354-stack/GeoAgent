package org.mag.system.controller.system;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.domain.page.PageQuery;
import org.mag.framework.log.annotation.Log;
import org.mag.framework.log.enums.BusinessType;
import org.mag.framework.redis.annotation.RepeatSubmit;
import org.mag.framework.web.core.BaseController;
import org.mag.system.domain.bo.MagTenantBo;
import org.mag.system.domain.vo.MagTenantVo;
import org.mag.system.service.IMagTenantService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 租户管理
 *
 * @author mag-v2
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/system/tenant")
public class MagTenantController extends BaseController {

    private final IMagTenantService tenantService;

    @SaCheckPermission("system:tenant:list")
    @GetMapping("/list")
    public R<PageResult<MagTenantVo>> list(MagTenantBo bo, PageQuery pageQuery) {
        return R.ok(tenantService.selectPageList(bo, pageQuery));
    }

    @SaCheckPermission("system:tenant:query")
    @GetMapping("/{id}")
    public R<MagTenantVo> getInfo(@PathVariable Long id) {
        return R.ok(tenantService.selectById(id));
    }

    @SaCheckPermission("system:tenant:add")
    @Log(title = "租户管理", businessType = BusinessType.INSERT)
    @RepeatSubmit
    @PostMapping
    public R<Void> add(@Validated @RequestBody MagTenantBo bo) {
        if (!tenantService.checkTenantCodeUnique(bo)) {
            return R.fail("新增租户失败，编码已存在");
        }
        return toAjax(tenantService.insertTenant(bo));
    }

    @SaCheckPermission("system:tenant:edit")
    @Log(title = "租户管理", businessType = BusinessType.UPDATE)
    @RepeatSubmit
    @PutMapping
    public R<Void> edit(@Validated @RequestBody MagTenantBo bo) {
        if (bo.getId() == null) {
            return R.fail("租户 ID 不能为空");
        }
        if (!tenantService.checkTenantCodeUnique(bo)) {
            return R.fail("修改租户失败，编码已存在");
        }
        return toAjax(tenantService.updateTenant(bo));
    }

    @SaCheckPermission("system:tenant:remove")
    @Log(title = "租户管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        return toAjax(tenantService.deleteByIds(ids));
    }
}
