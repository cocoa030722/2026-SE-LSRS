package com.se.lsrs.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;

/** US-01 AC1: 가입하면 인증 링크가 메일로 간다. */
@ExtendWith(MockitoExtension.class)
class VerificationMailServiceTest {

	@Mock
	private AuthService authService;

	@Mock
	private JavaMailSender mailSender;

	private VerificationMailService service() {
		return new VerificationMailService(authService, mailSender, "http://127.0.0.1:5173", "noreply@lsrs.local");
	}

	@Test
	void 가입하면_인증_링크를_가입_이메일로_보낸다() {
		given(authService.signup("20260009", "s9@univ.ac.kr", "Passw0rd!")).willReturn("token-123");

		service().signupAndSend("20260009", "s9@univ.ac.kr", "Passw0rd!");

		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(sent.capture());
		assertThat(sent.getValue().getTo()).containsExactly("s9@univ.ac.kr");
		assertThat(sent.getValue().getText()).contains("http://127.0.0.1:5173/verify-email?token=token-123");
	}

	@Test
	void 가입이_거부되면_메일을_보내지_않는다() {
		given(authService.signup("20260009", "s9@univ.ac.kr", "1234"))
			.willThrow(new BusinessException(ErrorCode.INVALID_INPUT));

		assertThatThrownBy(() -> service().signupAndSend("20260009", "s9@univ.ac.kr", "1234"))
			.isInstanceOf(BusinessException.class);
		verify(mailSender, never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void 메일_서버_오류여도_가입은_유지된다() {
		given(authService.signup("20260009", "s9@univ.ac.kr", "Passw0rd!")).willReturn("token-123");
		willThrow(new MailSendException("down")).given(mailSender).send(any(SimpleMailMessage.class));

		assertThatCode(() -> service().signupAndSend("20260009", "s9@univ.ac.kr", "Passw0rd!"))
			.doesNotThrowAnyException();
	}

}
