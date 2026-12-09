import axios from 'axios';
import { env } from '../config/env.js';
import { tokenStorage } from '../auth/tokenStorage.js';
import { paths } from '../router/paths.js';

/** 사용자 API, Access JWT 자동 첨부와 401 단 한 번 재발급. */
export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  headers: { 'Content-Type': 'application/json' },
});

// 인터셉터를 붙이지 않은 클라이언트: 401 재발급 재귀 호출 방지.
const refreshClient = axios.create({ baseURL: env.apiBaseUrl });
let refreshing = null;
const isPublicAuthCall = (config) => String(config?.url ?? '').startsWith('/auth/');

export async function refreshSession() {
  if (!refreshing) {
    const refreshToken = tokenStorage.getRefreshToken();
    if (!refreshToken) throw new Error('Refresh Token이 없습니다.');
    refreshing = refreshClient.post('/auth/token/refresh', { refreshToken })
      .then(({ data }) => {
        if (!data?.accessToken || !data?.refreshToken) throw new Error('토큰 재발급 응답 오류');
        // 로그아웃하거나 새로 로그인한 뒤 늦게 도착한 응답은 세션을 되살리지 않는다.
        if (tokenStorage.getRefreshToken() !== refreshToken) {
          const changed = new Error('이미 변경된 세션입니다.');
          changed.code = 'SESSION_CHANGED';
          throw changed;
        }
        tokenStorage.save(data);
        return data.accessToken;
      })
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}

apiClient.interceptors.request.use((config) => {
  const token = tokenStorage.getAccessToken();
  if (token && !isPublicAuthCall(config)) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const config = error.config;
    if (error.response?.status === 401 && config && !isPublicAuthCall(config) && !config._retry) {
      config._retry = true; // 한 요청에 대해서 단 한 번만 재시도
      try {
        const newAccessToken = await refreshSession();
        config.headers.Authorization = `Bearer ${newAccessToken}`;
        return apiClient(config);
      } catch (refreshError) {
        // 로그아웃 이후에 늦게 도착한 Refresh 응답이 새 로그인 세션을 지우지 않도록 한다.
        if (refreshError?.code === 'SESSION_CHANGED') return Promise.reject(error);
        tokenStorage.clear();
        if (window.location.pathname !== paths.login) window.location.assign(paths.login);
      }
    }
    // 다른 401 또는 재시도 실패 시 세션 종료.
    if (error.response?.status === 401 && !isPublicAuthCall(config)) {
      tokenStorage.clear();
      if (window.location.pathname !== paths.login) window.location.assign(paths.login);
    }
    if (error.response?.status === 403 && error.response?.data?.code === 'ACCESS_DENIED') {
      window.location.assign(paths.forbidden);
    }
    return Promise.reject(error);
  },
);
