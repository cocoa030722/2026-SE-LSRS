package com.se.lsrs.user.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * US-09: 데모용 단말기 키 기본값이 백엔드와 화면에서 같은지 확인한다.
 * 별도 설정 없이 키오스크 체크인이 동작하려면 두 값이 같아야 한다. 한쪽만 바꾸면 체크인이 401 이 된다.
 * Gradle 테스트의 작업 디렉터리는 프로젝트 루트다.
 */
class DeviceKeyDefaultsTest {

	@Test
	void 백엔드_기본_키와_화면_기본_키가_같고_32자_이상이다() throws IOException {
		String properties = Files.readString(Path.of("src/main/resources/application.properties"),
				StandardCharsets.UTF_8);
		String frontendEnv = Files.readString(Path.of("frontend/.env.development"), StandardCharsets.UTF_8);

		String backendKey = find(properties, "(?m)^app\\.device\\.key=\\$\\{DEVICE_KEY:([^}]*)}\\s*$");
		String frontendKey = find(frontendEnv, "(?m)^VITE_DEVICE_KEY=(\\S*)\\s*$");

		assertThat(backendKey).hasSizeGreaterThanOrEqualTo(32);
		assertThat(frontendKey).isEqualTo(backendKey);
	}

	private static String find(String text, String regex) {
		Matcher matcher = Pattern.compile(regex).matcher(text);
		assertThat(matcher.find()).as("패턴 %s", regex).isTrue();
		return matcher.group(1);
	}

}
