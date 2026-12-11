package cg.cmmn.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import cg.cmmn.exception.BizException;
import cg.cmmn.login.service.PasswordPolicy;

class PasswordPolicyTest {

	@Test
	@DisplayName("영문·숫자·특수문자 8~20자는 통과")
	void valid() {
		assertThatCode(() -> PasswordPolicy.validate("A0001", "Claim#2026")).doesNotThrowAnyException();
	}

	@ParameterizedTest(name = "[{index}] {1} → {2}")
	@DisplayName("정책 위반은 이유가 드러나는 메시지로 거절")
	@CsvSource(delimiter = '|', value = {
		  "A0001 | Ab#1234            | 8~20자"
		, "A0001 | Abcdefgh#123456789012 | 8~20자"
		, "A0001 | Abcdefgh1          | 영문·숫자·특수문자를 각각"
		, "A0001 | abcdefgh#          | 영문·숫자·특수문자를 각각"
		, "A0001 | 12345678#          | 영문·숫자·특수문자를 각각"
		, "A0001 | xa0001#pass        | 사번"
		, "A0001 | Paaass#12          | 3번 이상 연속"
		, "A0001 | Pass 12#3          | 공백"
		, "A0001 | 비밀번호Pass#1       | 영문·숫자·특수문자만"
	})
	void invalid(String userNo, String pw, String expected) {
		assertThatThrownBy(() -> PasswordPolicy.validate(userNo, pw))
				.isInstanceOf(BizException.class)
				.hasMessageContaining(expected);
	}

	@Test
	@DisplayName("임시 비밀번호는 항상 정책을 통과하고 매번 다르다")
	void tempAlwaysValid() {
		String prev = null;
		for (int i = 0; i < 500; i++) {
			String temp = PasswordPolicy.generateTemp("A0001");
			assertThatCode(() -> PasswordPolicy.validate("A0001", temp)).doesNotThrowAnyException();
			assertThat(temp).hasSize(12).isNotEqualTo(prev);
			prev = temp;
		}
	}
}
