package com.se.lsrs.user.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.se.lsrs.user.repository.UserRepository;

/**
 * 이용 제한 자동 해제 (FR-X-12, US-11 AC2: "3일 후 자동으로 해제되며, 해제 시 카운터는 0으로 초기화된다").
 *
 * 해제 시각이 지난 사용자를 찾아 User.releaseIfExpired() 로 제한을 풀고 노쇼 카운터를 0으로 만든다.
 * 예약 가능 여부는 해제 시각만 보므로(User.isRestricted) 이 작업이 늦어도 예약은 막히지 않는다.
 * 이 작업은 남아 있는 카운터를 0으로 되돌리는 일을 맡는다.
 *
 * 사용자마다 따로 트랜잭션을 연다. 한 명의 처리가 실패해도 나머지는 해제된다.
 * 사용자 행을 잠근 뒤 다시 확인하므로, 그사이 관리자가 제한을 늘렸으면(US-13) 해제하지 않는다.
 */
@Service
public class RestrictionReleaseService {

	private static final Logger log = LoggerFactory.getLogger(RestrictionReleaseService.class);

	private final UserRepository userRepository;

	private final TransactionTemplate transactionTemplate;

	private final Clock clock;

	public RestrictionReleaseService(UserRepository userRepository, PlatformTransactionManager transactionManager,
			Clock clock) {
		this.userRepository = userRepository;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** @return 실제로 해제한 사용자 수 */
	public int releaseExpired() {
		LocalDateTime now = LocalDateTime.now(clock);
		List<Long> userIds = userRepository.findIdsWithExpiredRestriction(now);
		int released = 0;
		for (Long userId : userIds) {
			try {
				Boolean done = transactionTemplate.execute(status -> userRepository.findByIdForUpdate(userId)
					.map(user -> user.releaseIfExpired(now))
					.orElse(false));
				if (Boolean.TRUE.equals(done)) {
					released++;
				}
			}
			catch (RuntimeException e) {
				log.error("이용 제한 자동 해제 실패: userId={}", userId, e);
			}
		}
		log.info("이용 제한 자동 해제: 대상={}명, 해제={}명", userIds.size(), released);
		return released;
	}

}
