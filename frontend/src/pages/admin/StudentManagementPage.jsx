import { useState } from 'react';
import PageHeader from '../../components/common/PageHeader.jsx';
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
 *  - 검색: adminApi.searchStudents({ studentNo | seatNo })
 *  - 제한 설정/해제: adminApi.setRestriction / releaseRestriction
 *  - 노쇼 초기화: adminApi.resetNoShowCount
 *  - 강제 취소: adminApi.forceCancelReservation(id, { reason, applyPenalty }) — 구현됨 (US-14)
 *
 * TODO(US-13): 강제 취소 대상 예약은 학생 검색 결과(StudentTable 의 onForceCancel)에서 고른다.
 *   US-13 의 검색 응답에 예약 정보 { reservationId, seatNo, startAt, endAt, studentNo } 가 정해지면
 *   onForceCancel 에서 그 예약 객체를 setCancelTarget 으로 넘긴다. 강제 취소 뒤에는 검색 결과를 다시 불러온다.
 */
export default function StudentManagementPage() {
  const [students] = useState([]);
  const [restrictionTarget, setRestrictionTarget] = useState(null);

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
      // TODO(US-13): 검색 결과 다시 불러오기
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
      <StudentSearchForm onSearch={() => {}} />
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
