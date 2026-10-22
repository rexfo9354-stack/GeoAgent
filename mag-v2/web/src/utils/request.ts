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
    if (error.response?.status === 401) {
      clearToken();
      router.replace('/login');
    }
    return Promise.reject(error);
  }
);

export default service;
