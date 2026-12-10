import { useCallback, useEffect, useState } from 'react';
import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import StudentSearchForm from '../../components/admin/StudentSearchForm.jsx';
import StudentTable from '../../components/admin/StudentTable.jsx';
import RestrictionDialog from '../../components/admin/RestrictionDialog.jsx';
import ForceCancelDialog from '../../components/admin/ForceCancelDialog.jsx';
import { adminApi } from '../../api/adminApi.js';
import { parseApiError } from '../../utils/apiError.js';

/**
 * 학생 검색·이용 제한 관리 (US-13) 및 예약 강제 취소 (US-14), Sprint 2
 *
 * 데이터 흐름
 *  - 검색: adminApi.searchStudents({ studentNo, seatNo }). 처음 들어오면 전체 학생을 불러온다 (FR-A-10, AC1)
 *  - 제한 설정: adminApi.setRestriction(id, { until }) (AC2·3)
 *  - 제한 해제: adminApi.releaseRestriction(id). 제한이 풀리고 노쇼 카운터가 0이 된다 (AC2)
 *  - 노쇼 초기화: adminApi.resetNoShowCount(id). 제한은 그대로 둔다 (AC4)
 *  - 강제 취소: adminApi.forceCancelReservation(id, { reason, applyPenalty }) (US-14)
 *
 * 강제 취소 대상은 검색 결과 학생의 reservations 항목 { reservationId, seatNo, startAt, endAt, studentNo } 이다.
 * 모든 변경 뒤에는 마지막 검색을 다시 불러와 노쇼 횟수·제한 상태·예약 목록을 서버 값으로 맞춘다.
 */
export default function StudentManagementPage() {
  const [students, setStudents] = useState(null);
  const [lastSearch, setLastSearch] = useState({});
  const [searchError, setSearchError] = useState(null);
  const [loading, setLoading] = useState(false);
  const [notice, setNotice] = useState(null);

  // US-13 AC1 학생 검색. 변경 뒤 다시 부르려고 조건을 기억한다.
  const search = useCallback(async (params) => {
    setLastSearch(params);
    setSearchError(null);
    setLoading(true);
    try {
      const response = await adminApi.searchStudents(params);
      setStudents(response.data);
    } catch (error) {
      setStudents(null);
      setSearchError(parseApiError(error));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    search({});
  }, [search]);

  const startSearch = (params) => {
    setNotice(null);
    search(params);
  };

  // 행 동작(제한 해제·노쇼 초기화) 공통 처리
  const [actionBusy, setActionBusy] = useState(false);
  const [actionError, setActionError] = useState(null);

  const runRowAction = async (action, doneMessage) => {
    setActionBusy(true);
    setActionError(null);
    setNotice(null);
    try {
      await action();
      setNotice(doneMessage);
      await search(lastSearch);
    } catch (error) {
      setActionError(parseApiError(error));
    } finally {
      setActionBusy(false);
    }
  };

  const releaseRestriction = (student) =>
    runRowAction(
      () => adminApi.releaseRestriction(student.studentId),
      `${student.loginId} 학생의 이용 제한을 해제했습니다. 노쇼 횟수도 0으로 초기화했습니다.`,
    );

  const resetNoShow = (student) =>
    runRowAction(
      () => adminApi.resetNoShowCount(student.studentId),
      `${student.loginId} 학생의 노쇼 이력을 초기화했습니다.`,
    );

  // US-13 AC2·3 이용 제한 설정
  const [restrictionTarget, setRestrictionTarget] = useState(null);
  const [restricting, setRestricting] = useState(false);
  const [restrictionError, setRestrictionError] = useState(null);

  const openRestriction = (student) => {
    setNotice(null);
    setRestrictionError(null);
    setRestrictionTarget(student);
  };

  const confirmRestriction = async (until) => {
    setRestricting(true);
    setRestrictionError(null);
    try {
      const response = await adminApi.setRestriction(restrictionTarget.studentId, { until });
      setRestrictionTarget(null);
      setNotice(
        `${response.data.loginId} 학생을 ${String(response.data.restrictedUntil).replace('T', ' ').slice(0, 16)}까지 이용 제한했습니다.`,
      );
      await search(lastSearch);
    } catch (error) {
      setRestrictionError(parseApiError(error));
    } finally {
      setRestricting(false);
    }
  };

  // US-14 강제 취소
  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelling, setCancelling] = useState(false);
  const [cancelError, setCancelError] = useState(null);

  const openForceCancel = (reservation) => {
    setNotice(null);
    setCancelError(null);
    setCancelTarget(reservation);
  };

  const confirmForceCancel = async (body) => {
    setCancelling(true);
    setCancelError(null);
    try {
      const response = await adminApi.forceCancelReservation(cancelTarget.reservationId, body);
      setCancelTarget(null);
      const penalty = response.data.penaltyApplied ? ' 노쇼 패널티를 부여했습니다.' : '';
      setNotice(`예약 #${response.data.reservationId}을(를) 강제 취소했습니다. 좌석은 바로 가용 상태입니다.${penalty}`);
      // 취소된 예약이 목록에서 빠지고 노쇼 횟수·제한 상태가 갱신되도록 다시 검색한다
      await search(lastSearch);
    } catch (error) {
      setCancelError(parseApiError(error));
    } finally {
      setCancelling(false);
    }
  };

  return (
    <>
      <PageHeader title="학생 관리" stories={['US-13', 'US-14']} />
      {notice && <p className="notice">{notice}</p>}
      <StudentSearchForm busy={loading} onSearch={startSearch} />
      <ErrorMessage error={searchError} />
      <ErrorMessage error={actionError} />
      {loading && students === null ? (
        <p className="loading">불러오는 중…</p>
      ) : (
        <StudentTable
          students={students}
          busy={actionBusy || loading}
          onSetRestriction={openRestriction}
          onReleaseRestriction={releaseRestriction}
          onResetNoShow={resetNoShow}
          onForceCancel={openForceCancel}
        />
      )}
      <RestrictionDialog
        open={restrictionTarget !== null}
        student={restrictionTarget}
        submitting={restricting}
        error={restrictionError}
        onClose={() => setRestrictionTarget(null)}
        onConfirm={confirmRestriction}
      />
      <ForceCancelDialog
        open={cancelTarget !== null}
        reservation={cancelTarget}
        submitting={cancelling}
        error={cancelError}
        onClose={() => setCancelTarget(null)}
        onConfirm={confirmForceCancel}
      />
    </>
  );
}
