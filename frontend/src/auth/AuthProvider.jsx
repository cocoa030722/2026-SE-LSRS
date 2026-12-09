import { useCallback, useEffect, useMemo, useState } from 'react';
import { AuthContext } from './authContext.js';
import { decodeUser, tokenStorage } from './tokenStorage.js';
import { authApi } from '../api/authApi.js';
import { refreshSession } from '../api/client.js';
import { env } from '../config/env.js';

function initialUser() {
  const token = tokenStorage.getAccessToken();
  if (token) {
    const restored = decodeUser(token);
    if (restored) return restored;
  }
  if (env.devMockRole) {
    return { loginId: `dev-${env.devMockRole.toLowerCase()}`, role: env.devMockRole };
  }
  return null;
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(initialUser);
  const [restoring, setRestoring] = useState(
    () => !initialUser() && Boolean(tokenStorage.getRefreshToken()),
  );

  // 새로고침 시 Access JWT가 만료되었더라도 Refresh Token이 유효하면 세션 복원.
  useEffect(() => {
    if (!restoring) return;
    let active = true;
    refreshSession()
      .then((accessToken) => {
        if (active) setUser(decodeUser(accessToken));
      })
      .catch(() => {
        tokenStorage.clear();
        if (active) setUser(null);
      })
      .finally(() => { if (active) setRestoring(false); });
    return () => { active = false; };
  }, [restoring]);

  const login = useCallback(async ({ loginId, password }) => {
    const response = await authApi.login({ loginId, password });
    const { accessToken, refreshToken } = response.data ?? {};
    const loggedIn = accessToken && refreshToken ? decodeUser(accessToken) : null;
    if (!loggedIn) throw new Error('로그인 응답을 해석할 수 없습니다.');
    tokenStorage.save({ accessToken, refreshToken });
    setUser(loggedIn);
    return loggedIn;
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = tokenStorage.getRefreshToken();
    try {
      if (refreshToken) await authApi.logout({ refreshToken });
    } catch {
      // 서버 접속 오류가 있더라도 브라우저의 세션은 종료한다.
    } finally {
      tokenStorage.clear();
      setUser(null);
    }
  }, []);

  const value = useMemo(
    () => ({ user, isAuthenticated: user !== null, login, logout }),
    [user, login, logout],
  );

  if (restoring) return <p role="status">로그인 상태 확인 중…</p>;
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
