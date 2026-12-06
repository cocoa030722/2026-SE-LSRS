import { useState } from 'react';
import { useNavigate } from 'react-router';
import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import { userApi } from '../../api/userApi.js';
import { useAuth } from '../../auth/useAuth.js';
import { Role } from '../../constants/roles.js';
import { paths } from '../../router/paths.js';
import { parseApiError } from '../../utils/apiError.js';

/** 내 계정: 비밀번호 변경(US-03) · 회원 탈퇴(US-04) */
export default function AccountPage() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  // US-03: 비밀번호 변경 입력값
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  // US-03: 비밀번호 변경 요청 상태
  const [passwordError, setPasswordError] = useState(null);
  const [passwordSubmitting, setPasswordSubmitting] = useState(false);

  // US-04: 회원 탈퇴 요청 상태
  const [error, setError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  /**
   * US-03: 비밀번호 변경
   */
  const handleChangePassword = async (event) => {
    event.preventDefault();
    setPasswordError(null);

    // 새 비밀번호와 확인 비밀번호 일치 여부 검사
    if (newPassword !== confirmPassword) {
      setPasswordError({
        message: '새 비밀번호와 비밀번호 확인이 일치하지 않습니다.',
      });
      return;
    }

    setPasswordSubmitting(true);

    try {
      // 비밀번호 변경 API 호출
      await userApi.changePassword({
        currentPassword,
        newPassword,
      });

      // 비밀번호 변경 성공 시 입력값 초기화
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');

      // 기존 JWT 무효화에 맞춰 프론트엔드 로그아웃
      await logout();

      window.alert(
        '비밀번호가 변경되었습니다. 새 비밀번호로 다시 로그인해주세요.'
      );

      navigate(paths.login, { replace: true });

    } catch (e) {
      // 현재 비밀번호 오류, 새 비밀번호 규칙 위반 등
      setPasswordError(parseApiError(e));
    } finally {
      setPasswordSubmitting(false);
    }
  };

  /** US-04 AC1·2: 탈퇴 성공 시 로그아웃, 진행 중 예약·이용 제한이면 서버 안내를 보여 주고 계정은 유지된다 */
  const withdraw = async () => {
    if (!window.confirm(
      '정말 탈퇴할까요? 개인정보가 비식별화되며 되돌릴 수 없습니다.'
    )) {
      return;
    }

    setSubmitting(true);
    setError(null);

    try {
      await userApi.withdraw();
      await logout();
      navigate(paths.login, { replace: true });
    } catch (e) {
      setError(parseApiError(e));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <PageHeader
        title="내 계정"
        stories={['US-03', 'US-04']}
      />

      {/* US-03: 비밀번호 변경 */}
      <section className="panel">
        <h3>비밀번호 변경</h3>

        <p className="hint">
          비밀번호는 8자 이상이며 영문, 숫자, 특수문자를
          모두 포함해야 합니다.
        </p>

        <form
          className="auth-form"
          onSubmit={handleChangePassword}
        >
          <label>
            현재 비밀번호
            <input
              type="password"
              value={currentPassword}
              onChange={(e) =>
                setCurrentPassword(e.target.value)
              }
              autoComplete="current-password"
              required
            />
          </label>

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
            disabled={passwordSubmitting}
          >
            {passwordSubmitting
              ? '변경 중…'
              : '비밀번호 변경'}
          </button>

          <ErrorMessage error={passwordError} />
        </form>
      </section>

      {/* US-04: 회원 탈퇴 */}
      {user?.role === Role.STUDENT && (
        <section className="panel danger-zone">
          <h3>회원 탈퇴</h3>

          <p className="hint">
            진행 중인 예약이 있거나 이용 제한(패널티)
            중이면 탈퇴할 수 없습니다.
          </p>

          <button
            type="button"
            className="danger"
            disabled={submitting}
            onClick={withdraw}
          >
            {submitting ? '처리 중…' : '회원 탈퇴'}
          </button>

          <ErrorMessage error={error} />
        </section>
      )}
    </>
  );
}
