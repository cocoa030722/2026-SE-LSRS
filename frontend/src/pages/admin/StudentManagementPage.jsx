import { useState } from 'react';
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
 * 데이터 흐름(예정)
 *  - 검색: adminApi.searchStudents({ studentNo | seatNo }) — 구현됨. 응답 항목의 reservations 가 강제 취소 대상이다
 *  - 제한 설정/해제: adminApi.setRestriction / releaseRestriction
 *  - 노쇼 초기화: adminApi.resetNoShowCount
 *  - 강제 취소: adminApi.forceCancelReservation(id, { reason, applyPenalty }) — 구현됨 (US-14)
 *
 * 강제 취소 대상은 검색 결과 학생의 reservations 항목 { reservationId, seatNo, startAt, endAt, studentNo } 이다.
 * StudentTable 이 onForceCancel(reservation) 으로 그 항목을 넘긴다. 강제 취소 뒤에는 마지막 검색을 다시 불러온다.
 * 검색 폼·학생 표·제한 대화상자의 화면 구현은 US-13 담당이 한다.
 */
export default function StudentManagementPage() {
  const [students, setStudents] = useState([]);
  const [lastSearch, setLastSearch] = useState(null);
  const [searchError, setSearchError] = useState(null);
  const [restrictionTarget, setRestrictionTarget] = useState(null);

  // US-13 AC1 학생 검색. 강제 취소 뒤 다시 부르려고 조건을 기억한다.
  const search = async (params) => {
    setLastSearch(params);
    setSearchError(null);
    try {
      const response = await adminApi.searchStudents(params);
      setStudents(response.data);
    } catch (error) {
      setStudents([]);
      setSearchError(parseApiError(error));
    }
  };

  // US-14 강제 취소
  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelling, setCancelling] = useState(false);
  const [cancelError, setCancelError] = useState(null);
  const [notice, setNotice] = useState(null);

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
      if (lastSearch) await search(lastSearch);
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
      <StudentSearchForm onSearch={search} />
      <ErrorMessage error={searchError} />
      <StudentTable
        students={students}
        onSetRestriction={setRestrictionTarget}
        onReleaseRestriction={() => {}}
        onResetNoShow={() => {}}
        onForceCancel={openForceCancel}
      />
      <RestrictionDialog
        open={restrictionTarget !== null}
        student={restrictionTarget}
        onClose={() => setRestrictionTarget(null)}
        onConfirm={() => {}}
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
