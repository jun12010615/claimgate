package cg.cmmn.cm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

/**
 * 사용자 관리(cm01_001_t) + 본인 비밀번호 변경 + 임시 비밀번호 변경 강제 + 계정 변경 시 세션 무효화
 */
class UserAdminFlowTest extends NxTestSupport {

	private static final String NEW_PW = "Claim#2026";

	/* ------------------------------------------------------------------ 도우미 */

	private NxPlatformData save(MockHttpSession s, Map<String, Object> row) throws Exception {
		return call("/cm01_001_t/saveMain.do", nxDataset("dsMain", List.of(row), "PGM_ID", "cm01_001_t"), s);
	}

	private Map<String, Object> newUser(String userNo, String nm, String gwonhan, String team) {
		return row("_ROWTYPE", "I", "USER_NO", userNo, "USER_NM", nm, "GWONHAN_CD", gwonhan, "TEAM_CD", team, "SAYONG_YN", "Y");
	}

	/** 현재 DB 값으로 수정 행을 만든다 (VERSION_NO 포함) */
	private Map<String, Object> updRow(String userNo) {
		Map<String, Object> cur = jdbc.queryForMap(
				"SELECT USER_NO, USER_NM, GWONHAN_CD, TEAM_CD, SAYONG_YN, VERSION_NO FROM CM_USER_M WHERE USER_NO = ?", userNo);
		Map<String, Object> r = row("_ROWTYPE", "U");
		cur.forEach((k, v) -> r.put(k, v == null ? "" : v.toString()));
		return r;
	}

	private String version(String userNo) {
		return jdbc.queryForObject("SELECT VERSION_NO FROM CM_USER_M WHERE USER_NO = ?", String.class, userNo);
	}

	private NxResult loginWith(String userNo, String pw) throws Exception {
		return exchange("/login/login.do", nxParams("USER_NO", userNo, "PASSWORD", pw), new MockHttpSession());
	}

	private NxPlatformData changePw(MockHttpSession s, String cur, String next) throws Exception {
		return call("/login/changePassword.do", nxParams("CUR_PASSWORD", cur, "NEW_PASSWORD", next), s);
	}

	private NxPlatformData sagoList(MockHttpSession s) throws Exception {
		String today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
		return call("/sg01_001_t/selectMain.do", nxParams("JEOPSU_DT_FROM", today, "JEOPSU_DT_TO", today), s);
	}

	/* ------------------------------------------------------------------ 등록 → 임시 비밀번호 → 변경 강제 */

	@Test
	@DisplayName("등록하면 임시 비밀번호를 한 번 돌려주고, DB에는 해시만 저장")
	void registerReturnsTempPasswordOnce() throws Exception {
		NxPlatformData pd = save(login("Z0001"), newUser("r0002", "신접수", "01", ""));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		Map<String, Object> temp = rows(pd, "dsTempPw").get(0);
		assertThat(temp).containsEntry("USER_NO", "R0002");   // 대문자로 정규화
		String tempPw = (String) temp.get("TEMP_PASSWORD");
		assertThat(tempPw).hasSize(12);

		Map<String, Object> db = jdbc.queryForMap("SELECT PASSWORD_HASH, PW_CHG_REQ_YN, INS_ID FROM CM_USER_M WHERE USER_NO = 'R0002'");
		assertThat((String) db.get("PASSWORD_HASH")).startsWith("$2a$").doesNotContain(tempPw);
		assertThat(db).containsEntry("PW_CHG_REQ_YN", "Y").containsEntry("INS_ID", "Z0001");

		// 목록 조회에는 비밀번호 관련 값이 없다
		List<Map<String, Object>> list = rows(call("/cm01_001_t/selectMain.do", nxParams("SEARCH", "R0002"), login("Z0001")), "dsResult");
		assertThat(list).hasSize(1);
		assertThat(list.get(0)).doesNotContainKeys("PASSWORD_HASH", "TEMP_PASSWORD");
	}

	@Test
	@DisplayName("임시 비밀번호로 로그인 → 변경 전에는 업무 URL 차단(서버) → 변경 후 사용 가능, 다음 로그인은 변경 강제 없음")
	void forcedChangeFlow() throws Exception {
		String tempPw = (String) rows(save(login("Z0001"), newUser("R0002", "신접수", "01", "")), "dsTempPw").get(0).get("TEMP_PASSWORD");

		NxResult first = loginWith("R0002", tempPw);
		assertThat(errorCode(first.data())).isEqualTo(NxErrorCode.OK);
		assertThat(rows(first.data(), "dsUserInfo").get(0)).containsEntry("PW_CHG_REQ_YN", "Y");
		MockHttpSession s = first.session();

		NxPlatformData blocked = sagoList(s);
		assertThat(errorCode(blocked)).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(errorMsg(blocked)).contains("임시 비밀번호");

		NxPlatformData weak = changePw(s, tempPw, "password1");
		assertThat(errorMsg(weak)).contains("영문·숫자·특수문자");

		NxPlatformData ok = changePw(s, tempPw, NEW_PW);
		assertThat(errorCode(ok)).as(errorMsg(ok)).isEqualTo(NxErrorCode.OK);

		assertThat(errorCode(sagoList(s))).as("같은 세션에서 바로 업무 가능").isEqualTo(NxErrorCode.OK);

		NxResult again = loginWith("R0002", NEW_PW);
		assertThat(rows(again.data(), "dsUserInfo").get(0)).containsEntry("PW_CHG_REQ_YN", "N");
		assertThat(errorCode(loginWith("R0002", tempPw).data())).as("임시 비밀번호는 더 이상 안 됨").isEqualTo(NxErrorCode.BIZ_ERROR);
	}

	/* ------------------------------------------------------------------ 본인 비밀번호 변경 */

	@Test
	@DisplayName("본인 변경: 현재 비밀번호와 같은 새 비밀번호·현재 비밀번호 틀림은 거절")
	void changeOwnPasswordRules() throws Exception {
		MockHttpSession s = login("A0001");

		assertThat(errorMsg(changePw(s, "wrong", NEW_PW))).isEqualTo("현재 비밀번호가 올바르지 않습니다.");
		assertThat(errorMsg(changePw(s, "1234", "1234"))).contains("8~20자");

		jdbc.update("UPDATE CM_USER_M SET PASSWORD_HASH = (SELECT PASSWORD_HASH FROM CM_USER_M WHERE USER_NO = 'R0001') WHERE USER_NO = 'A0001'");
		assertThat(errorCode(changePw(s, "1234", NEW_PW))).isEqualTo(NxErrorCode.OK);
		assertThat(errorMsg(changePw(s, NEW_PW, NEW_PW))).contains("현재 비밀번호와 같습니다");
	}

	@Test
	@DisplayName("본인 변경에서 현재 비밀번호를 5회 틀리면 잠기고 세션도 끊긴다 (실패횟수는 롤백되지 않음)")
	void changePasswordLocksAfterFiveFailures() throws Exception {
		MockHttpSession s = login("A0002");
		NxPlatformData last = null;
		for (int i = 0; i < 5; i++) {
			last = changePw(s, "wrong", NEW_PW);
		}
		assertThat(errorMsg(last)).contains("잠겼습니다");
		assertThat(jdbc.queryForObject("SELECT LOGIN_FAIL_CNT FROM CM_USER_M WHERE USER_NO = 'A0002'", Integer.class)).isEqualTo(5);
		assertThat(errorCode(changePw(s, "1234", NEW_PW))).isEqualTo(NxErrorCode.SESSION_EXPIRED);
	}

	@Test
	@DisplayName("비밀번호를 바꾸면 같은 사번으로 열려 있던 다른 세션은 끊긴다")
	void changePasswordKillsOtherSessions() throws Exception {
		MockHttpSession pc1 = login("A0001");
		MockHttpSession pc2 = login("A0001");

		assertThat(errorCode(changePw(pc1, "1234", NEW_PW))).isEqualTo(NxErrorCode.OK);

		assertThat(errorCode(call("/ss01_001_t/selectMain.do", nxParams(), pc1))).isEqualTo(NxErrorCode.OK);
		assertThat(errorCode(call("/ss01_001_t/selectMain.do", nxParams(), pc2))).isEqualTo(NxErrorCode.SESSION_EXPIRED);
	}

	/* ------------------------------------------------------------------ 관리자 기능 */

	@Test
	@DisplayName("관리자가 아니면 사용자 관리 URL을 직접 호출해도 차단")
	void nonAdminBlocked() throws Exception {
		NxPlatformData pd = call("/cm01_001_t/selectMain.do", nxParams(), login("M0001"));

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(errorMsg(pd)).isEqualTo("해당 화면을 사용할 권한이 없습니다.");
	}

	@Test
	@DisplayName("관리자 메뉴에 시스템관리 > 사용자 관리가 보인다")
	void adminMenu() throws Exception {
		NxResult r = loginWith("Z0001", "1234");
		assertThat(rows(r.data(), "dsMenu")).extracting(m -> m.get("MENU_ID")).contains("CM", "CM01001");
	}

	@Test
	@DisplayName("비밀번호 초기화: 기존 세션 끊김, 옛 비밀번호 불가, 임시 비밀번호로 로그인하면 변경 강제")
	void resetPassword() throws Exception {
		MockHttpSession target = login("A0003");
		NxPlatformData pd = call("/cm01_001_t/saveResetPassword.do",
				nxParams("USER_NO", "A0003", "VERSION_NO", version("A0003")), login("Z0001"));
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		String tempPw = pd.getVariable("TEMP_PASSWORD");

		assertThat(errorCode(call("/ss01_001_t/selectMain.do", nxParams(), target))).isEqualTo(NxErrorCode.SESSION_EXPIRED);
		assertThat(errorCode(loginWith("A0003", "1234").data())).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(rows(loginWith("A0003", tempPw).data(), "dsUserInfo").get(0)).containsEntry("PW_CHG_REQ_YN", "Y");
	}

	@Test
	@DisplayName("잠금 해제 후 다시 로그인 가능, 잠기지 않은 계정은 해제 대상 아님")
	void unlock() throws Exception {
		for (int i = 0; i < 5; i++) {
			loginWith("A0002", "wrong");
		}
		MockHttpSession admin = login("Z0001");
		NxPlatformData pd = call("/cm01_001_t/saveUnlock.do", nxParams("USER_NO", "A0002", "VERSION_NO", version("A0002")), admin);
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(errorCode(loginWith("A0002", "1234").data())).isEqualTo(NxErrorCode.OK);

		NxPlatformData notLocked = call("/cm01_001_t/saveUnlock.do", nxParams("USER_NO", "A0002", "VERSION_NO", version("A0002")), admin);
		assertThat(errorMsg(notLocked)).contains("잠긴 계정이 아닙니다");
	}

	@Test
	@DisplayName("관리자 본인은 권한을 내리거나 사용중지할 수 없다 (관리자 0명 방지)")
	void adminCannotDemoteSelf() throws Exception {
		MockHttpSession admin = login("Z0001");

		Map<String, Object> demote = updRow("Z0001");
		demote.put("GWONHAN_CD", "01");
		assertThat(errorMsg(save(admin, demote))).contains("본인의 권한 변경이나 사용중지");

		Map<String, Object> stop = updRow("Z0001");
		stop.put("SAYONG_YN", "N");
		assertThat(errorMsg(save(admin, stop))).contains("본인의 권한 변경이나 사용중지");
	}

	@Test
	@DisplayName("진행 중인 담당 사고가 있으면 사용중지 불가 (재배정 먼저)")
	void cannotStopUserWithOpenCases() throws Exception {
		Map<String, Object> stop = updRow("A0001");   // 시드: 배정·심사중 사고 담당
		stop.put("SAYONG_YN", "N");

		NxPlatformData pd = save(login("Z0001"), stop);
		assertThat(errorMsg(pd)).contains("진행 중인 담당 사고가").contains("재배정");
		assertThat(jdbc.queryForObject("SELECT SAYONG_YN FROM CM_USER_M WHERE USER_NO = 'A0001'", String.class)).isEqualTo("Y");
	}

	@Test
	@DisplayName("사용중지하면 그 사용자의 열린 세션이 끊기고 다시 로그인할 수 없다")
	void stopUserKillsSession() throws Exception {
		MockHttpSession target = login("R0001");
		Map<String, Object> stop = updRow("R0001");
		stop.put("SAYONG_YN", "N");

		NxPlatformData pd = save(login("Z0001"), stop);
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);

		NxPlatformData after = sagoList(target);
		assertThat(errorCode(after)).isEqualTo(NxErrorCode.SESSION_EXPIRED);
		assertThat(errorMsg(after)).contains("계정 정보가 변경");
		assertThat(errorCode(loginWith("R0001", "1234").data())).isEqualTo(NxErrorCode.BIZ_ERROR);
	}

	@Test
	@DisplayName("권한을 바꾸면 기존 세션이 끊겨, 옛 권한으로 계속 쓰지 못한다")
	void gwonhanChangeKillsSession() throws Exception {
		MockHttpSession teamjang = login("M0002");
		Map<String, Object> chg = updRow("M0002");
		chg.put("GWONHAN_CD", "01");
		chg.put("TEAM_CD", "");

		assertThat(errorCode(save(login("Z0001"), chg))).isEqualTo(NxErrorCode.OK);
		assertThat(errorCode(call("/ss01_002_t/selectMain.do", nxParams(), teamjang))).isEqualTo(NxErrorCode.SESSION_EXPIRED);
	}

	@Test
	@DisplayName("입력 검증: 사정사·팀장은 팀 필수 / 사번 형식 / 중복 사번 / 삭제 불가")
	void validation() throws Exception {
		MockHttpSession admin = login("Z0001");

		assertThat(errorMsg(save(admin, newUser("A0009", "팀없음", "02", "")))).contains("팀 이(가) 필수");
		assertThat(errorMsg(save(admin, newUser("A-01", "형식", "01", "")))).contains("영문 대문자·숫자 4~20자");
		assertThat(errorMsg(save(admin, newUser("A0001", "중복", "02", "T1")))).contains("이미 사용 중인 사번");
		assertThat(errorMsg(save(admin, newUser("A0009", "권한", "77", "T1")))).contains("권한 을(를) 선택");

		Map<String, Object> del = updRow("R0001");
		del.put("_ROWTYPE", "D");
		assertThat(errorMsg(save(admin, del))).contains("삭제할 수 없습니다");
	}

	@Test
	@DisplayName("낙관적 락: 다른 관리자가 먼저 바꾼 행을 옛 버전으로 저장하면 거절")
	void optimisticLock() throws Exception {
		MockHttpSession admin = login("Z0001");
		Map<String, Object> stale = updRow("R0001");

		Map<String, Object> first = updRow("R0001");
		first.put("USER_NM", "먼저바꿈");
		assertThat(errorCode(save(admin, first))).isEqualTo(NxErrorCode.OK);

		stale.put("USER_NM", "나중바꿈");
		assertThat(errorMsg(save(admin, stale))).contains("다른 사용자가 먼저 변경했습니다");
		assertThat(jdbc.queryForObject("SELECT USER_NM FROM CM_USER_M WHERE USER_NO = 'R0001'", String.class)).isEqualTo("먼저바꿈");
	}

	@Test
	@DisplayName("여러 행 중 하나라도 실패하면 전체 롤백 (등록도 남지 않음)")
	void rollbackAll() throws Exception {
		Map<String, Object> ok = newUser("R0009", "정상", "01", "");
		Map<String, Object> bad = newUser("A0009", "팀없음", "02", "");

		NxPlatformData pd = call("/cm01_001_t/saveMain.do", nxDataset("dsMain", List.of(ok, bad), "PGM_ID", "cm01_001_t"), login("Z0001"));

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.BIZ_ERROR);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CM_USER_M WHERE USER_NO = 'R0009'", Integer.class)).isZero();
	}
}
