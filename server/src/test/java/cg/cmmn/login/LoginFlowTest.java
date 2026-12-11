package cg.cmmn.login;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

class LoginFlowTest extends NxTestSupport {

	@Test
	@DisplayName("로그인 성공: 세션 재발급, 사용자정보와 권한별 메뉴 반환, 비밀번호 해시는 응답에 없음")
	void loginSuccess() throws Exception {
		MockHttpSession before = new MockHttpSession();
		String beforeId = before.getId();

		NxResult r = exchange("/login/login.do", nxParams("USER_NO", "A0001", "PASSWORD", "1234"), before);

		assertThat(errorCode(r.data())).isEqualTo(NxErrorCode.OK);
		assertThat(r.session().getId()).as("세션 고정 방지: 새 세션").isNotEqualTo(beforeId);

		Map<String, Object> user = rows(r.data(), "dsUserInfo").get(0);
		assertThat(user).containsEntry("USER_NO", "A0001").containsEntry("GWONHAN_CD", "02");
		assertThat(user).doesNotContainKey("PASSWORD_HASH");

		List<Map<String, Object>> menu = rows(r.data(), "dsMenu");
		assertThat(menu).extracting(m -> m.get("MENU_ID")).containsExactly("SS", "SS01001");
	}

	@Test
	@DisplayName("없는 사번과 틀린 비밀번호는 같은 메시지 (사번 존재 여부 노출 금지)")
	void loginFailSameMessage() throws Exception {
		NxPlatformData noUser = call("/login/login.do", nxParams("USER_NO", "NOBODY", "PASSWORD", "1234"), new MockHttpSession());
		NxPlatformData wrongPw = call("/login/login.do", nxParams("USER_NO", "A0001", "PASSWORD", "wrong"), new MockHttpSession());

		assertThat(errorCode(noUser)).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(errorMsg(noUser)).isEqualTo(errorMsg(wrongPw));
	}

	@Test
	@DisplayName("5회 실패하면 잠기고, 실패횟수 증가는 롤백되지 않는다")
	void lockAfterFiveFailures() throws Exception {
		for (int i = 0; i < 5; i++) {
			call("/login/login.do", nxParams("USER_NO", "A0002", "PASSWORD", "wrong"), new MockHttpSession());
		}
		assertThat(jdbc.queryForObject("SELECT LOGIN_FAIL_CNT FROM CM_USER_M WHERE USER_NO = 'A0002'", Integer.class)).isEqualTo(5);

		NxPlatformData pd = call("/login/login.do", nxParams("USER_NO", "A0002", "PASSWORD", "1234"), new MockHttpSession());
		assertThat(errorMsg(pd)).contains("잠겼습니다");
	}

	@Test
	@DisplayName("세션 없이 업무 URL 호출 → -9009")
	void noSession() throws Exception {
		NxPlatformData pd = call("/sg01_001_t/selectMain.do", nxParams(), new MockHttpSession());

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.SESSION_EXPIRED);
	}

	@Test
	@DisplayName("메뉴 권한 없는 화면 URL을 직접 호출하면 서버에서 차단 (손해사정사 → 사고접수 화면)")
	void blockScreenWithoutMenuAuth() throws Exception {
		MockHttpSession sajeongsa = login("A0001");

		NxPlatformData pd = call("/sg01_001_t/selectMain.do", nxParams(), sajeongsa);

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(errorMsg(pd)).isEqualTo("해당 화면을 사용할 권한이 없습니다.");
	}

	@Test
	@DisplayName("로그아웃 후에는 세션 만료로 처리")
	void logout() throws Exception {
		MockHttpSession session = login("M0001");
		call("/login/logout.do", nxParams(), session);

		assertThat(session.isInvalid()).isTrue();
	}
}
