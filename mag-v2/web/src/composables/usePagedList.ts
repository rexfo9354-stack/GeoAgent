import { reactive, ref, type Ref } from 'vue';
import type { ApiResult } from '@/types/api';
import type { PageResult } from '@/api/system/types';

type Fetcher<T> = (params: Record<string, unknown>) => Promise<ApiResult<PageResult<T>>>;

export interface PagedList<T> {
  loading: Ref<boolean>;
  rows: Ref<T[]>;
  total: Ref<number>;
  query: Record<string, any>;
  load: () => Promise<void>;
  search: () => Promise<void>;
  reset: () => Promise<void>;
}

/**
 * 分页列表通用逻辑（管理页复用）
 * - query：查询条件 + 分页参数（pageNum / pageSize）
 * - load / search（回第一页）/ reset
 */
export function usePagedList<T>(fetcher: Fetcher<T>, defaults: Record<string, unknown> = {}): PagedList<T> {
  const loading = ref(false);
  const rows = ref([]) as Ref<T[]>;
  const total = ref(0);

  const query = reactive<Record<string, any>>({
    pageNum: 1,
    pageSize: 10,
    ...defaults
  });

  async function load() {
    loading.value = true;
    try {
      const res = await fetcher({ ...query });
      rows.value = (res.data?.rows ?? []) as T[];
      total.value = res.data?.total ?? 0;
    } finally {
      loading.value = false;
    }
  }

  function search() {
    query.pageNum = 1;
    return load();
  }

  function reset() {
    for (const k of Object.keys(query)) {
      if (k === 'pageNum') query[k] = 1;
      else if (k === 'pageSize') query[k] = 10;
      else query[k] = defaults[k] ?? undefined;
    }
    return load();
  }

  return { loading, rows, total, query, load, search, reset };
}
