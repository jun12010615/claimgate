package cg.ins.ss.ss01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.ins.cmmn.ai.FakeAiClient;
import cg.test.NxTestSupport;

/**
 * AI 항목 평가(도움됨/틀림) + AI 품질 현황 (가짜 AI)
 *
 * 사정사 건: SG2026120400004 (심사중 30, 담당 A0001)
 * 결재 건  : SG2026120500005 (결재요청 40, 심사자 A0002 T1 → 팀장 M0001)
 * 가짜 AI 항목: 1 확인 필요(인용 있음) / 2 확인 필요(인용 없음) / 3·4 추가 서류 / 5 질문
 */
class AiPyeonggaFlowTest extends NxTestSupport {

	private static final String REQUEST   = "/ss01_001_t/requestAi.do";
	private static final String SELECT    = "/ss01_001_t/selectAi.do";
	private static final String SAVE_S    = "/ss01_001_t/saveAiPyeongga.do";
	private static final String SELECT_G  = "/ss01_002_t/selectAi.do";
	private static final String SAVE_G    = "/ss01_002_t/saveAiPyeongga.do";
	private static final String Q_MAIN    = "/ss01_003_t/selectMain.do";
	private static final String Q_LIST    = "/ss01_003_t/selectPyeongga.do";

	private static final String SAGO_S = "SG2026120400004";
	private static final String SAGO_G = "SG2026120500005";

	private static final String NAEYONG = "12월 2일 밤 11시경 차카타 씨가 아파트 계단에서 미끄러져 손목을 다쳤다. "
			+ "연락처 010-7777-8888. 다음 날 오전 정형외과에서 골절 진단을 받았다.";

	private static final String TODAY = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);

	@Autowired
	private FakeAiClient fake;

	@BeforeEach
	void setUp() {
		fake.reset();
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = ? WHERE SAGO_NO IN (?, ?)", NAEYONG, SAGO_S, SAGO_G);
	}

	/* ------------------------------------------------------------------ 도우미 */

	private static void assertOk(NxPlatformData pd) {
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
	}

	/** 사정사 검토 → 검토번호 */
	private Object reviewS() throws Exception {
		NxPlatformData pd = call(REQUEST, nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SAGO_S), login("A0001"));
		assertOk(pd);
		return rows(pd, "dsAiM").get(0).get("GEOMTO_NO");
	}

	/** A0002가 심사중일 때 검토 → 결재요청(40)으로 → 검토번호 */
	private Object reviewG() throws Exception {
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '30' WHERE SAGO_NO = ?", SAGO_G);
		NxPlatformData pd = call(REQUEST, nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SAGO_G), login("A0002"));
		assertOk(pd);
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", SAGO_G);
		return rows(pd, "dsAiM").get(0).get("GEOMTO_NO");
	}

	private static String pv(String pgm, String sagoNo, Object geomtoNo, int seq, String cd) {
		return nxParams("PGM_ID", pgm, "SAGO_NO", sagoNo, "GEOMTO_NO", String.valueOf(geomtoNo),
				"ITEM_SEQ", String.valueOf(seq), "PYEONGGA_CD", cd);
	}

	private static Object my(NxPlatformData pd, int seq) {
		return rows(pd, "dsAiD").stream().filter(r -> String.valueOf(seq).equals(String.valueOf(r.get("ITEM_SEQ"))))
				.findFirst().orElseThrow().get("MY_PYEONGGA_CD");
	}

	private String dbCd(Object geomtoNo, int seq, String userNo) {
		List<String> l = jdbc.queryForList("SELECT PYEONGGA_CD FROM SS_AI_PYEONGGA_M WHERE GEOMTO_NO = ? AND ITEM_SEQ = ? AND USER_NO = ?",
				String.class, geomtoNo, seq, userNo);
		return l.isEmpty() ? null : l.get(0);
	}

	private static BigDecimal num(Object o) {
		return o == null ? null : new BigDecimal(o.toString());
	}

	private static String period() {
		return nxParams("PGM_ID", "ss01_003_t", "FROM_DT", TODAY, "TO_DT", TODAY);
	}

	/* ------------------------------------------------------------------ 사정사 평가 */

	@Test
	@DisplayName("사정사: 도움됨 → 틀림으로 바꾸면 덮어쓰고(1행), 빈 값이면 취소. 조회하면 내 평가가 함께 온다")
	void sajeongsaSaveChangeCancel() throws Exception {
		Object g = reviewS();
		MockHttpSession a = login("A0001");

		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 1, "01"), a));
		assertThat(my(call(SELECT, nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SAGO_S), a), 1)).isEqualTo("01");

		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 1, "02"), a));
		assertThat(dbCd(g, 1, "A0001")).isEqualTo("02");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SS_AI_PYEONGGA_M", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT PGM_ID FROM SS_AI_PYEONGGA_M", String.class)).isEqualTo("ss01_001_t");

		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 1, ""), a));
		assertThat(dbCd(g, 1, "A0001")).isNull();
		assertThat(my(call(SELECT, nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SAGO_S), a), 1)).isNull();
	}

	@Test
	@DisplayName("평가는 AI 결과·사고 상태·버전을 바꾸지 않는다")
	void pyeonggaChangesNothingElse() throws Exception {
		Object g = reviewS();
		Map<String, Object> before = jdbc.queryForMap("SELECT SANGTAE_CD, VERSION_NO FROM SG_SAGO_M WHERE SAGO_NO = ?", SAGO_S);

		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 2, "02"), login("A0001")));

		assertThat(jdbc.queryForMap("SELECT SANGTAE_CD, VERSION_NO FROM SG_SAGO_M WHERE SAGO_NO = ?", SAGO_S)).isEqualTo(before);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SS_AI_GEOMTO_D WHERE GEOMTO_NO = ?", Integer.class, g)).isEqualTo(5);
		assertThat(fake.callCount).isEqualTo(1);
	}

	@Test
	@DisplayName("권한·검증: 다른 사정사·관리자 불가, 다른 사고의 검토 항목 불가, 없는 항목·잘못된 값 불가")
	void sajeongsaGuards() throws Exception {
		Object g = reviewS();

		assertThat(errorMsg(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 1, "01"), login("A0002")))).contains("대상이 없거나 권한이 없습니다");
		assertThat(errorMsg(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 1, "01"), login("Z0001")))).contains("권한이 없습니다");

		// A0001이 담당인 다른 사고 번호를 대고 이 검토 항목을 평가하려 함
		jdbc.update("UPDATE SG_SAGO_M SET DAMDANG_NO = 'A0001' WHERE SAGO_NO = ?", SAGO_G);
		MockHttpSession a = login("A0001");
		assertThat(errorMsg(call(SAVE_S, pv("ss01_001_t", SAGO_G, g, 1, "01"), a))).contains("평가할 AI 검토 항목이 없습니다");
		assertThat(errorMsg(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 99, "01"), a))).contains("평가할 AI 검토 항목이 없습니다");
		assertThat(errorMsg(call(SAVE_S, pv("ss01_001_t", SAGO_S, g, 1, "03"), a))).contains("평가 값이 올바르지 않습니다");
		assertThat(errorMsg(call(SAVE_S, pv("ss01_001_t", SAGO_S, "x1", 1, "01"), a))).contains("검토번호 형식");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SS_AI_PYEONGGA_M", Integer.class)).isZero();
	}

	/* ------------------------------------------------------------------ 결재자 평가 */

	@Test
	@DisplayName("팀장: 자기 팀 건을 평가, 사정사 평가와 따로 저장되고 각자 자기 평가만 보인다")
	void teamjangSaveSeparately() throws Exception {
		Object g = reviewG();
		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_G, g, 1, "01"), login("A0002")));

		MockHttpSession m = login("M0001");
		NxPlatformData before = call(SELECT_G, nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SAGO_G), m);
		assertThat(my(before, 1)).isNull();   // 사정사의 평가는 팀장 화면에 "내 평가"로 안 나옴

		assertOk(call(SAVE_G, pv("ss01_002_t", SAGO_G, g, 1, "02"), m));

		assertThat(dbCd(g, 1, "A0002")).isEqualTo("01");
		assertThat(dbCd(g, 1, "M0001")).isEqualTo("02");
		assertThat(jdbc.queryForObject("SELECT PGM_ID FROM SS_AI_PYEONGGA_M WHERE USER_NO = 'M0001'", String.class)).isEqualTo("ss01_002_t");
		assertThat(my(call(SELECT_G, nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SAGO_G), m), 1)).isEqualTo("02");
	}

	@Test
	@DisplayName("결재 화면 평가: 관리자는 조회만, 다른 팀 건은 불가")
	void teamjangGuards() throws Exception {
		Object g = reviewG();

		assertThat(errorMsg(call(SAVE_G, pv("ss01_002_t", SAGO_G, g, 1, "01"), login("Z0001")))).contains("담당 사정사와 결재 팀장만");
		jdbc.update("UPDATE CM_USER_M SET TEAM_CD = 'T2' WHERE USER_NO = 'A0002'");
		assertThat(errorMsg(call(SAVE_G, pv("ss01_002_t", SAGO_G, g, 1, "01"), login("M0001")))).contains("대상이 없거나 권한이 없습니다");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SS_AI_PYEONGGA_M", Integer.class)).isZero();
	}

	/* ------------------------------------------------------------------ 품질 현황 */

	@Test
	@DisplayName("품질 현황: 실패율·환각률·도움 비율을 프롬프트 버전 × 모델별로 계산")
	void qualityMetrics() throws Exception {
		Object gs = reviewS();                      // 성공, 항목 5 (인용 1개, 원문 확인 Y)
		fake.fabricateQuote = true;
		Object gg = reviewG();                      // 성공, 항목 5 (인용 1개, 원문에 없음 N)
		fake.fabricateQuote = false;
		fake.forceRsltCd = "02";
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = SAGO_NAEYONG || ' 추가.' WHERE SAGO_NO = ?", SAGO_S);
		call(REQUEST, nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SAGO_S), login("A0001"));   // 실패 1

		MockHttpSession a = login("A0001");
		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_S, gs, 1, "01"), a));
		assertOk(call(SAVE_S, pv("ss01_001_t", SAGO_S, gs, 2, "02"), a));
		assertOk(call(SAVE_G, pv("ss01_002_t", SAGO_G, gg, 1, "02"), login("M0001")));

		NxPlatformData pd = call(Q_MAIN, period(), login("Z0001"));

		assertOk(pd);
		List<Map<String, Object>> r = rows(pd, "dsResult");
		assertThat(r).hasSize(1);
		Map<String, Object> v = r.get(0);
		assertThat(v.get("MODEL_ID")).isEqualTo(FakeAiClient.MODEL);
		assertThat(num(v.get("GEOMTO_CNT"))).isEqualByComparingTo("3");
		assertThat(num(v.get("OK_CNT"))).isEqualByComparingTo("2");
		assertThat(num(v.get("FAIL_CNT"))).isEqualByComparingTo("1");
		assertThat(num(v.get("FAIL_RATE"))).isEqualByComparingTo("33.3");
		assertThat(num(v.get("ITEM_CNT"))).isEqualByComparingTo("10");
		assertThat(num(v.get("INYONG_CNT"))).isEqualByComparingTo("2");
		assertThat(num(v.get("INYONG_N_CNT"))).isEqualByComparingTo("1");
		assertThat(num(v.get("HWANGAK_RATE"))).isEqualByComparingTo("50");
		assertThat(num(v.get("PYEONGGA_ITEM_CNT"))).isEqualByComparingTo("3");
		assertThat(num(v.get("DOUM_CNT"))).isEqualByComparingTo("1");
		assertThat(num(v.get("TEULLIM_CNT"))).isEqualByComparingTo("2");
		assertThat(num(v.get("DOUM_RATE"))).isEqualByComparingTo("33.3");

		// 틀림 목록 (기본) / 도움됨 목록
		List<Map<String, Object>> t = rows(call(Q_LIST, period(), login("Z0001")), "dsResult");
		assertThat(t).hasSize(2).allSatisfy(x -> assertThat(x.get("PYEONGGA_CD")).isEqualTo("02"));
		assertThat(t).extracting(x -> x.get("USER_NM")).contains("정팀장");
		String doum = nxParams("PGM_ID", "ss01_003_t", "FROM_DT", TODAY, "TO_DT", TODAY, "PYEONGGA_CD", "01");
		assertThat(rows(call(Q_LIST, doum, login("Z0001")), "dsResult")).hasSize(1);
	}

	@Test
	@DisplayName("품질 현황: 관리자만, 기간 필수·최대 366일, 데이터 없으면 0행")
	void qualityGuards() throws Exception {
		assertThat(errorCode(call(Q_MAIN, period(), login("M0001")))).isNotEqualTo(NxErrorCode.OK);
		MockHttpSession z = login("Z0001");
		assertThat(errorMsg(call(Q_MAIN, nxParams("PGM_ID", "ss01_003_t", "FROM_DT", "", "TO_DT", TODAY), z))).contains("조회기간은 필수");
		assertThat(errorMsg(call(Q_MAIN, nxParams("PGM_ID", "ss01_003_t", "FROM_DT", "20250101", "TO_DT", "20261212"), z))).contains("최대 366일");
		assertThat(errorMsg(call(Q_LIST, nxParams("PGM_ID", "ss01_003_t", "FROM_DT", TODAY, "TO_DT", TODAY, "PYEONGGA_CD", "09"), z))).contains("평가 구분");

		NxPlatformData pd = call(Q_MAIN, period(), z);
		assertOk(pd);
		assertThat(rows(pd, "dsResult")).isEmpty();
	}
}
