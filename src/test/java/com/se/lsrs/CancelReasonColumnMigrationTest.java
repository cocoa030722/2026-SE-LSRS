package com.se.lsrs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.reservation.domain.CancelReason;

/**
 * Sprint 1 에 만든 DB 는 reservation.cancel_reason 이 ENUM(학생 사유 4개)이다. ddl-auto=update 는 이 열을 고치지 않아
 * Sprint 2 의 관리자 강제 취소 사유(US-14) 저장이 "Data truncated" 로 실패했다 (실제 시연 DB 에서 확인).
 * data.sql 이 옛 ENUM 열을 문자열 열로 바꾸는지 확인한다.
 *
 * MySQL 의 ALTER 는 트랜잭션을 바로 커밋하므로 @Transactional 테스트 클래스와 분리한다. 끝나면 열은 다시 VARCHAR 다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class CancelReasonColumnMigrationTest {

	private static final String COLUMN_TYPE = """
			select column_type from information_schema.columns
			where table_schema = database() and table_name = 'reservation' and column_name = 'cancel_reason'""";

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void 옛_ENUM_취소_사유_열을_data_sql_이_문자열_열로_바꾼다() {
		jdbcTemplate.execute("alter table reservation modify column cancel_reason "
				+ "enum('OTHER','SCHEDULE_CHANGE','SEAT_CHANGE','TIME_CHANGE') null");
		assertThat(jdbcTemplate.queryForObject(COLUMN_TYPE, String.class)).startsWith("enum");

		new ResourceDatabasePopulator(new ClassPathResource("data.sql")).execute(jdbcTemplate.getDataSource());

		assertThat(jdbcTemplate.queryForObject(COLUMN_TYPE, String.class)).isEqualToIgnoringCase("varchar(30)");
	}

	@Test
	void 모든_취소_사유_이름이_열_길이_30자_안에_든다() {
		assertThat(Arrays.stream(CancelReason.values()).map(Enum::name)).allMatch(name -> name.length() <= 30);
	}

}
