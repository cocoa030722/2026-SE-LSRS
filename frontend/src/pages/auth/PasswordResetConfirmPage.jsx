import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';

import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import { authApi } from '../../api/authApi.js';
import { tokenStorage } from '../../auth/tokenStorage.js';
import { paths } from '../../router/paths.js';
import { parseApiError } from '../../utils/apiError.js';

/**
 * US-03 AC3
 * 이메일 인증 링크를 통한 비밀번호 재설정
 */
export default function PasswordResetConfirmPage() {

  const [searchParams] = useSearchParams();

  // 이메일 링크의 ?token= 파라미터
  const token = searchParams.get('token') ?? '';

  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [error, setError] = useState(null);
  const [done, setDone] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();

    setError(null);

    // 비밀번호 확인
    if (newPassword !== confirmPassword) {
      setError({
        message: '새 비밀번호와 비밀번호 확인이 일치하지 않습니다.',
      });
      return;
    }

    setSubmitting(true);

    try {
      // 토큰을 이용해 새 비밀번호 설정
      await authApi.resetPassword({
        token,
        newPassword,
      });

      // 재설정 성공 시 이 브라우저에 저장된 기존 세션도 제거.
      tokenStorage.clear();
      // 변경 성공
      setNewPassword('');
      setConfirmPassword('');
      setDone(true);

    } catch (e) {
      setError(parseApiError(e));

    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <PageHeader
        title="새 비밀번호 설정"
        stories={['US-03']}
      />

      {!token ? (
        <>
          <p className="error-message" role="alert">
            비밀번호 재설정 링크에 인증 토큰이 없습니다.
          </p>

          <Link to={paths.passwordReset}>
            재설정 링크 다시 요청하기
          </Link>
        </>
      ) : done ? (
        <>
          <p className="notice" role="status">
            비밀번호가 재설정되었습니다.
            새 비밀번호로 로그인해주세요.
          </p>

          <Link to={paths.login}>
            로그인하러 가기
          </Link>
        </>
      ) : (
        <>
          <p className="hint">
            새 비밀번호는 8자 이상이며
            영문, 숫자, 특수문자를 모두 포함해야 합니다.
          </p>

          <form
            className="auth-form"
            onSubmit={handleSubmit}
          >
            <label>
              새 비밀번호
              <input
                type="password"
                value={newPassword}
                onChange={(e) =>
                  setNewPassword(e.target.value)
                }
                autoComplete="new-password"
                minLength={8}
                required
              />
            </label>

            <label>
              새 비밀번호 확인
              <input
                type="password"
                value={confirmPassword}
                onChange={(e) =>
                  setConfirmPassword(e.target.value)
                }
                autoComplete="new-password"
                required
              />
            </label>

            <button
              type="submit"
              className="primary"
              disabled={submitting}
            >
              {submitting
                ? '변경 중…'
                : '새 비밀번호 설정'}
            </button>

            <ErrorMessage error={error} />
          </form>
        </>
      )}
    </>
  );
}
