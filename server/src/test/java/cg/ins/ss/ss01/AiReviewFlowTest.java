package cg.ins.ss.ss01;

import static org.assertj.core.api.Assertions.assertThat;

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
 * AI 심사 보조 시나리오 (가짜 AI, ai.provider=fake)
 *
 * 대상: seed SG2026120400004 (심사중 30, 담당 A0001, 피보험자 차카타)
 */
class AiReviewFlowTest extends NxTestSupport {

	private static final String REQUEST = "/ss01_001_t/requestAi.do";
	private static final String SELECT  = "/ss01_001_t/selectAi.do";
	private static final String SAGO    = "SG2026120400004";

	private static final String NAEYONG = "12월 2일 밤 11시경 차카타 씨가 아파트 계단에서 미끄러져 손목을 다쳤다. "
			+ "연락처 010-7777-8888. 다음 날 오전 정형외과에서 골절 진단을 받았다.";

	@Autowired
	private FakeAiClient fake;

	@BeforeEach
	void setUp() {
		fake.reset();
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = ? WHERE SAGO_NO = ?", NAEYONG, SAGO);
	}

	private static String p(String sagoNo) {
		return nxParams("PGM_ID", "ss01_001_t", "SAGO_NO", sagoNo);
	}

	private static void assertOk(NxPlatformData pd) {
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
	}

	private int geomtoCnt() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM SS_AI_GEOMTO_M", Integer.class);
	}

	/* ------------------------------------------------------------------ 정상 */

	@Test
	@DisplayName("요청 → 결과 저장·반환: 요약, 확인 필요 사항(인용 확인 Y), 추가 서류, 질문, 의견 초안")
	void requestStoresAndReturns() throws Exception {
		NxPlatformData pd = call(REQUEST, p(SAGO), login("A0001"));

		assertOk(pd);
		Map<String, Object> m = rows(pd, "dsAiM").get(0);
		assertThat(m).containsEntry("RSLT_CD", "01").containsEntry("MODEL_ID", FakeAiClient.MODEL)
				.containsEntry("CACHE_YN", "N").containsEntry("INS_ID", "A0001");
		assertThat((String) m.get("UIGYEON_CHOAN")).contains("담당자 확인 후 판단");

		List<Map<String, Object>> d = rows(pd, "dsAiD");
		assertThat(d).extracting(r -> r.get("GUBUN_CD")).containsExactly("01", "01", "02", "02", "03");
		assertThat(d.get(0)).containsEntry("JUNGYODO_CD", "M").containsEntry("INYONG_HWAGIN_YN", "Y");
		assertThat(d.get(1).get("INYONG_HWAGIN_YN")).isNull();   // 인용 없는 항목
	}

	@Test
	@DisplayName("개인정보: AI로 보낸 입력에 이름·연락처가 없다")
	void sendsMaskedInput() throws Exception {
		call(REQUEST, p(SAGO), login("A0001"));

		assertThat(fake.lastUserPrompt).doesNotContain("차카타", "7777-8888").contains("[피보험자]", "[연락처]");
	}

	@Test
	@DisplayName("AI 호출 중에는 트랜잭션·DB 커넥션을 잡지 않는다")
	void noTransactionDuringAiCall() throws Exception {
		call(REQUEST, p(SAGO), login("A0001"));

		assertThat(fake.callCount).isEqualTo(1);
		assertThat(fake.lastCallInTx).isFalse();
	}

	@Test
	@DisplayName("같은 입력으로 다시 요청하면 AI를 부르지 않고 이전 결과 (CACHE_YN=Y)")
	void sameInputUsesCache() throws Exception {
		MockHttpSession a = login("A0001");
		call(REQUEST, p(SAGO), a);

		NxPlatformData again = call(REQUEST, p(SAGO), a);

		assertOk(again);
		assertThat(rows(again, "dsAiM").get(0)).containsEntry("CACHE_YN", "Y");
		assertThat(fake.callCount).isEqualTo(1);
		assertThat(geomtoCnt()).isEqualTo(1);
	}

	@Test
	@DisplayName("사고 내용이 바뀌면 다시 부른다 (입력 해시가 달라짐)")
	void changedInputCallsAgain() throws Exception {
		MockHttpSession a = login("A0001");
		call(REQUEST, p(SAGO), a);
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = SAGO_NAEYONG || ' 목격자 있음.' WHERE SAGO_NO = ?", SAGO);

		NxPlatformData pd = call(REQUEST, p(SAGO), a);

		assertThat(rows(pd, "dsAiM").get(0)).containsEntry("CACHE_YN", "N");
		assertThat(fake.callCount).isEqualTo(2);
		assertThat(rows(pd, "dsAiM").get(0).get("GEOMTO_CNT").toString()).isEqualTo("2");
	}

	/* ------------------------------------------------------------------ 환각·실패 */

	@Test
	@DisplayName("환각: 원문에 없는 문장을 근거로 대면 지우지 않고 인용 확인 N으로 표시")
	void fabricatedQuoteMarked() throws Exception {
		fake.fabricateQuote = true;

		NxPlatformData pd = call(REQUEST, p(SAGO), login("A0001"));

		assertThat(rows(pd, "dsAiD").get(0)).containsEntry("INYONG", "청구인은 사고 당시 음주 상태였다")
				.containsEntry("INYONG_HWAGIN_YN", "N");
	}

	@Test
	@DisplayName("AI 실패: 오류가 아니라 실패 결과로 기록되고, 사고·심사는 그대로")
	void failureIsRecordedNotThrown() throws Exception {
		fake.forceRsltCd = "02";

		NxPlatformData pd = call(REQUEST, p(SAGO), login("A0001"));

		assertOk(pd);
		assertThat(rows(pd, "dsAiM").get(0)).containsEntry("RSLT_CD", "02");
		assertThat((String) rows(pd, "dsAiM").get(0).get("ORYU_MSG")).contains("통신하지 못했습니다");
		assertThat(rows(pd, "dsAiD")).isEmpty();
		assertThat(jdbc.queryForMap("SELECT SANGTAE_CD, VERSION_NO FROM SG_SAGO_M WHERE SAGO_NO = ?", SAGO))
				.containsEntry("SANGTAE_CD", "30");
	}

	@Test
	@DisplayName("실패한 입력은 캐시하지 않는다 (다시 누르면 재시도)")
	void failureNotCached() throws Exception {
		MockHttpSession a = login("A0001");
		fake.forceRsltCd = "02";
		call(REQUEST, p(SAGO), a);
		fake.forceRsltCd = null;

		NxPlatformData pd = call(REQUEST, p(SAGO), a);

		assertThat(rows(pd, "dsAiM").get(0)).containsEntry("RSLT_CD", "01").containsEntry("CACHE_YN", "N");
		assertThat(fake.callCount).isEqualTo(2);
	}

	@Test
	@DisplayName("조회: 실패한 뒤에 다시 열어도 마지막 성공 결과를 보여준다")
	void selectPrefersLastSuccess() throws Exception {
		MockHttpSession a = login("A0001");
		NxPlatformData ok = call(REQUEST, p(SAGO), a);
		jdbc.update("UPDATE SG_SAGO_M SET SAGO_NAEYONG = SAGO_NAEYONG || ' 추가.' WHERE SAGO_NO = ?", SAGO);
		fake.forceRsltCd = "02";
		assertThat(rows(call(REQUEST, p(SAGO), a), "dsAiM").get(0)).containsEntry("RSLT_CD", "02");

		NxPlatformData pd = call(SELECT, p(SAGO), a);

		assertThat(rows(pd, "dsAiM").get(0)).containsEntry("RSLT_CD", "01")
				.containsEntry("GEOMTO_NO", rows(ok, "dsAiM").get(0).get("GEOMTO_NO"));
		assertThat(rows(pd, "dsAiD")).isNotEmpty();
	}

	@Test
	@DisplayName("응답거절(refusal)도 결과로 기록")
	void refusalRecorded() throws Exception {
		fake.forceRsltCd = "03";

		NxPlatformData pd = call(REQUEST, p(SAGO), login("A0001"));

		assertThat(rows(pd, "dsAiM").get(0)).containsEntry("RSLT_CD", "03");
	}

	/* ------------------------------------------------------------------ 권한·상태·한도 */

	@Test
	@DisplayName("권한: 다른 사정사·관리자는 요청 불가, 관리자는 조회만 가능")
	void permissions() throws Exception {
		call(REQUEST, p(SAGO), login("A0001"));

		assertThat(errorMsg(call(REQUEST, p(SAGO), login("A0002")))).contains("대상이 없거나 권한이 없습니다");
		assertThat(errorMsg(call(SELECT, p(SAGO), login("A0002")))).contains("대상이 없거나 권한이 없습니다");
		assertThat(errorMsg(call(REQUEST, p(SAGO), login("Z0001")))).contains("권한이 없습니다");
		NxPlatformData z = call(SELECT, p(SAGO), login("Z0001"));
		assertOk(z);
		assertThat(rows(z, "dsAiM")).hasSize(1);
	}

	@Test
	@DisplayName("상태: 결재요청(40) 이후에는 요청 불가")
	void onlyBeforeRequest() throws Exception {
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", SAGO);

		assertThat(errorMsg(call(REQUEST, p(SAGO), login("A0001")))).contains("배정·심사중 상태에서만");
		assertThat(fake.callCount).isZero();
	}

	@Test
	@DisplayName("일일 한도: 오늘 호출 수가 한도 이상이면 거부 (AI를 부르지 않음)")
	void dailyLimit() throws Exception {
		for (int i = 0; i < 50; i++) {
			jdbc.update("INSERT INTO SS_AI_GEOMTO_M (GEOMTO_NO, SAGO_NO, RSLT_CD, PROMPT_VER, INPUT_HASH, INS_ID) "
					+ "VALUES (SQ_SS_AI_GEOMTO.NEXTVAL, 'SG2026120500005', '02', 'x', ?, 'A0002')", String.format("%064d", i));
		}

		assertThat(errorMsg(call(REQUEST, p(SAGO), login("A0001")))).contains("한도(50건)");
		assertThat(fake.callCount).isZero();
	}

	/* ------------------------------------------------------------------ 결재 화면 (팀장 조회) */

	private static final String GYEOLJAE_SELECT = "/ss01_002_t/selectAi.do";
	private static final String GYEOLJAE_SAGO   = "SG2026120500005";   // 결재요청 40, 심사자 A0002(T1)

	/** A0002가 심사중일 때 AI 검토를 받고 결재요청한 상태로 만든다 */
	private void reviewedThenRequested() throws Exception {
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '30', SAGO_NAEYONG = ? WHERE SAGO_NO = ?", NAEYONG, GYEOLJAE_SAGO);
		assertOk(call(REQUEST, p(GYEOLJAE_SAGO), login("A0002")));
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", GYEOLJAE_SAGO);
	}

	private static String pg(String sagoNo) {
		return nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", sagoNo);
	}

	@Test
	@DisplayName("결재 화면: 팀장은 자기 팀 건의 AI 결과를 본다 (AI를 새로 부르지 않음, 결과는 사정사가 받은 것과 같음)")
	void teamjangSeesStoredResult() throws Exception {
		reviewedThenRequested();
		int before = fake.callCount;

		NxPlatformData pd = call(GYEOLJAE_SELECT, pg(GYEOLJAE_SAGO), login("M0001"));

		assertOk(pd);
		assertThat(rows(pd, "dsAiM").get(0)).containsEntry("RSLT_CD", "01").containsEntry("INS_ID", "A0002");
		assertThat(rows(pd, "dsAiD")).hasSize(5);
		assertThat(fake.callCount).isEqualTo(before);
		assertThat(geomtoCnt()).isEqualTo(1);
	}

	@Test
	@DisplayName("결재 화면: 다른 팀 건은 안 보이고, 사정사는 이 URL을 못 쓰며, 관리자는 볼 수 있다")
	void gyeoljaeScope() throws Exception {
		reviewedThenRequested();

		assertOk(call(GYEOLJAE_SELECT, pg(GYEOLJAE_SAGO), login("Z0001")));
		assertThat(errorCode(call(GYEOLJAE_SELECT, pg(GYEOLJAE_SAGO), login("A0002")))).isNotEqualTo(NxErrorCode.OK);

		jdbc.update("UPDATE CM_USER_M SET TEAM_CD = 'T2' WHERE USER_NO = 'A0002'");   // 심사자가 다른 팀
		assertThat(errorMsg(call(GYEOLJAE_SELECT, pg(GYEOLJAE_SAGO), login("M0001")))).contains("대상이 없거나 권한이 없습니다");
	}

	@Test
	@DisplayName("결재 화면: 심사 기록이 없는 사고는 대상 아님, 검토가 없으면 0행")
	void gyeoljaeNoSimsaOrNoReview() throws Exception {
		assertThat(errorMsg(call(GYEOLJAE_SELECT, pg("SG2026120300003"), login("M0001")))).contains("대상이 없거나 권한이 없습니다");

		NxPlatformData pd = call(GYEOLJAE_SELECT, pg(GYEOLJAE_SAGO), login("M0001"));
		assertOk(pd);
		assertThat(rows(pd, "dsAiM")).isEmpty();
	}

	@Test
	@DisplayName("결재 목록: 성공한 AI 검토가 있는 건만 AI_YN = Y (실패만 있으면 비어 있음)")
	void gyeoljaeListAiYn() throws Exception {
		MockHttpSession m = login("M0001");
		String list = nxParams("PGM_ID", "ss01_002_t", "SANGTAE_CD", "40");
		assertThat(rows(call("/ss01_002_t/selectMain.do", list, m), "dsResult").get(0).get("AI_YN")).isNull();

		fake.forceRsltCd = "02";
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '30', SAGO_NAEYONG = ? WHERE SAGO_NO = ?", NAEYONG, GYEOLJAE_SAGO);
		call(REQUEST, p(GYEOLJAE_SAGO), login("A0002"));
		fake.forceRsltCd = null;
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", GYEOLJAE_SAGO);
		assertThat(rows(call("/ss01_002_t/selectMain.do", list, m), "dsResult").get(0).get("AI_YN")).isNull();

		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '30' WHERE SAGO_NO = ?", GYEOLJAE_SAGO);
		call(REQUEST, p(GYEOLJAE_SAGO), login("A0002"));
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = ?", GYEOLJAE_SAGO);
		assertThat(rows(call("/ss01_002_t/selectMain.do", list, m), "dsResult").get(0)).containsEntry("AI_YN", "Y");
	}

	@Test
	@DisplayName("조회: 결과가 없으면 0행")
	void selectEmpty() throws Exception {
		NxPlatformData pd = call(SELECT, p(SAGO), login("A0001"));

		assertOk(pd);
		assertThat(rows(pd, "dsAiM")).isEmpty();
	}
}
