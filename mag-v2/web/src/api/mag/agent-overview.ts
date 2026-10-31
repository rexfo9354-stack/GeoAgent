/**
 * 工作台「智能体平台」聚合。
 *
 * 为什么聚合在前端而不是后端：
 * 六个模块跨了三套存储（MySQL 元数据 / PostgreSQL 知识库 / 模型网关用量），
 * 在后端做聚合需要 biz 模块反向 HTTP 依赖三个服务；而这里只是读列表做计数，
 * 用现有列表接口并行取一次即可，代价是 7 个轻量 GET，收益是不引入新的服务间耦合。
 *
 * 关键约定：
 * 1) 每个数据块独立失败（Promise.allSettled 语义）——某块取不到时该块为 null，
 *    由页面显示「—」，绝不退化成 0；「没有」和「取不到」在运维看板上是两件事。
 * 2) 不做跨块推算：知识库切片数来自 doc.chunkCount，用量合计来自 timeseries 日桶，
 *    都由各自服务给出，前端只做求和，不猜测。
 */
import { knowledgeCollections, knowledgeList } from './knowledge';
import { workflowList, workflowRecentRuns } from './workflow';
import {
  appList,
  mcpServerList,
  modelUsage,
  modelUsageBreakdown,
  modelUsageTimeseries,
  providerList
} from './model';

export type AgentDayUsage = { day: string; calls: number; tokens: number };

export type AgentKnowledgeStat = {
  docs: number;
  chunks: number;
  ready: number;
  /** 非 READY 的文档数（取不到就等于 total-ready） */
  pending: number;
  collections: number;
  lastAt: string | null;
};

export type AgentWorkflowStat = {
  total: number;
  active: number;
  /** 已发布为 MCP 工具的工作流数 */
  published: number;
  /** 最近运行样本数（服务端按 limit 返回，不是全量） */
  runs: number;
  ok: number;
  failed: number;
  avgMs: number;
  recentFails: { key: string; msg: string; at: string }[];
};

export type AgentProviderStat = {
  total: number;
  enabled: number;
  /** 主对话模型（优先取 name=default 的 defaultModel） */
  mainModel: string;
  disabledNames: string[];
};

export type AgentUsageStat = {
  calls: number;
  tokens: number;
  prompt: number;
  completion: number;
  todayCalls: number;
  todayTokens: number;
  days: AgentDayUsage[];
  byModel: { name: string; calls: number; tokens: number; share: number }[];
  callers: { name: string; calls: number }[];
};

export type AgentMcpStat = { servers: number; up: number; tools: number };

export type AgentAppStat = { total: number; active: number; withKnowledge: number };

export type AgentOverview = {
  knowledge: AgentKnowledgeStat | null;
  workflow: AgentWorkflowStat | null;
  provider: AgentProviderStat | null;
  usage: AgentUsageStat | null;
  mcp: AgentMcpStat | null;
  app: AgentAppStat | null;
  /** 取数失败的块（中文名），页面据此显示「—」而不是 0 */
  failed: string[];
  generatedAt: string;
};

/** UTC 日桶 → 本地自然日（服务器返回 16:00Z 对齐的日桶，直接 slice 会错一天） */
function localDay(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso.slice(0, 10);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

function shortMsg(s?: string | null, max = 46): string {
  if (!s) return '无错误信息';
  return s.length > max ? `${s.slice(0, max)}…` : s;
}

export async function fetchAgentOverview(): Promise<AgentOverview> {
  const failed: string[] = [];

  /** 单块取数：失败只记录，不抛出——一块坏了不该让整屏智能体统计消失 */
  const safe = async <T>(label: string, p: Promise<{ data: T }>): Promise<T | null> => {
    try {
      const res = await p;
      return (res?.data ?? null) as T | null;
    } catch {
      failed.push(label);
      return null;
    }
  };

  const [docs, collections, workflows, runs, providers, usageOv, usageSeries, usageBreak, servers, apps] =
    await Promise.all([
      safe('知识库', knowledgeList()),
      safe('知识库', knowledgeCollections()),
      safe('工作流', workflowList()),
      safe('工作流', workflowRecentRuns(30)),
      safe('模型供应商', providerList()),
      safe('模型用量', modelUsage()),
      safe('模型用量', modelUsageTimeseries('day', 168)),
      safe('模型用量', modelUsageBreakdown('model', 168)),
      safe('MCP 工具', mcpServerList()),
      safe('应用管理', appList())
    ]);

  /* ---- 知识库：篇数会说谎，切片数才是 RAG 的真实规模 ---- */
  const knowledge: AgentKnowledgeStat | null = docs
    ? {
        docs: docs.length,
        chunks: docs.reduce((s, d) => s + (d.chunkCount ?? 0), 0),
        ready: docs.filter((d) => d.status === 'READY').length,
        pending: docs.filter((d) => d.status !== 'READY').length,
        /* 集合按 code 去重：多租户下同一个 default 会回多行，行数会虚高 */
        collections: collections ? new Set(collections.map((c) => c.code)).size : 0,
        lastAt: docs.reduce<string | null>((acc, d) => {
          const t = d.createdAt ?? null;
          return !acc || (t && t > acc) ? t : acc;
        }, null)
      }
    : null;

  /* ---- 工作流：条数不重要，发布数和成功率才是「能不能用」 ---- */
  const workflow: AgentWorkflowStat | null =
    workflows || runs
      ? {
          total: workflows?.length ?? 0,
          active: (workflows ?? []).filter((w) => w.status === 'ACTIVE').length,
          published: (workflows ?? []).filter((w) => w.published).length,
          runs: runs?.length ?? 0,
          ok: (runs ?? []).filter((r) => r.status === 'SUCCEEDED').length,
          failed: (runs ?? []).filter((r) => r.status === 'FAILED').length,
          avgMs: (() => {
            const ds = (runs ?? []).map((r) => r.durationMs ?? 0).filter((v) => v > 0);
            return ds.length ? Math.round(ds.reduce((a, b) => a + b, 0) / ds.length) : 0;
          })(),
          recentFails: (runs ?? [])
            .filter((r) => r.status === 'FAILED')
            .slice(0, 2)
            .map((r) => ({ key: r.workflowKey, msg: shortMsg(r.errorMsg), at: r.createdAt ?? '' }))
        }
      : null;

  /* ---- 模型供应商 ---- */
  const provider: AgentProviderStat | null = providers
    ? {
        total: providers.length,
        enabled: providers.filter((p) => p.enabled).length,
        mainModel:
          providers.find((p) => p.name === 'default')?.defaultModel ||
          providers.find((p) => p.enabled)?.defaultModel ||
          '',
        disabledNames: providers.filter((p) => !p.enabled).map((p) => p.name)
      }
    : null;

  /* ---- 模型用量：合计用服务端 totals，趋势用日桶 ---- */
  const usage: AgentUsageStat | null =
    usageOv || usageSeries
      ? (() => {
          const buckets = (usageSeries?.points ?? []).map((p) => ({
            day: localDay(p.bucket),
            calls: p.calls,
            tokens: p.totalTokens
          }));
          const todayKey = localDay(new Date().toISOString());
          const todayPoint = buckets.find((b) => b.day === todayKey);
          const tokenSum = buckets.reduce((s, b) => s + b.tokens, 0);
          const modelItems = usageBreak?.items ?? [];
          const modelSum = modelItems.reduce((s, m) => s + m.totalTokens, 0);
          return {
            calls: buckets.length ? buckets.reduce((s, b) => s + b.calls, 0) : (usageOv?.totals.calls ?? 0),
            tokens: buckets.length ? tokenSum : (usageOv?.totals.totalTokens ?? 0),
            prompt: usageOv?.totals.promptTokens ?? 0,
            completion: usageOv?.totals.completionTokens ?? 0,
            todayCalls: todayPoint?.calls ?? 0,
            todayTokens: todayPoint?.tokens ?? 0,
            days: buckets,
            byModel: modelItems.map((m) => ({
              name: m.name,
              calls: m.calls,
              tokens: m.totalTokens,
              share: modelSum > 0 ? m.totalTokens / modelSum : 0
            })),
            /* 调用方只覆盖近 24h——别把它当成 7 日口径写进标题 */
            callers: Object.entries(
              (usageOv?.summary24h ?? []).reduce<Record<string, number>>((acc, r) => {
                acc[r.caller] = (acc[r.caller] ?? 0) + r.calls;
                return acc;
              }, {})
            )
              .map(([name, calls]) => ({ name, calls }))
              .sort((a, b) => b.calls - a.calls)
          };
        })()
      : null;

  /* ---- MCP ---- */
  const mcp: AgentMcpStat | null = servers
    ? {
        servers: servers.length,
        up: servers.filter((s) => s.status === 'UP').length,
        tools: servers.reduce((s, r) => s + (r.toolCount ?? 0), 0)
      }
    : null;

  /* ---- 应用 ---- */
  const app: AgentAppStat | null = apps
    ? {
        total: apps.length,
        active: apps.filter((a) => a.status === 'ACTIVE').length,
        withKnowledge: apps.filter((a) => a.knowledge).length
      }
    : null;

  return {
    knowledge,
    workflow,
    provider,
    usage,
    mcp,
    app,
    failed: [...new Set(failed)],
    generatedAt: new Date().toISOString()
  };
}
