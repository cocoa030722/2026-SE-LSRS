import { useState } from 'react';
import { Link } from 'react-router';

import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import { authApi } from '../../api/authApi.js';
import { paths } from '../../router/paths.js';
import { parseApiError } from '../../utils/apiError.js';

/**
 * US-03 AC3, AC4
 * 이메일로 비밀번호 재설정 링크 요청
 */
export default function PasswordResetRequestPage() {

  const [email, setEmail] = useState('');
  const [error, setError] = useState(null);
  const [notice, setNotice] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();

    setError(null);
    setNotice('');
    setSubmitting(true);

    try {
      // 비밀번호 재설정 이메일 요청
      const response = await authApi.requestPasswordReset({
        email: email.trim(),
      });

      // 가입된 이메일인지 여부와 관계없이 동일한 메시지 표시
      setNotice(
        response.data ||
        '등록된 계정이 있다면 비밀번호 재설정 메일을 발송했습니다.'
      );

    } catch (e) {
      setError(parseApiError(e));

    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <PageHeader
        title="비밀번호 재설정"
        stories={['US-03']}
      />

      <p className="hint">
        가입할 때 사용한 이메일을 입력해주세요.
        비밀번호 재설정 링크를 보내드립니다.
      </p>

      {notice ? (
        <p className="notice" role="status">
          {notice}
        </p>
      ) : (
        <form
          className="auth-form"
          onSubmit={handleSubmit}
        >
          <label>
            이메일
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="학교 이메일"
              autoComplete="email"
              required
            />
          </label>

          <button
            type="submit"
            className="primary"
            disabled={submitting}
          >
            {submitting
              ? '요청 중…'
              : '재설정 이메일 보내기'}
          </button>

          <ErrorMessage error={error} />
        </form>
      )}

      <nav className="auth-links">
        <Link to={paths.login}>
          로그인으로 돌아가기
        </Link>
      </nav>
    </>
  );
}
