package cg.cmmn.home;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

/**
 * 홈 "내 할 일" (/home/selectMyTask.do)
 * 시드: 접수(10) 2건(그중 H 1건) / 배정(20) A0001 / 심사중(30) A0001 / 결재요청(40) A0002(T1)
 */
class HomeTaskFlowTest extends NxTestSupport {

	private static final String URL   = "/home/selectMyTask.do";
	private static final String TODAY = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);

	private List<Map<String, Object>> tasks(MockHttpSession s) throws Exception {
		NxPlatformData pd = call(URL, nxParams(), s);
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		return rows(pd, "dsResult");
	}

	private static Map<String, Map<String, Object>> byCd(List<Map<String, Object>> list) {
		return list.stream().collect(Collectors.toMap(r -> (String) r.get("TASK_CD"), r -> r));
	}

	private static int cnt(Map<String, Object> task) {
		return Integer.parseInt(String.valueOf(task.get("CNT")));
	}

	@Test
	@DisplayName("세션이 없으면 -9009 (로그인 전 홈은 호출 불가)")
	void requiresSession() throws Exception {
		assertThat(errorCode(call(URL, nxParams(), new MockHttpSession()))).isEqualTo(NxErrorCode.SESSION_EXPIRED);
	}

	@Test
	@DisplayName("접수담당: 배정 전 접수 건(고위험 표시) + 오늘 접수한 건, 사고 접수 화면으로 이동")
	void jeopsu() throws Exception {
		Map<String, Map<String, Object>> t = byCd(tasks(login("R0001")));
		assertThat(t.keySet()).containsExactlyInAnyOrder("JEOPSU", "JEOPSU_TODAY");

		assertThat(cnt(t.get("JEOPSU"))).isEqualTo(2);
		assertThat(t.get("JEOPSU")).containsEntry("WARN_YN", "Y").containsEntry("PGM_ID", "sg01_001_t");
		assertThat((String) t.get("JEOPSU").get("SUB_TEXT")).contains("고위험 1건");
		assertThat((String) t.get("JEOPSU").get("SCH_PARAM")).startsWith("SANGTAE_CD=10&JEOPSU_DT_FROM=");

		jdbc.update("UPDATE SG_SAGO_M SET JEOPSU_DT = ? WHERE SAGO_NO = 'SG2026120100001'", TODAY);
		assertThat(cnt(byCd(tasks(login("R0001"))).get("JEOPSU_TODAY"))).isEqualTo(1);
	}

	@Test
	@DisplayName("손해사정사: 자기 담당 건만 상태별로 센다 (다른 사정사 건은 0)")
	void sajeongsa() throws Exception {
		Map<String, Map<String, Object>> a1 = byCd(tasks(login("A0001")));
		assertThat(cnt(a1.get("SIMSA_START"))).isEqualTo(1);
		assertThat(cnt(a1.get("SIMSA_ING"))).isEqualTo(1);
		assertThat(cnt(a1.get("SIMSA_REQ"))).isZero();
		assertThat(a1.get("SIMSA_ING")).containsEntry("WARN_YN", "N").containsEntry("SCH_PARAM", "SANGTAE_CD=30");

		Map<String, Map<String, Object>> a3 = byCd(tasks(login("A0003")));
		assertThat(a3.values()).allMatch(r -> cnt(r) == 0);
		assertThat(a3.get("SIMSA_START")).containsEntry("SUB_TEXT", "처리할 건이 없습니다");
	}

	@Test
	@DisplayName("팀장 반려 → 사정사 홈에 '반려되어 돌아온 건'으로 경고 표시")
	void banryeoShowsWarning() throws Exception {
		NxPlatformData pd = call("/ss01_002_t/saveReject.do", nxParams(
				"PGM_ID", "ss01_002_t", "SAGO_NO", "SG2026120500005", "VERSION_NO", "0", "SAYU", "check"), login("M0001"));
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);

		Map<String, Object> ing = byCd(tasks(login("A0002"))).get("SIMSA_ING");
		assertThat(cnt(ing)).isEqualTo(1);
		assertThat(ing).containsEntry("WARN_YN", "Y");
		assertThat((String) ing.get("SUB_TEXT")).contains("반려되어 돌아온 건 1건");
	}

	@Test
	@DisplayName("팀장: 배정 대기는 미배정 접수 건, 결재 대기는 자기 팀 건만")
	void teamjang() throws Exception {
		Map<String, Map<String, Object>> m1 = byCd(tasks(login("M0001")));
		assertThat(cnt(m1.get("BAEJEONG"))).isEqualTo(2);
		assertThat((String) m1.get("BAEJEONG").get("SCH_PARAM")).contains("MI_BAEJEONG_YN=Y");
		assertThat(cnt(m1.get("GYEOLJAE"))).isEqualTo(1);
		assertThat(m1.get("GYEOLJAE")).containsEntry("PGM_ID", "ss01_002_t");

		// 다른 팀(T2) 팀장에게는 T1 결재 건이 안 보인다
		jdbc.update("UPDATE CM_USER_M SET TEAM_CD = 'T2' WHERE USER_NO = 'M0002'");
		assertThat(cnt(byCd(tasks(login("M0002"))).get("GYEOLJAE"))).isZero();

		// 고위험 결재 건은 경고
		jdbc.update("UPDATE SG_SAGO_M SET UISIM_DEUNGGEUP_CD = 'H' WHERE SAGO_NO = 'SG2026120500005'");
		Map<String, Object> g = byCd(tasks(login("M0001"))).get("GYEOLJAE");
		assertThat(g).containsEntry("WARN_YN", "Y");
		assertThat((String) g.get("SUB_TEXT")).contains("고위험 1건");
	}

	@Test
	@DisplayName("관리자: 승인 → 전송 대기 1 → 전송 → 대사 대기 1 → 모의 은행·대사 → 0, 최근 대사 모두 일치")
	void admin() throws Exception {
		MockHttpSession z = login("Z0001");
		Map<String, Map<String, Object>> t = byCd(tasks(z));
		assertThat(cnt(t.get("SEND"))).isZero();
		assertThat(t.get("DAESA_ICHANG")).containsEntry("SUB_TEXT", "아직 대사를 실행한 기록이 없습니다").containsEntry("SCH_PARAM", "");

		NxPlatformData ap = call("/ss01_002_t/saveApprove.do", nxParams(
				"PGM_ID", "ss01_002_t", "SAGO_NO", "SG2026120500005", "VERSION_NO", "0", "IDEM_KEY", "KEY-HOME-0001",
				"EUNHAENG_CD", "088", "GYEJWA_NO", "110-123-456789", "YEGEUMJU_NM", "파하가"), login("M0001"));
		assertThat(errorCode(ap)).as(errorMsg(ap)).isEqualTo(NxErrorCode.OK);
		assertThat(cnt(byCd(tasks(z)).get("SEND"))).isEqualTo(1);

		assertThat(errorCode(call("/jg01_001_t/saveSend.do", nxParams("PGM_ID", "jg01_001_t"), z))).isEqualTo(NxErrorCode.OK);
		t = byCd(tasks(z));
		assertThat(cnt(t.get("SEND"))).isZero();
		assertThat(cnt(t.get("DAESA_WAIT"))).isEqualTo(1);
		assertThat(t.get("DAESA_WAIT")).containsEntry("SCH_PARAM", "JIGEUP_SANGTAE_CD=02&DAESA_DT=" + TODAY);   // 전송일 = 대사 기준일

		assertThat(errorCode(call("/jg01_001_t/saveMockBank.do", nxParams("PGM_ID", "jg01_001_t"), z))).isEqualTo(NxErrorCode.OK);
		assertThat(errorCode(call("/jg01_001_t/saveDaesa.do", nxParams("PGM_ID", "jg01_001_t", "DAESA_DT", TODAY), z))).isEqualTo(NxErrorCode.OK);
		t = byCd(tasks(z));
		assertThat(cnt(t.get("DAESA_WAIT"))).isZero();
		assertThat(cnt(t.get("DAESA_ICHANG"))).isZero();
		assertThat((String) t.get("DAESA_ICHANG").get("SUB_TEXT")).contains("모두 일치");
		assertThat(t.get("DAESA_ICHANG")).containsEntry("SCH_PARAM", "JIGEUP_SANGTAE_CD=&DAESA_DT=" + TODAY);
	}

	@Test
	@DisplayName("홈 조회는 개인정보 접속기록에 남지 않는다 (건수만 다룸)")
	void notAccessLogged() throws Exception {
		MockHttpSession s = login("M0001");
		int before = jdbc.queryForObject("SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H", Integer.class);
		tasks(s);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM CM_JEOPSOK_LOG_H", Integer.class)).isEqualTo(before);
	}
}
