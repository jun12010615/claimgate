package cg.cmmn.log;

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
 * 로그인 이력(CM_LOGIN_H) + 개인정보 접속기록(CM_JEOPSOK_LOG_H) + 접속기록 조회(cm01_002_t)
 */
class AccessLogFlowTest extends NxTestSupport {

	private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
	private static final String TODAY = LocalDate.now().format(YMD);

	private NxResult loginWith(String userNo, String pw) throws Exception {
		return exchange("/login/login.do", nxParams("USER_NO", userNo, "PASSWORD", pw), new MockHttpSession());
	}

	private List<Map<String, Object>> loginHist(String userNo) {
		return jdbc.queryForList("SELECT RSLT_CD, CLIENT_IP FROM CM_LOGIN_H WHERE USER_NO = ? ORDER BY LOGIN_SEQ", userNo);
	}

	private Map<String, Object> lastLog() {
		return jdbc.queryForMap("SELECT * FROM CM_JEOPSOK_LOG_H WHERE LOG_SEQ = (SELECT MAX(LOG_SEQ) FROM CM_JEOPSOK_LOG_H)");
	}

	private NxPlatformData sagoList(MockHttpSession s, String... extra) throws Exception {
		String[] kv = new String[4 + extra.length];
		kv[0] = "JEOPSU_DT_FROM";
		kv[1] = LocalDate.now().minusDays(360).format(YMD);
		kv[2] = "JEOPSU_DT_TO";
		kv[3] = TODAY;
		System.arraycopy(extra, 0, kv, 4, extra.length);
		return call("/sg01_001_t/selectMain.do", nxParams(kv), s);
	}

	/* ------------------------------------------------------------------ 로그인 이력 */

	@Test
	@DisplayName("로그인 성공·실패·없는 사번·잠김·로그아웃이 모두 IP와 함께 남는다")
	void loginHistory() throws Exception {
		MockHttpSession s = loginWith("A0001", "1234").session();
		loginWith("A0001", "wrong");
		call("/login/logout.do", nxParams(), s);
		loginWith("NOBODY", "1234");
		for (int i = 0; i < 6; i++) {
			loginWith("A0002", "wrong");
		}

		assertThat(loginHist("A0001")).extracting(m -> m.get("RSLT_CD")).containsExactly("S", "F", "O");
		assertThat(loginHist("A0001").get(0)).containsEntry("CLIENT_IP", "127.0.0.1");
		assertThat(loginHist("NOBODY")).extracting(m -> m.get("RSLT_CD")).containsExactly("F");
		assertThat(loginHist("A0002")).extracting(m -> m.get("RSLT_CD")).containsExactly("F", "F", "F", "F", "F", "L");
	}

	@Test
	@DisplayName("로그인하면 직전 로그인 일시·IP와 그 뒤 실패 횟수를 돌려준다 (처음이면 없음)")
	void previousLoginInfo() throws Exception {
		Map<String, Object> first = rows(loginWith("A0001", "1234").data(), "dsUserInfo").get(0);
		assertThat(first.get("PREV_LOGIN_DT")).isNull();
		assertThat(String.valueOf(first.get("FAIL_SINCE_CNT"))).isEqualTo("0");

		loginWith("A0001", "wrong");
		loginWith("A0001", "wrong");

		Map<String, Object> second = rows(loginWith("A0001", "1234").data(), "dsUserInfo").get(0);
		assertThat((String) second.get("PREV_LOGIN_DT")).startsWith(TODAY);
		assertThat(second).containsEntry("PREV_LOGIN_IP", "127.0.0.1");
		assertThat(String.valueOf(second.get("FAIL_SINCE_CNT"))).isEqualTo("2");
	}

	/* ------------------------------------------------------------------ 개인정보 접속기록 */

	@Test
	@DisplayName("조회: 누가·화면·조회구분·조건(이름 마스킹)·정보주체(사고번호)·건수·결과·IP가 남는다")
	void selectIsLogged() throws Exception {
		NxPlatformData pd = sagoList(login("R0001"), "PIBOHEOMJA_NM", "홍길동");
		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.OK);
		NxPlatformData all = sagoList(login("R0001"));
		int cnt = rows(all, "dsResult").size();

		Map<String, Object> log = lastLog();
		assertThat(log).containsEntry("USER_NO", "R0001").containsEntry("PGM_ID", "sg01_001_t")
				.containsEntry("REQ_URL", "/sg01_001_t/selectMain.do").containsEntry("SUHAENG_GB", "R")
				.containsEntry("CLIENT_IP", "127.0.0.1");
		assertThat(((Number) log.get("RSLT_CNT")).intValue()).isEqualTo(cnt).isPositive();
		assertThat(((Number) log.get("RSLT_CD")).intValue()).isZero();
		assertThat((String) log.get("DAESANG_INFO")).contains((String) rows(all, "dsResult").get(0).get("SAGO_NO"));

		String jogeon = jdbc.queryForObject(
				"SELECT JOHOE_JOGEON FROM CM_JEOPSOK_LOG_H WHERE JOHOE_JOGEON LIKE '%PIBOHEOMJA_NM%'", String.class);
		assertThat(jogeon).contains("PIBOHEOMJA_NM=홍**").doesNotContain("홍길동");
	}

	@Test
	@DisplayName("변경: 수행구분 W, 요청 Dataset 요약, 대상 사번이 남는다")
	void saveIsLogged() throws Exception {
		Map<String, Object> cur = jdbc.queryForMap("SELECT USER_NO, USER_NM, GWONHAN_CD, SAYONG_YN, VERSION_NO FROM CM_USER_M WHERE USER_NO = 'R0001'");
		Map<String, Object> r = row("_ROWTYPE", "U");
		cur.forEach((k, v) -> r.put(k, v.toString()));
		r.put("USER_NM", "김접수2");
		call("/cm01_001_t/saveMain.do", nxDataset("dsMain", List.of(r)), login("Z0001"));

		Map<String, Object> log = lastLog();
		assertThat(log).containsEntry("PGM_ID", "cm01_001_t").containsEntry("SUHAENG_GB", "W");
		assertThat((String) log.get("JOHOE_JOGEON")).contains("dsMain 1행{U=1}");
		assertThat((String) log.get("DAESANG_INFO")).contains("R0001").doesNotContain("Z0001");
	}

	@Test
	@DisplayName("권한 없는 화면 URL을 직접 호출하면 차단되고, 그 시도가 -403으로 남는다")
	void blockedAttemptIsLogged() throws Exception {
		NxPlatformData pd = sagoList(login("A0001"));
		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.BIZ_ERROR);

		Map<String, Object> log = lastLog();
		assertThat(log).containsEntry("USER_NO", "A0001").containsEntry("PGM_ID", "sg01_001_t");
		assertThat(((Number) log.get("RSLT_CD")).intValue()).isEqualTo(AccessLogContext.RSLT_BLOCKED);
	}

	@Test
	@DisplayName("비밀번호·임시 비밀번호는 어떤 기록에도 남지 않는다")
	void noSecretsInLog() throws Exception {
		MockHttpSession admin = login("Z0001");
		String ver = jdbc.queryForObject("SELECT VERSION_NO FROM CM_USER_M WHERE USER_NO = 'A0003'", String.class);
		String temp = call("/cm01_001_t/saveResetPassword.do", nxParams("USER_NO", "A0003", "VERSION_NO", ver), admin).getVariable("TEMP_PASSWORD");
		call("/login/changePassword.do", nxParams("CUR_PASSWORD", "1234", "NEW_PASSWORD", "Claim#2026"), admin);

		Integer leaked = jdbc.queryForObject(
				"SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H WHERE JOHOE_JOGEON LIKE ? OR DAESANG_INFO LIKE ? OR JOHOE_JOGEON LIKE '%PASSWORD%'",
				Integer.class, "%" + temp + "%", "%" + temp + "%");
		assertThat(leaked).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H WHERE REQ_URL LIKE '/login/%'", Integer.class)).isZero();
	}

	@Test
	@DisplayName("접속기록 저장이 실패해도 업무 응답은 정상 (기록은 업무 뒤, 별도 트랜잭션)")
	void logFailureDoesNotBreakBusiness() throws Exception {
		MockHttpSession s = login("R0001");
		jdbc.execute("DROP TABLE CM_JEOPSOK_LOG_H");

		assertThat(errorCode(sagoList(s))).isEqualTo(NxErrorCode.OK);
	}

	@Test
	@DisplayName("기록 대상 좁히기: 콤보·정보주체 없는 정상 조회는 기록 안 함, 개인정보로 검색했으면 0건이어도 기록")
	void onlyPersonalInfoRequestsAreLogged() throws Exception {
		MockHttpSession admin = login("Z0001");
		call("/cm01_002_t/selectPgmCbo.do", nxParams(), admin);
		call("/sg01_001_t/selectMain.do", nxParams("JEOPSU_DT_FROM", "20200101", "JEOPSU_DT_TO", "20200131"), admin);   // 0건, 개인정보 조건 없음
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H", Integer.class)).isZero();

		call("/sg01_001_t/selectMain.do", nxParams("JEOPSU_DT_FROM", "20200101", "JEOPSU_DT_TO", "20200131", "PIBOHEOMJA_NM", "홍길동"), admin);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H", Integer.class)).isEqualTo(1);
		assertThat(lastLog()).containsEntry("RSLT_CNT", java.math.BigDecimal.ZERO);
	}

	@Test
	@DisplayName("'이 화면 기록 제외'면 접속기록 조회를 몇 번 해도 목록이 늘지 않는다 (기록 자체는 남음)")
	void viewerExcludesItself() throws Exception {
		sagoList(login("R0001"));
		MockHttpSession admin = login("Z0001");

		int[] sizes = new int[3];
		for (int i = 0; i < 3; i++) {
			sizes[i] = rows(call("/cm01_002_t/selectJeopsok.do",
					nxParams("FROM_DT", TODAY, "TO_DT", TODAY, "EXCL_SELF_YN", "Y"), admin), "dsResult").size();
		}
		assertThat(sizes).containsOnly(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H WHERE PGM_ID = 'cm01_002_t'", Integer.class)).isEqualTo(3);
	}

	/* ------------------------------------------------------------------ 접속기록 조회 화면 */

	@Test
	@DisplayName("접속기록 조회는 관리자만 (다른 역할은 URL 직접 호출도 차단)")
	void viewerAdminOnly() throws Exception {
		NxPlatformData pd = call("/cm01_002_t/selectJeopsok.do", nxParams("FROM_DT", TODAY, "TO_DT", TODAY), login("M0001"));
		assertThat(errorMsg(pd)).isEqualTo("해당 화면을 사용할 권한이 없습니다.");
	}

	@Test
	@DisplayName("점검 대상만: 대량 조회·업무시간 외·권한 없는 접근만 사유와 함께 나온다")
	void inspectionFilter() throws Exception {
		sagoList(login("R0001"));       // 일반 조회 (점검 대상 아님, 단 테스트 실행 시각이 야간이면 업무시간 외가 붙음)
		sagoList(login("A0001"));       // 권한 없는 접근
		jdbc.update("INSERT INTO CM_JEOPSOK_LOG_H (LOG_SEQ, USER_NO, PGM_ID, REQ_URL, SUHAENG_GB, RSLT_CNT, RSLT_CD, JEOPSOK_DT) "
				+ "VALUES (SQ_CM_JEOPSOK_LOG.NEXTVAL, 'M0001', 'sg01_001_t', '/sg01_001_t/selectMain.do', 'R', 350, 0, TO_DATE(? || '233000', 'YYYYMMDDHH24MISS'))", TODAY);

		MockHttpSession admin = login("Z0001");
		List<Map<String, Object>> list = rows(call("/cm01_002_t/selectJeopsok.do",
				nxParams("FROM_DT", TODAY, "TO_DT", TODAY, "JEOMGEOM_YN", "Y"), admin), "dsResult");

		assertThat(list).anySatisfy(m -> assertThat((String) m.get("JEOMGEOM_SAYU")).isEqualTo("대량 조회 · 업무시간 외"));
		assertThat(list).anySatisfy(m -> assertThat((String) m.get("JEOMGEOM_SAYU")).startsWith("권한 없는 화면 접근"));
		assertThat(list).allSatisfy(m -> assertThat((String) m.get("JEOMGEOM_SAYU")).isNotBlank());

		List<Map<String, Object>> byDaesang = rows(call("/cm01_002_t/selectJeopsok.do",
				nxParams("FROM_DT", TODAY, "TO_DT", TODAY, "USER_NO", "r0001"), admin), "dsResult");
		assertThat(byDaesang).isNotEmpty().allSatisfy(m -> assertThat(m).containsEntry("USER_NO", "R0001").containsEntry("PGM_NM", "사고 접수·배정"));
	}

	@Test
	@DisplayName("관리자가 접속기록을 본 것도 접속기록에 남는다")
	void viewingLogIsLogged() throws Exception {
		call("/cm01_002_t/selectJeopsok.do", nxParams("FROM_DT", TODAY, "TO_DT", TODAY), login("Z0001"));

		assertThat(lastLog()).containsEntry("USER_NO", "Z0001").containsEntry("PGM_ID", "cm01_002_t").containsEntry("SUHAENG_GB", "R");
	}

	@Test
	@DisplayName("로그인 이력 점검: 없는 사번 시도·잠김 표시, 기간 필수·최대 92일")
	void loginInspectionAndPeriod() throws Exception {
		loginWith("NOBODY", "1234");
		for (int i = 0; i < 5; i++) {
			loginWith("A0002", "wrong");
		}
		loginWith("A0002", "1234");
		MockHttpSession admin = login("Z0001");

		List<Map<String, Object>> list = rows(call("/cm01_002_t/selectLogin.do",
				nxParams("FROM_DT", TODAY, "TO_DT", TODAY, "JEOMGEOM_YN", "Y"), admin), "dsResult");
		assertThat(list).anySatisfy(m -> assertThat(m).containsEntry("USER_NO", "NOBODY").containsEntry("JEOMGEOM_SAYU", "없는 사번으로 시도"));
		assertThat(list).anySatisfy(m -> assertThat(m).containsEntry("USER_NO", "A0002").containsEntry("JEOMGEOM_SAYU", "계정 잠김"));

		String from = LocalDate.now().minusDays(100).format(YMD);
		assertThat(errorMsg(call("/cm01_002_t/selectLogin.do", nxParams("FROM_DT", from, "TO_DT", TODAY), admin))).contains("최대 92일");
		assertThat(errorMsg(call("/cm01_002_t/selectLogin.do", nxParams("TO_DT", TODAY), admin))).contains("필수");
	}
}
