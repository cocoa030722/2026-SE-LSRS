import { useState } from 'react';
import EmptyState from '../common/EmptyState.jsx';
import { Role } from '../../constants/roles.js';

const ROLE_LABEL = Object.freeze({ [Role.ADMIN]: '관리자', [Role.STUDENT]: '학생' });
const STATUS_LABEL = Object.freeze({ ACTIVE: '활성', PENDING: '인증 대기' });

/** 사용자 표: 행마다 권한 부여 또는 회수 버튼 */
function UserTable({ users, busy, currentLoginId, emptyMessage, onChangeRole }) {
  if (users.length === 0) return <EmptyState message={emptyMessage} />;
  return (
    <table className="data-table">
      <thead>
        <tr>
          <th>ID(학번)</th>
          <th>역할</th>
          <th>계정 상태</th>
          <th aria-label="동작" />
        </tr>
      </thead>
      <tbody>
        {users.map((user) => (
          <tr key={user.userId}>
            <td>
              {user.loginId}
              {user.loginId === currentLoginId && ' (나)'}
            </td>
            <td>{ROLE_LABEL[user.role] ?? user.role}</td>
            <td>{STATUS_LABEL[user.status] ?? user.status}</td>
            <td>
              {user.role === Role.ADMIN ? (
                <button type="button" onClick={() => onChangeRole(user, Role.STUDENT)} disabled={busy}>
                  권한 회수
                </button>
              ) : (
                <button type="button" className="primary" onClick={() => onChangeRole(user, Role.ADMIN)} disabled={busy}>
                  관리자 권한 부여
                </button>
              )}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

/**
 * 관리자 권한 부여·회수 (FR-A-13, US-16).
 *  - 현재 관리자 목록에서 회수, ID(학번) 검색 결과에서 부여·회수한다 (AC1·2).
 *  - 마지막 관리자 회수 거부(AC3)는 서버가 판단하고, 화면은 서버 안내를 보여 준다.
 *
 * @param {{
 *   admins: Array<{ userId, loginId, role, status }>,
 *   searchResults: Array<object> | null,
 *   busy: boolean,
 *   currentLoginId: string | undefined,
 *   onSearch: (loginId: string) => void,
 *   onChangeRole: (user: object, role: string) => void,
 * }} props searchResults 가 null 이면 아직 검색하지 않은 상태
 */
export default function UserRoleForm({ admins, searchResults, busy, currentLoginId, onSearch, onChangeRole }) {
  const [loginId, setLoginId] = useState('');

  const handleSubmit = (event) => {
    event.preventDefault();
    if (loginId.trim()) onSearch(loginId.trim());
  };

  return (
    <>
      <section className="panel">
        <h3>현재 관리자</h3>
        <p className="hint">마지막 남은 관리자의 권한은 회수할 수 없습니다.</p>
        <UserTable
          users={admins}
          busy={busy}
          currentLoginId={currentLoginId}
          emptyMessage="관리자가 없습니다."
          onChangeRole={onChangeRole}
        />
      </section>

      <section className="panel">
        <h3>사용자 찾기</h3>
        <form className="inline-form" onSubmit={handleSubmit}>
          <label>
            ID(학번)
            <input value={loginId} onChange={(e) => setLoginId(e.target.value)} placeholder="예: 20260001" required />
          </label>
          <button type="submit" disabled={busy}>
            검색
          </button>
        </form>
        {searchResults !== null && (
          <div className="search-results">
            <UserTable
              users={searchResults}
              busy={busy}
              currentLoginId={currentLoginId}
              emptyMessage="일치하는 사용자가 없습니다."
              onChangeRole={onChangeRole}
            />
          </div>
        )}
      </section>
    </>
  );
}
