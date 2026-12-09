const ACCESS_TOKEN_KEY = 'lsrs.accessToken';
const REFRESH_TOKEN_KEY = 'lsrs.refreshToken';

/** 개발/시연용 저장소. 운영 환경에서는 HttpOnly Secure 쿠키 기반 Refresh Token을 권장한다. */
export const tokenStorage = {
  getAccessToken: () => localStorage.getItem(ACCESS_TOKEN_KEY),
  getRefreshToken: () => localStorage.getItem(REFRESH_TOKEN_KEY),
  save({ accessToken, refreshToken } = {}) {
    if (accessToken) localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
    if (refreshToken) localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
  },
  clear() {
    localStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(REFRESH_TOKEN_KEY);
  },
};

/** JWT payload는 화면 표시용이다. 실제 서명 및 tokenVersion 검증은 서버가 한다. */
export function decodeUser(token) {
  try {
    const base64 = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const payload = JSON.parse(decodeURIComponent(escape(atob(base64))));
    if (!payload.sub || !payload.role) return null;
    if (payload.exp && payload.exp * 1000 <= Date.now()) return null;
    return { loginId: payload.sub, role: payload.role };
  } catch {
    return null;
  }
}
