package cg.ins.ss.ss01;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.ins.cmmn.ai.AiPrompt;
import cg.ins.cmmn.ai.FakeAiClient;
import cg.test.NxTestSupport;

/**
 * AI 유사 사고 비교 (같은 증권의 과거 사고, 가짜 AI)
 *
 * 대상: seed SG2026120400004 (증권 P-IN-2026-000422, 심사중 30, 담당 A0001, 피보험자 차카타, 접수 2026-12-04)
 * 테스트마다 같은 증권의 과거 사고를 넣는다
 */
class AiBigyoFlowTest extends NxTestSupport {

	private static final String REQUEST = "/ss01_001_t/requestAi.do";
	private static final String SAGO    = "SG2026120400004";
	private static final String POLICY  = "P-IN-2026-000422";

	private static final String NAEYONG = "12월 2일 밤 아파트 계단에서 미끄러져 오른쪽 손목을 다쳤다. 손목을 다친 적은 이번이 처음이다.";
	private static final String PAST1   = "2026년 6월 3일 아파트 계단에서 빗물에 미끄러져 오른쪽 손목이 골절됐다. 차카타 본인이 연락처 010-1212-3434로 접수.";
	private static final String PAST2   = "2025년 11월 화장실에서 넘어져 발목을 삐었다.";

	@Autowired
	private FakeAiClient fake;

	@BeforeEach
	void setUp() {
		fake.reset();
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = ? WHERE SAGO_NO = ?", NAEYONG, SAGO);
	}

	private void past(String sagoNo, String sagoDt, String jeopsuDt, String naeyong, String sangtae, String name) {
		jdbc.update("INSERT INTO SG_SAGO_M (SAGO_NO, JEUNGGWON_NO, PIBOHEOMJA_NM, SAGO_DT, JEOPSU_DT, SAGO_YUHYEONG_CD, "
				+ "SAGO_NAEYONG, CHEONGGU_AMT, SANGTAE_CD, INS_ID, INS_PGM) VALUES (?, ?, ?, ?, ?, '03', ?, 1500000, ?, 'R0001', 'Ntest')",
				sagoNo, POLICY, name, sagoDt, jeopsuDt, naeyong, sangtae);
	}

	private static String p() {
		return nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", SAGO);
	}

	private static void assertOk(NxPlatformData pd) {
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
	}

	private static List<Map<String, Object>> bigyo(NxPlatformData pd) {
		return rows(pd, "dsAiD").stream().filter(r -> "04".equals(r.get("GUBUN_CD"))).toList();
	}

	@Test
	@DisplayName("같은 증권 과거 사고를 P1·P2로 보내고, 응답의 P1을 사고번호로 되돌려 저장 (두 인용 모두 원문 확인 Y)")
	void comparesWithPastClaims() throws Exception {
		past("SG2026060500041", "20260603", "20260605", PAST1, "60", "차카타");
		past("SG2025111800042", "20251115", "20251118", PAST2, "60", "차카타");

		NxPlatformData pd = call(REQUEST, p(), login("A0001"));

		assertOk(pd);
		// 프롬프트: 최근 순으로 P1·P2, 사고번호는 보내지 않음
		assertThat(fake.lastUserPrompt).contains("<past_claim id=\"P1\">", "<past_claim id=\"P2\">")
				.doesNotContain("SG2026060500041", "SG2025111800042");
		assertThat(fake.lastUserPrompt.indexOf("오른쪽 손목이 골절")).isLessThan(fake.lastUserPrompt.indexOf("발목을 삐었다"));

		// 화면 순서: 확인할 점 → 과거 사고 비교 → 추가 서류 → 질문
		assertThat(rows(pd, "dsAiD")).extracting(r -> r.get("GUBUN_CD")).containsExactly("01", "01", "04", "02", "02", "03");
		List<Map<String, Object>> b = bigyo(pd);
		assertThat(b).hasSize(1);
		assertThat(b.get(0)).containsEntry("BIGYO_SAGO_NO", "SG2026060500041")
				.containsEntry("INYONG_HWAGIN_YN", "Y").containsEntry("BIGYO_INYONG_HWAGIN_YN", "Y");

		// 화면용 과거 사고 목록: 사고 내용·이름은 내려주지 않음
		List<Map<String, Object>> list = rows(pd, "dsAiPast");
		assertThat(list).extracting(r -> r.get("SAGO_NO")).containsExactly("SG2026060500041", "SG2025111800042");
		assertThat(list.get(0)).doesNotContainKeys("SAGO_NAEYONG", "PIBOHEOMJA_NM").containsEntry("SANGTAE_NM", "지급완료");
		assertThat(jdbc.queryForObject("SELECT PROMPT_VER FROM SS_AI_GEOMTO_M", String.class)).isEqualTo(AiPrompt.VERSION);
	}

	@Test
	@DisplayName("과거 사고 내용도 마스킹: 그 사고의 이름·이번 사고의 이름·연락처를 가림")
	void pastTextMasked() throws Exception {
		past("SG2026060500041", "20260603", "20260605", PAST1 + " 대리인 홍길순 연락.", "60", "홍길순");

		call(REQUEST, p(), login("A0001"));

		assertThat(fake.lastUserPrompt).doesNotContain("차카타", "홍길순", "1212-3434");
	}

	@Test
	@DisplayName("대상 아님: 다른 증권·접수취소(99)·이번 사고보다 늦게 접수된 건은 보내지 않음, 없으면 '없음' 블록·비교 0건")
	void excludesOthers() throws Exception {
		past("SG2026060500041", "20260603", "20260605", PAST1, "99", "차카타");                // 접수취소
		past("SG2026121000043", "20261209", "20261210", "이번 접수 뒤의 사고", "10", "차카타"); // 늦게 접수
		jdbc.update("UPDATE SG_SAGO_M SET JEUNGGWON_NO = 'P-AU-2026-000318' WHERE SAGO_NO = 'SG2026121000043'");
		past("SG2025111800042", "20251115", "20251118", PAST2, "60", "차카타");
		jdbc.update("UPDATE SG_SAGO_M SET JEUNGGWON_NO = 'P-AU-2026-000318' WHERE SAGO_NO = 'SG2025111800042'"); // 다른 증권

		NxPlatformData pd = call(REQUEST, p(), login("A0001"));

		assertOk(pd);
		assertThat(fake.lastUserPrompt).contains("<past_claims>\n없음\n</past_claims>");
		assertThat(bigyo(pd)).isEmpty();
		assertThat(rows(pd, "dsAiPast")).isEmpty();
	}

	@Test
	@DisplayName("늦게 접수돼도 같은 날 이전 접수·심사 중인 과거 건은 포함 (접수일 기준 <=)")
	void sameDayIncluded() throws Exception {
		past("SG2026120400051", "20261201", "20261204", PAST2, "20", "차카타");

		NxPlatformData pd = call(REQUEST, p(), login("A0001"));

		assertThat(rows(pd, "dsAiPast")).extracting(r -> r.get("SAGO_NO")).containsExactly("SG2026120400051");
	}

	@Test
	@DisplayName("환각 대비: 모델이 보내지 않은 id(P9)·지어낸 과거 인용 → 사고번호 없이 저장, 과거 인용 N, 품질 지표 환각에 포함")
	void unknownIdAndFabricatedQuote() throws Exception {
		past("SG2026060500041", "20260603", "20260605", PAST1, "60", "차카타");
		fake.forcePastId = "P9";

		NxPlatformData pd = call(REQUEST, p(), login("A0001"));

		Map<String, Object> b = bigyo(pd).get(0);
		assertThat(b.get("BIGYO_SAGO_NO")).isNull();
		assertThat(b).containsEntry("BIGYO_INYONG_HWAGIN_YN", "N");

		// 지어낸 인용 (P1은 맞지만 과거 원문에 없는 문장) → 새 입력이어야 하므로 과거 내용을 조금 바꿈
		fake.reset();
		fake.fabricateQuote = true;
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = ? WHERE SAGO_NO = 'SG2026060500041'", PAST1 + " 추가 진술 없음.");
		Map<String, Object> b2 = bigyo(call(REQUEST, p(), login("A0001"))).get(0);
		assertThat(b2).containsEntry("BIGYO_SAGO_NO", "SG2026060500041").containsEntry("BIGYO_INYONG_HWAGIN_YN", "N");

		NxPlatformData q = call("/ss01_003_t/selectMain.do", nxParams("PGM_ID", "ss01_003_t",
				"FROM_DT", "20260101", "TO_DT", "20261231"), login("Z0001"));
		assertOk(q);
		Map<String, Object> v = rows(q, "dsResult").stream()
				.filter(r -> AiPrompt.VERSION.equals(r.get("PROMPT_VER"))).findFirst().orElseThrow();
		// 검토 2건 × (확인 필요 사항 인용 1 + 비교 이번 인용 1 + 비교 과거 인용 1) = 6
		// 그중 N: 1회차 과거 인용(P9) + 2회차 확인 필요 사항(지어냄) + 2회차 과거 인용(지어냄) = 3
		assertThat(String.valueOf(v.get("INYONG_CNT"))).isEqualTo("6");
		assertThat(String.valueOf(v.get("INYONG_N_CNT"))).isEqualTo("3");
	}

	@Test
	@DisplayName("과거 사고가 새로 생기면 입력이 달라져 캐시를 쓰지 않고 다시 검토")
	void newPastClaimBreaksCache() throws Exception {
		call(REQUEST, p(), login("A0001"));
		call(REQUEST, p(), login("A0001"));
		assertThat(fake.callCount).isEqualTo(1);   // 같은 입력 → 캐시

		past("SG2026060500041", "20260603", "20260605", PAST1, "60", "차카타");
		call(REQUEST, p(), login("A0001"));
		assertThat(fake.callCount).isEqualTo(2);
	}

	@Test
	@DisplayName("결재 화면 조회에도 과거 비교·과거 사고 목록이 실림 (AI 새 호출 없음), 접속기록 정보주체에 과거 사고번호")
	void gyeoljaeSeesComparison() throws Exception {
		past("SG2026060500041", "20260603", "20260605", PAST1, "60", "차카타");
		call(REQUEST, p(), login("A0001"));
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", SAGO);
		jdbc.update("MERGE INTO SS_SIMSA_M (SAGO_NO, SIMSA_ID) KEY (SAGO_NO) VALUES (?, 'A0001')", SAGO);
		fake.reset();

		NxPlatformData pd = call("/ss01_002_t/selectAi.do", nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SAGO), login("M0001"));

		assertOk(pd);
		assertThat(fake.callCount).isZero();
		assertThat(bigyo(pd)).extracting(r -> r.get("BIGYO_SAGO_NO")).containsExactly("SG2026060500041");
		assertThat(rows(pd, "dsAiPast")).hasSize(1);
		String info = jdbc.queryForObject("SELECT DAESANG_INFO FROM CM_JEOPSOK_LOG_H WHERE REQ_URL = '/ss01_002_t/selectAi.do'", String.class);
		assertThat(info).contains(SAGO, "SG2026060500041");
	}
}
