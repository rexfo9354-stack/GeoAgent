# 把 git 改动路径收成「这一次要重建的应用服务」。
# 数据库、消息、地图、监控、Gitea、镜像仓库不在这张表里，应用发布不会碰它们。
# 用法: Resolve-ReleaseServices -Files (git diff --name-only base HEAD)

function Resolve-ReleaseServices {
    param([string[]]$Files)

    $java = @(
        'mag-server', 'mag-product-worker', 'mag-telemetry-worker',
        'mag-mission-service', 'mag-device-service', 'mag-spatial-service',
        'mag-alarm-service', 'mag-product-service', 'mag-stream-service',
        'mag-agent-service', 'mag-mcp-server', 'mag-knowledge-service', 'mag-model-gateway'
    )
    $found = New-Object 'System.Collections.Generic.List[string]'

    # 控制台 BFF、AiServices、模型网关是同一条 LangChain4j 链路，一起发布。
    $rules = @(
        @{ Prefix = 'mag-v2/backend/mag-boot/'; Services = @('mag-server') },
        @{ Prefix = 'mag-v2/backend/mag-module-agent/'; Services = @('mag-server', 'mag-agent-service', 'mag-model-gateway') },
        @{ Prefix = 'mag-v2/backend/mag-module-workflow/'; Services = @('mag-server') },
        @{ Prefix = 'mag-v2/backend/mag-module-system/'; Services = @('mag-server') },
        @{ Prefix = 'mag-v2/backend/mag-module-system-api/'; Services = @('mag-server') },
        @{ Prefix = 'mag-v2/backend/mag-module-biz/'; Services = @('mag-server') },
        @{ Prefix = 'mag-v2/backend/mag-module-openapi/'; Services = @('mag-server') },
        @{ Prefix = 'mag-v2/backend/mag-module-device/'; Services = @('mag-server', 'mag-device-service') },
        @{ Prefix = 'mag-v2/backend/mag-module-mission/'; Services = @('mag-server', 'mag-mission-service') },
        @{ Prefix = 'mag-v2/backend/mag-module-alarm/'; Services = @('mag-server', 'mag-alarm-service') },
        @{ Prefix = 'mag-v2/backend/mag-module-spatial/'; Services = @('mag-server', 'mag-spatial-service') },
        @{ Prefix = 'mag-v2/backend/mag-module-product/'; Services = @('mag-server', 'mag-product-service', 'mag-product-worker') },
        @{ Prefix = 'mag-v2/backend/mag-module-stream/'; Services = @('mag-server', 'mag-stream-service', 'mag-telemetry-worker') },
        @{ Prefix = 'mag-v2/backend/mag-device-service/'; Services = @('mag-device-service') },
        @{ Prefix = 'mag-v2/backend/mag-mission-service/'; Services = @('mag-mission-service') },
        @{ Prefix = 'mag-v2/backend/mag-alarm-service/'; Services = @('mag-alarm-service') },
        @{ Prefix = 'mag-v2/backend/mag-spatial-service/'; Services = @('mag-spatial-service') },
        @{ Prefix = 'mag-v2/backend/mag-product-service/'; Services = @('mag-product-service') },
        @{ Prefix = 'mag-v2/backend/mag-product-worker/'; Services = @('mag-product-worker') },
        @{ Prefix = 'mag-v2/backend/mag-stream-service/'; Services = @('mag-stream-service') },
        @{ Prefix = 'mag-v2/backend/mag-telemetry-worker/'; Services = @('mag-telemetry-worker') },
        @{ Prefix = 'mag-v2/backend/mag-agent-service/'; Services = @('mag-agent-service', 'mag-model-gateway') },
        @{ Prefix = 'mag-v2/backend/mag-mcp-server/'; Services = @('mag-mcp-server') },
        @{ Prefix = 'mag-v2/backend/mag-knowledge-service/'; Services = @('mag-knowledge-service') },
        @{ Prefix = 'mag-v2/backend/mag-model-gateway/'; Services = @('mag-model-gateway', 'mag-agent-service') },
        @{ Prefix = 'mag-v2/web/'; Services = @('mag-front') },
        @{ Prefix = 'device-gateway/'; Services = @('device-gateway') },
        @{ Prefix = 'algo/ppigrf/'; Services = @('mag-algo-ppigrf') },
        @{ Prefix = 'script/docker/Dockerfile.mag-front'; Services = @('mag-front') },
        @{ Prefix = 'script/docker/nginx/'; Services = @('mag-front') }
    )

    foreach ($raw in $Files) {
        $path = ($raw -replace '\\', '/').Trim()
        if (-not $path) { continue }
        $javaShared = $path -match '^mag-v2/backend/(mag-common|mag-infra|mag-security|mag-module-domain-api|mag-module-remote)/' -or
            $path -eq 'mag-v2/backend/pom.xml'
        # compose 里同时写着数据库和 Gitea。单凭文件改动不能整份重建；
        # 应用服务仍由各自目录决定，LangChain4j 由 agent / 网关 / 控制台 BFF 决定。
        $expand = if ($javaShared) { $java } else { @() }
        if ($expand.Count) {
            foreach ($name in $expand) {
                if (-not $found.Contains($name)) { [void]$found.Add($name) }
            }
            continue
        }
        foreach ($rule in $rules) {
            if ($path.StartsWith($rule.Prefix)) {
                foreach ($name in $rule.Services) {
                    if (-not $found.Contains($name)) { [void]$found.Add($name) }
                }
            }
        }
    }

    $ordered = @($found)
    if ($ordered -contains 'mag-server') {
        $ordered = @('mag-server') + @($ordered | Where-Object { $_ -ne 'mag-server' })
    }
    return @($ordered)
}
