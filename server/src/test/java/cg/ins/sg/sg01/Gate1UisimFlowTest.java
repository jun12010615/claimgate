package cg.ins.sg.sg01;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

/**
 * Gate 1 (사기 의심 룰) 통합 테스트: 접수 화면 API → 룰 엔진 → DB.
 *
 * seed 계약
 *   P-FI-2026-000207  화재, 계약 20261120, 보장 20261120~20271119, 한도 10,000,000
 *   P-AU-2026-000101  자동차, 계약 20261115, 한도 30,000,000
 *   P-AU-2026-000999  자동차, 계약 20200101, 보장 ~20301231, 한도 100,000,000
 */
class Gate1UisimFlowTest extends NxTestSupport {

	private static final String SAVE   = "/sg01_001_t/saveMain.do";
	private static final String SELECT = "/sg01_001_t/selectMain.do";

	private NxPlatformData jeopsu(MockHttpSession s, String jeunggwonNo, String yuhyeong, String sagoDt, long amt, String nm) throws Exception {
		return call(SAVE, nxDataset("dsMain", List.of(row("_ROWTYPE", "I",
				"JEUNGGWON_NO", jeunggwonNo, "PIBOHEOMJA_NM", nm, "SAGO_DT", sagoDt,
				"SAGO_YUHYEONG_CD", yuhyeong, "CHEONGGU_AMT", amt)), "PGM_ID", "sg01_001_t"), s);
	}

	private Map<String, Object> sagoByNm(String nm) {
		return jdbc.queryForMap("SELECT SAGO_NO, UISIM_JEOMSU, UISIM_DEUNGGEUP_CD FROM SG_SAGO_M WHERE PIBOHEOMJA_NM = ?", nm);
	}

	private List<String> geungeo(String sagoNo) {
		return jdbc.queryForList("SELECT GEUNGEO FROM SG_UISIM_H WHERE SAGO_NO = ? ORDER BY RULE_CD", String.class, sagoNo);
	}

	@Test
	@DisplayName("계약 15일 만에 한도 90% 청구 → R01 + R03 = 70점 고위험, 룰별 근거 저장")
	void highRisk() throws Exception {
		NxPlatformData pd = jeopsu(login("R0001"), "P-FI-2026-000207", "02", "20261205", 9_000_000, "고위험건");

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		Map<String, Object> sago = sagoByNm("고위험건");
		assertThat(((Number) sago.get("UISIM_JEOMSU")).intValue()).isEqualTo(70);
		assertThat(sago.get("UISIM_DEUNGGEUP_CD")).isEqualTo("H");
		assertThat(geungeo((String) sago.get("SAGO_NO"))).containsExactly(
				"계약 후 15일 만에 발생한 사고 (기준 30일 이내)",
				"보장한도 10,000,000원 중 9,000,000원(90%) 청구 (기준 80% 이상)");
	}

	@Test
	@DisplayName("오래된 계약, 소액 청구 → 정상(L), 근거 없음")
	void normal() throws Exception {
		jeopsu(login("R0001"), "P-AU-2026-000999", "01", "20261205", 300_000, "정상건");

		Map<String, Object> sago = sagoByNm("정상건");
		assertThat(sago.get("UISIM_DEUNGGEUP_CD")).isEqualTo("L");
		assertThat(geungeo((String) sago.get("SAGO_NO"))).isEmpty();
	}

	@Test
	@DisplayName("R02: 같은 증권 3번째 청구부터 반복 청구로 잡힌다 (접수취소 건은 세지 않음)")
	void repeatedClaims() throws Exception {
		MockHttpSession s = login("R0001");
		jeopsu(s, "P-AU-2026-000999", "01", "20261001", 100_000, "반복1");
		jeopsu(s, "P-AU-2026-000999", "01", "20261101", 100_000, "반복2");
		assertThat(sagoByNm("반복2").get("UISIM_DEUNGGEUP_CD")).isEqualTo("L");

		jeopsu(s, "P-AU-2026-000999", "01", "20261201", 100_000, "반복3");

		String sagoNo = (String) sagoByNm("반복3").get("SAGO_NO");
		assertThat(geungeo(sagoNo)).containsExactly("최근 365일간 동일 증권 청구 3건 (기준 3건 이상)");
	}

	@Test
	@DisplayName("운영자가 임계값을 바꾸면 코드 배포 없이 다음 접수부터 반영 (R01 30일 → 10일)")
	void thresholdFromTable() throws Exception {
		jdbc.update("UPDATE SG_UISIM_RULE_C SET GIJUN_VAL1 = 10 WHERE RULE_CD = 'R01'");

		jeopsu(login("R0001"), "P-FI-2026-000207", "02", "20261205", 9_000_000, "임계값변경");

		Map<String, Object> sago = sagoByNm("임계값변경");
		assertThat(((Number) sago.get("UISIM_JEOMSU")).intValue()).as("R03만 해당").isEqualTo(30);
		assertThat(sago.get("UISIM_DEUNGGEUP_CD")).isEqualTo("L");
	}

	@Test
	@DisplayName("룰을 사용 안 함(N)으로 끄면 평가하지 않는다")
	void ruleOff() throws Exception {
		jdbc.update("UPDATE SG_UISIM_RULE_C SET SAYONG_YN = 'N' WHERE RULE_CD IN ('R01', 'R03')");

		jeopsu(login("R0001"), "P-FI-2026-000207", "02", "20261205", 9_000_000, "룰꺼짐");

		assertThat(sagoByNm("룰꺼짐").get("UISIM_DEUNGGEUP_CD")).isEqualTo("L");
	}

	@Test
	@DisplayName("접수 내용(청구금액)을 고치면 재평가: 40점(주의) → 한도 83% 청구로 70점(고위험)")
	void reevaluateOnUpdate() throws Exception {
		String sagoNo = "SG2026120100001";   // seed: R01 40점(M), 계약 P-AU-2026-000101 한도 3천만
		Map<String, Object> cur = jdbc.queryForMap(
				"SELECT JEUNGGWON_NO, PIBOHEOMJA_NM, SAGO_DT, SAGO_YUHYEONG_CD, SAGO_NAEYONG FROM SG_SAGO_M WHERE SAGO_NO = ?", sagoNo);
		Map<String, Object> r = row("_ROWTYPE", "U", "SAGO_NO", sagoNo, "VERSION_NO", 0, "CHEONGGU_AMT", 25_000_000);
		r.putAll(cur);

		NxPlatformData pd = call(SAVE, nxDataset("dsMain", List.of(r), "PGM_ID", "sg01_001_t"), login("R0001"));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(jdbc.queryForObject("SELECT UISIM_DEUNGGEUP_CD FROM SG_SAGO_M WHERE SAGO_NO = ?", String.class, sagoNo)).isEqualTo("H");
		assertThat(geungeo(sagoNo)).hasSize(2);
	}

	@Test
	@DisplayName("계약 검증: 없는 증권, 상품과 다른 사고유형, 보장기간 밖의 사고")
	void gyeyakValidation() throws Exception {
		MockHttpSession s = login("R0001");

		assertThat(errorMsg(jeopsu(s, "P-NONE-0000", "01", "20261205", 1000, "검증1"))).contains("존재하지 않는 증권번호");
		assertThat(errorMsg(jeopsu(s, "P-FI-2026-000207", "01", "20261205", 1000, "검증2"))).contains("사고유형이 계약 상품과 다릅니다");
		assertThat(errorMsg(jeopsu(s, "P-FI-2026-000207", "02", "20261101", 1000, "검증3")))
				.contains("보장기간(20261120 ~ 20271119)에 포함되지 않습니다");
	}

	@Test
	@DisplayName("조회 결과에 점수·등급·근거가 내려가고, 등급으로 필터링할 수 있다")
	void selectWithGrade() throws Exception {
		NxPlatformData pd = call(SELECT, nxParams("JEOPSU_DT_FROM", "20261201", "JEOPSU_DT_TO", "20261231",
				"UISIM_DEUNGGEUP_CD", "H"), login("M0001"));

		List<Map<String, Object>> rows = rows(pd, "dsResult");
		assertThat(rows).hasSize(1);
		assertThat(rows.get(0)).containsEntry("SAGO_NO", "SG2026120200002").containsEntry("UISIM_DEUNGGEUP_CD", "H");
		assertThat((String) rows.get(0).get("UISIM_GEUNGEO")).contains("계약 후 10일").contains(" / ").contains("87%");
	}
}
