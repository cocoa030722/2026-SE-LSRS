import { useCallback, useEffect, useState } from 'react';
import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import UserRoleForm from '../../components/admin/UserRoleForm.jsx';
import { adminApi } from '../../api/adminApi.js';
import { useAuth } from '../../auth/useAuth.js';
import { Role } from '../../constants/roles.js';
import { parseApiError } from '../../utils/apiError.js';

/**
 * 관리자 권한 부여·회수 (US-16, Sprint 2)
 *  1. 현재 관리자 목록: adminApi.searchUsers({ role: 'ADMIN' })
 *  2. 대상 찾기: adminApi.searchUsers({ loginId }) (학생 검색 US-13 은 학생만 보여 주므로 따로 쓴다)
 *  3. 변경: adminApi.updateUserRole(userId, { role }) → 목록 다시 조회
 * 서버가 대상의 기존 토큰을 무효화하므로 새 권한은 대상의 다음 로그인부터 반영된다 (AC1·2).
 * 자기 권한을 회수하면 내 토큰도 무효가 되어 다음 요청에서 로그인 화면으로 이동한다.
 */
export default function UserRoleManagementPage() {
  const { user: currentUser } = useAuth();
  const [admins, setAdmins] = useState([]);
  const [searchResults, setSearchResults] = useState(null);
  const [lastLoginId, setLastLoginId] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [notice, setNotice] = useState(null);

  const loadAdmins = useCallback(async () => {
    try {
      const response = await adminApi.searchUsers({ role: Role.ADMIN });
      setAdmins(response.data);
    } catch (err) {
      setError(parseApiError(err));
    }
  }, []);

  useEffect(() => {
    loadAdmins();
  }, [loadAdmins]);

  const search = async (loginId) => {
    setBusy(true);
    setError(null);
    try {
      const response = await adminApi.searchUsers({ loginId });
      setSearchResults(response.data);
      setLastLoginId(loginId);
    } catch (err) {
      setError(parseApiError(err));
    } finally {
      setBusy(false);
    }
  };

  const changeRole = async (target, role) => {
    const self = target.loginId === currentUser?.loginId;
    const granting = role === Role.ADMIN;
    const action = granting ? '관리자 권한을 부여' : '관리자 권한을 회수';
    const question = granting
      ? `${target.loginId}에게 관리자 권한을 부여할까요?`
      : `${target.loginId}의 관리자 권한을 회수할까요?`;
    const warning = self && !granting ? '\n내 권한을 회수하면 곧바로 로그아웃됩니다.' : '';
    if (!window.confirm(question + warning)) return;

    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await adminApi.updateUserRole(target.userId, { role });
      setNotice(`${target.loginId}: ${action}했습니다. 대상 사용자의 다음 로그인부터 반영됩니다.`);
      await loadAdmins();
      if (lastLoginId) {
        const response = await adminApi.searchUsers({ loginId: lastLoginId });
        setSearchResults(response.data);
      }
    } catch (err) {
      setError(parseApiError(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="권한 관리" stories={['US-16']} />
      {notice && <p className="notice">{notice}</p>}
      <ErrorMessage error={error} />
      <UserRoleForm
        admins={admins}
        searchResults={searchResults}
        busy={busy}
        currentLoginId={currentUser?.loginId}
        onSearch={search}
        onChangeRole={changeRole}
      />
    </>
  );
}
