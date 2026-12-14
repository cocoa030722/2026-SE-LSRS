import { useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router';
import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import { authApi } from '../../api/authApi.js';
import { paths } from '../../router/paths.js';
import { parseApiError } from '../../utils/apiError.js';

/**
 * 이메일 인증 (FR-U-02~04, US-01).
 * 가입 메일의 링크(?token=)로 열면 토큰이 미리 채워진다. 메일의 토큰을 직접 붙여 넣어도 된다 (AC1).
 */
export default function VerifyEmailPage() {
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const [token, setToken] = useState(searchParams.get('token') ?? '');
  const [error, setError] = useState(null);
  const [done, setDone] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const response = await authApi.verifyEmail(token.trim());
      setDone(response.data);
    } catch (e) {
      setError(parseApiError(e));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <PageHeader title="이메일 인증" stories={['US-01']} />
      {location.state?.notice && !done && <p className="notice">{location.state.notice}</p>}
      {done ? (
        <>
          <p className="notice">{done}</p>
          <Link to={paths.login}>로그인하러 가기</Link>
        </>
      ) : (
        <form className="auth-form" onSubmit={handleSubmit}>
          <label>
            인증 토큰
            <input value={token} onChange={(e) => setToken(e.target.value)} required />
          </label>
          <button type="submit" className="primary" disabled={submitting}>
            {submitting ? '확인 중…' : '인증하기'}
          </button>
          <ErrorMessage error={error} />
        </form>
      )}
    </>
  );
}
