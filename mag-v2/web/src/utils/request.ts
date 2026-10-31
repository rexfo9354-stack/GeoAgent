import axios from 'axios';
import type { ApiResult } from '@/types/api';
import { clearToken, getToken } from '@/utils/auth';
import router from '@/router';

const baseURL = import.meta.env.VITE_APP_BASE_API || '/dev-api';

const service = axios.create({
  baseURL,
  timeout: 60000
});

service.interceptors.request.use((config) => {
  config.headers['X-Mag-Env'] = 'v2';
  const token = getToken();
  if (token) {
    config.headers.Authorization = token;
  }
  return config;
});

service.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResult;
    if (body && typeof body.code === 'number' && body.code !== 200) {
      if (body.code === 401) {
        clearToken();
        router.replace('/login');
      }
      return Promise.reject(new Error(body.msg || '请求失败'));
    }
    return response.data;
  },
  (error) => {
    const status = error.response?.status as number | undefined;
    if (status === 401) {
      clearToken();
      router.replace('/login');
    }
    if (status === 502 || status === 503 || status === 504) {
      return Promise.reject(new Error('后端暂时不可用（网关无法连接 mag-server），请稍后重试'));
    }
    if (status && status >= 500) {
      return Promise.reject(new Error(`服务错误 HTTP ${status}`));
    }
    if (!error.response && error.message === 'Network Error') {
      return Promise.reject(new Error('网络异常或后端未就绪'));
    }
    return Promise.reject(error instanceof Error ? error : new Error(String(error)));
  }
);

export default service;
